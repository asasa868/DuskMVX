#!/usr/bin/env python3
"""同步隔离源码快照，通过既有构建入口执行并原子回传报告。"""
import base64
import datetime
import hashlib
import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys
import tarfile
import uuid

try:
    from scripts import recycle as recycle_helper
except ModuleNotFoundError:
    import recycle as recycle_helper

recycle = recycle_helper.recycle

EXCLUDED = {'.claude', '.codegraph', '.git', '.gradle', '.idea', '.kotlin', 'build', 'bin', 'maven', '.wbuild', '__pycache__'}
SECRET_SUFFIXES = {'.jks', '.keystore', '.p12', '.pfx', '.gpg', '.key', '.pem'}
SECRET_NAMES = {'local.properties', 'credentials.properties', 'secrets.properties', 'key.properties'}
SENSITIVE_PROPERTY = re.compile(r'password|passwd|passphrase|pwd|token|secret|credential|privatekey|apikey|accesskey|signingkey|username', re.IGNORECASE)
TEST_SENTINEL = re.compile(r'SENTINEL_DUSKMVX_[A-Za-z0-9_-]{8,128}')
# Gradle 选项中会独占下一个参数的开关，避免把属性值或测试过滤值误判成任务名。
OPTIONS_WITH_SEPARATE_VALUE = {
    '-P', '-D', '--project-prop', '--system-prop', '-x', '--exclude-task', '-p', '--project-dir',
    '-b', '--build-file', '-c', '--settings-file', '-I', '--init-script', '-g', '--gradle-user-home',
    '--project-cache-dir', '--tests', '--test', '--include-build', '--dependency-verification',
    '--console', '--warning-mode', '--max-workers', '--property-file',
}

# 回传报告的允许路径：只收接口基线、候选仓库、测试与 Lint 证据，防止任意远端文件落地。
REPORT_PREFIXES = (
    'dusk/build/', 'dusk/api/',
    'dusk-ui/build/', 'dusk-ui/api/',
    'dawn/build/',
    'examples/modules/app/build/', 'examples/modules/login/build/', 'examples/modules/main-compose/build/',
    'auto-service-ksp/build/',
    'buildSrc/build/',
    'examples/starter/app/build/',
    'examples/wanandroid/app/build/', 'examples/wanandroid/core/build/',
    'examples/wanandroid/ui-modules/build/',
    'examples/wanandroid/benchmark/build/', 'examples/wanandroid/hilt-demo/build/',
    'examples/wanandroid/recipes/build/',
    'scripts/api-metadata/build/',
    'scripts/fixtures/consumer-2.0/build/', 'scripts/fixtures/consumer-2.1/build/',
    'scripts/fixtures/consumer-2.2/build/', 'scripts/fixtures/consumer-2.3/build/',
    'scripts/fixtures/consumer-2.4/build/', 'scripts/fixtures/consumer-2.5/build/',
    'scripts/fixtures/consumer-2.6/build/',
    'scripts/fixtures/consumer-2.7/build/',
    'scripts/fixtures/consumer-ui-core/build/',
    'scripts/fixtures/consumer-ui-studio/build/',
    'scripts/fixtures/consumer-runtime-observe/build/',
)
# 模块 → 接口基线文件名；只有显式 duskApiUpdate 且远端校验一致时才回填本地。
API_BASELINES = {'dusk': 'dusk.api', 'dusk-ui': 'dusk-ui.api'}


def report_path_allowed(member):
    """判断远端报告成员是否允许落地：仅接口基线目录与白名单前缀，目录与普通文件可选。"""
    name = member.name
    if not (member.isfile() or member.isdir()):
        return False
    for module in API_BASELINES:
        if name == module + '/api' and member.isdir():
            return True
    return name.startswith(REPORT_PREFIXES)


def credential_arguments_allowed(arguments):
    """在创建日志或连接前拒绝认证参数；候选测试只接受显式且完全相等的虚构哨兵。"""
    properties = []
    index = 0
    long_options = {'--project-prop': 'P', '--system-prop': 'D'}
    while index < len(arguments):
        argument = arguments[index]
        kind = None
        declaration = None
        if argument in ('-P', '-D', *long_options):
            kind = argument[1] if argument in ('-P', '-D') else long_options[argument]
            if index + 1 < len(arguments):
                index += 1
                declaration = arguments[index]
        elif argument.startswith(('-P', '-D')):
            kind, declaration = argument[1], argument[2:]
        else:
            for option, option_kind in long_options.items():
                if argument.startswith(option + '='):
                    kind, declaration = option_kind, argument[len(option) + 1:]
                    break
        if declaration is not None:
            key, _, value = declaration.partition('=')
            properties.append((kind, key, value))
        index += 1

    sentinels = [value for kind, key, value in properties if kind == 'P' and key == 'credentialSentinel']
    if sentinels and (len(sentinels) != 1 or TEST_SENTINEL.fullmatch(sentinels[0]) is None):
        return False
    sentinel = sentinels[0] if sentinels else None
    for kind, key, value in properties:
        if kind == 'P' and key == 'credentialSentinel':
            continue
        normalized = re.sub(r'[^A-Za-z0-9]', '', key)
        if SENSITIVE_PROPERTY.search(normalized) and (sentinel is None or value != sentinel):
            return False
    return True


def include_source(path):
    """仅同步可移植源码，排除本机设置、本机笔记与索引、缓存和签名材料。"""
    value = PurePosixPath(path)
    return (not any(part in EXCLUDED for part in value.parts)
            and value.name.lower() not in SECRET_NAMES
            and not value.name.lower().startswith('.env')
            and value.suffix.lower() not in SECRET_SUFFIXES)


def install_task_argument(argument):
    """识别指向 Gradle 安装任务的参数，覆盖完整任务名与 camel-case 缩写。"""
    if not argument or argument.startswith('-'):
        return False
    segment = argument.rsplit(':', 1)[-1]
    if not re.fullmatch(r'[A-Za-z][A-Za-z0-9_-]*', segment):
        return False
    if segment.lower().startswith('install'):
        return True
    leading = ''
    for character in segment:
        if character.isupper():
            break
        leading += character
    if not leading or not 'install'.startswith(leading):
        return False
    remainder = segment[len(leading):]
    return not remainder or re.fullmatch(r'[A-Z][A-Za-z0-9]*', remainder) is not None


def install_task_requested(arguments):
    """按 Gradle 命令行解析规则判断是否请求安装任务，跳过选项的独立取值。"""
    expecting_value = False
    for argument in arguments:
        if expecting_value:
            expecting_value = False
            continue
        if argument in OPTIONS_WITH_SEPARATE_VALUE:
            expecting_value = True
            continue
        if install_task_argument(argument):
            return True
    return False


def windows_argument(value):
    """按 Windows 进程命令行规则转义单个参数，供 CreateProcess 直接解析。"""
    if any(character in value for character in ('\x00', '\r', '\n')):
        raise ValueError('构建参数不能包含空字符或换行')
    if value and not re.search(r'[\s"]', value):
        return value
    out = ['"']
    slashes = 0
    for character in value:
        if character == '\\':
            slashes += 1
        elif character == '"':
            out.append('\\' * (slashes * 2 + 1))
            out.append('"')
            slashes = 0
        else:
            out.append('\\' * slashes)
            out.append(character)
            slashes = 0
    out.append('\\' * (slashes * 2))
    out.append('"')
    return ''.join(out)


def windows_command_line(arguments):
    """把参数数组编码为 Windows 进程命令行片段，避免远端 cmd/bat 二次解释。"""
    return ' '.join(windows_argument(argument) for argument in arguments)


DEFAULT_SNAPSHOT_KEEP_DAYS = 7
SNAPSHOT_KEEP_DAYS_OFF = ('0', 'off', 'false', 'no')


def snapshot_keep_days(environment):
    """读取历史快照的保留天数。

    未设置或只含空白时按默认 7 天回收；0、off、false、no（忽略大小写与首尾空白）关闭回收；
    正整数按该天数回收；其它非法值返回 None，由调用方提示后跳过回收，不擅自删除快照。
    """
    value = environment.get('WBUILD_SNAPSHOT_KEEP_DAYS')
    if value is None or not value.strip():
        return DEFAULT_SNAPSHOT_KEEP_DAYS
    text = value.strip().lower()
    if text in SNAPSHOT_KEEP_DAYS_OFF:
        return 0
    if text.isascii() and text.isdigit() and int(text) > 0:
        return int(text)
    return None


def snapshot_prune_command(remote_root, keep_days, current):
    """生成按闲置天数回收历史快照的远端命令，只在构建成功且保留天数大于零时调用。

    只认本脚本生成的快照目录名；目录与其中全部文件都早于保留期才回收，回收走系统回收站，
    任一步出错即停止并保留剩余快照。脚本经 UTF-16LE Base64 下发，避免路径与引号被传输层二次解释。
    """
    # 进度流在非交互会话会以 CLIXML 形式混进输出，先关掉再执行。
    script = ("$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue'; Add-Type -TypeDefinition @'\n"
              + recycle_helper.WINDOWS_RECYCLE_SOURCE + "'@\n"
              "$cut = (Get-Date).AddDays(-" + str(keep_days) + ")\n"
              "$root = " + ps_string(remote_root + '/snapshots') + "\n"
              "if (-not (Test-Path -LiteralPath $root)) { exit 0 }\n"
              "$done = 0\n"
              "foreach ($item in @(Get-ChildItem -LiteralPath $root -Directory -Force)) {\n"
              "    if ($item.Name -notmatch '^[0-9]{8}-[0-9]{6}-[a-f0-9]{8}$') { continue }\n"
              "    if ($item.Name -eq " + ps_string(current) + ") { continue }\n"
              "    if ($item.Attributes -band [IO.FileAttributes]::ReparsePoint) { continue }\n"
              "    if ($item.LastWriteTime -ge $cut) { continue }\n"
              "    $recent = $false\n"
              "    foreach ($file in @(Get-ChildItem -LiteralPath $item.FullName -Recurse -File -Force)) {\n"
              "        if ($file.LastWriteTime -ge $cut) { $recent = $true; break }\n"
              "    }\n"
              "    if ($recent) { continue }\n"
              "    Write-Output ('回收快照已核对 ' + $item.FullName)\n"
              "    [DuskStrictRecycle]::Send($item.FullName)\n"
              "    if (Test-Path -LiteralPath $item.FullName) { throw ('快照回收未完成：' + $item.FullName) }\n"
              "    $done += 1\n"
              "}\n"
              "Write-Output ('历史快照已回收 ' + $done + ' 个')\n"
              "exit 0\n")
    encoded = base64.b64encode(script.encode('utf-16-le')).decode('ascii')
    return 'powershell -NoProfile -NonInteractive -EncodedCommand ' + encoded


def prune_snapshots(win, remote_root, current, log, environment):
    """构建成功后按保留天数回收历史快照；配置无效时提示并跳过，清理失败只提示，均不改变构建退出码。"""
    keep_days = snapshot_keep_days(environment)
    if keep_days is None:
        print('WBUILD_SNAPSHOT_KEEP_DAYS 取值无效，本次不回收历史快照；仅接受正整数天数，'
              '或 0/off/false/no 关闭（未设置时默认保留 ' + str(DEFAULT_SNAPSHOT_KEEP_DAYS) + ' 天）。',
              file=sys.stderr)
        return
    if keep_days <= 0:
        return
    if run([str(win), snapshot_prune_command(remote_root, keep_days, current)], log, environment):
        print('历史快照回收未完成，远端快照保持原样，详见构建日志。', file=sys.stderr)


def validate_root(value):
    """限制远端根目录，防止写入盘符根目录和父目录。"""
    from pathlib import PureWindowsPath
    path = PureWindowsPath(value)
    if not path.is_absolute() or len(path.parts) < 3 or chr(92) + chr(92) == path.anchor[:2] or ".." in path.parts:
        raise ValueError("WBUILD_ROOT 必须是隔离项目绝对目录")
    return value


def ps_string(value):
    return "'" + value.replace("'", "''") + "'"


def run(command, log, environment):
    """实时输出并留存进程的真实退出码。"""
    win = Path(environment.get('WBUILD_WIN', str(Path.home() / '.wbuild/win')))
    managed_log = Path(command[0]).resolve() == win.resolve()
    if not managed_log:
        with log.open('a', encoding='utf-8') as output:
            output.write('传输命令 ' + json.dumps(command, ensure_ascii=False) + '\n')
    # 构建机输出按 UTF-8 解码；无法解码的字节以替换符记录，不因编码问题中断转发。
    with subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                          text=True, encoding="utf-8", errors="replace", env=environment) as process:
        for line in process.stdout:
            print(line, end='', flush=True)
            # 既有远端入口已将输出写入同一日志，避免逐行重复。
            if not managed_log:
                with log.open('a', encoding='utf-8') as output:
                    output.write(line)
        code = process.wait()
    if not managed_log:
        with log.open('a', encoding='utf-8') as output:
            output.write('传输退出码=' + str(code) + '\n')
    return code


def main(arguments):
    if not credential_arguments_allowed(arguments):
        print('拒绝传输敏感认证参数；候选测试必须显式使用同一虚构哨兵。', file=sys.stderr)
        return 2
    root = Path(__file__).resolve().parent.parent
    if install_task_requested(arguments):
        print('安装需单独设备授权；请先调用 assemble 任务。', file=sys.stderr)
        return 2
    win = Path(os.environ.get('WBUILD_WIN', str(Path.home() / '.wbuild/win')))
    if not win.is_file():
        print('缺少构建机入口；持续集成设置 CI=true。', file=sys.stderr)
        return 2
    remote_root = validate_root(os.environ.get('WBUILD_ROOT', 'C:/dev/DuskMVX-task13')).replace(chr(92), '/')
    identifier = datetime.datetime.now().strftime('%Y%m%d-%H%M%S-') + uuid.uuid4().hex[:8]
    # 远端快照默认保留 7 天，构建成功时把闲置超过保留期的快照送入系统回收站；
    # WBUILD_SNAPSHOT_KEEP_DAYS 可改为正整数天数，或设为 0/off/false/no 关闭回收。
    snapshot = remote_root + '/snapshots/' + identifier
    log = Path(os.environ.get('WBUILD_LOG', str(root / 'build/wbuild' / (identifier + '.log'))))
    log.parent.mkdir(parents=True, exist_ok=True)
    environment = dict(os.environ, WBUILD_LOG=str(log))
    host = os.environ.get('WBUILD_HOST', 'winbuild')
    if host != "winbuild" and "WBUILD_WIN" not in os.environ:
        raise ValueError("自定义传输主机必须提供对应的 WBUILD_WIN 入口")
    with log.open('a', encoding='utf-8') as output:
        output.write('开始 ' + identifier + '\n远端快照 ' + snapshot + '\n')
    displayed = [re.sub(r"(?i)(password|token|secret)([^=]*=).*", r"\1\2[已隐藏]", value) for value in arguments]
    with log.open("a", encoding="utf-8") as output:
        output.write("命令 bash gradlew " + json.dumps(displayed, ensure_ascii=False) + "\n")
    print('远端快照：' + snapshot, flush=True)
    create = '$ErrorActionPreference="Stop"; $p=' + ps_string(snapshot) + '; Write-Output ([IO.Path]::GetFullPath($p)); if(Test-Path -LiteralPath $p){throw "快照已存在"}; New-Item -ItemType Directory -Path $p -Force | Out-Null'
    artifact = root / 'build/wbuild' / identifier
    artifact.mkdir(parents=True, exist_ok=True)
    code = 1
    try:
        code = run([str(win), create], log, environment)
        if code:
            return code
        # 源码归档属于验收证据，保留在构建报告目录，不自动永久删除。
        archive = artifact / 'source.tgz'
        source_hashes = {}
        with tarfile.open(archive, 'w:gz') as output:
            for path in sorted(root.rglob('*')):
                relative = path.relative_to(root).as_posix()
                if path.is_file() and not path.is_symlink() and path.resolve() != log.resolve() and include_source(relative):
                    contents = path.read_bytes()
                    member = output.gettarinfo(str(path), arcname=relative)
                    member.size = len(contents)
                    output.addfile(member, io.BytesIO(contents))
                    source_hashes[relative] = hashlib.sha256(contents).hexdigest()
        archive_hash = hashlib.sha256(archive.read_bytes()).hexdigest()
        (artifact / "source-manifest.json").write_text(json.dumps({"files": source_hashes, "archiveSha256": archive_hash,
                                                                  "buildArguments": arguments}, indent=2) + "\n", encoding="utf-8")
        remote_archive = snapshot + '/source.tgz'
        code = run(['scp', '-q', str(archive), host + ':' + remote_archive], log, environment)
        if code:
            return code
        # 参数在本地按 Windows 进程规则编码，远端不再经 cmd/bat 重新解释。
        command_line = windows_command_line(['-jar', snapshot + '/gradle/wrapper/gradle-wrapper.jar', *arguments])
        encoded_args = base64.b64encode(json.dumps(
            {"arguments": arguments, "commandLine": command_line}, ensure_ascii=True).encode()).decode()
        # 设备用例必须锁定单台设备：ANDROID_SERIAL 随命令下发，未设置时行为不变。
        serial = environment.get('ANDROID_SERIAL', '').strip()
        serial_prefix = ('$env:ANDROID_SERIAL=' + ps_string(serial) + '; ') if serial else ''
        command = serial_prefix + ('$env:JITPACK=' + ps_string(environment.get('JITPACK', '')) + '; ') + '& ' + ps_string(snapshot + '/scripts/Invoke-Wbuild.ps1') + ' -Snapshot ' + ps_string(snapshot) + ' -ArgumentsBase64 ' + ps_string(encoded_args)
        execute = '$ErrorActionPreference="Stop"; $p=' + ps_string(snapshot) + '; Write-Output ([IO.Path]::GetFullPath($p)); Set-Location -LiteralPath $p; if((Get-FileHash -LiteralPath source.tgz -Algorithm SHA256).Hash -ne ' + ps_string(archive_hash) + '){throw "源码归档校验失败"}; tar -xzf source.tgz; if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}; ' + command
        code = run([str(win), execute], log, environment)
        part = artifact / 'reports.tgz.part'
        try:
            copied = run(['scp', '-q', host + ':' + snapshot + '/reports.tgz', str(part)], log, environment)
            if copied == 0:
                with tarfile.open(part, 'r:gz') as source:
                    for member in source.getmembers():
                        target = (artifact / member.name).resolve()
                        if not target.is_relative_to(artifact.resolve()) or not report_path_allowed(member):
                            code = code or 1
                            raise ValueError('报告包含不安全路径或文件类型')
                    source.extractall(artifact)
                part.replace(artifact / 'reports.tgz')
                for module, baseline in API_BASELINES.items():
                    if code != 0 or f':{module}:duskApiUpdate' not in arguments:
                        continue
                    generated = artifact / module / 'api' / baseline
                    extracted = artifact / module / 'build' / 'abi' / 'generated' / baseline
                    if (not generated.is_file() or not generated.stat().st_size
                            or not extracted.is_file()
                            or generated.read_bytes() != extracted.read_bytes()):
                        raise ValueError('远端接口基线缺失、为空或与提取结果不一致')
                    target_baseline = root / module / 'api' / baseline
                    target_baseline.parent.mkdir(parents=True, exist_ok=True)
                    target_baseline.write_bytes(generated.read_bytes())
            elif code == 0:
                code = copied
            if code == 0:
                prune_snapshots(win, remote_root, identifier, log, environment)
            return code
        finally:
            # 校验或解压失败时残留的 .part 通过回收站清理，避免永久删除或遗留半成品。
            if part.exists():
                recycle(part)
    except Exception:
        code = code or 1
        raise
    finally:
        with log.open('a', encoding='utf-8') as output:
            output.write('结束 ' + datetime.datetime.now().isoformat() + ' 退出码=' + str(code) + '\n报告=' + str(artifact) + '\n')
        print('退出码=' + str(code) + ' 报告=' + str(artifact), flush=True)


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))

