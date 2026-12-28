# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/28 09:30
# @version 2.11.5
# @description 仅对持续集成中已确认的 Maven Central 下载限流做有限重试。
"""以原样参数运行 Gradle，实时输出日志，保留最终退出状态。"""

import os
import re
import subprocess
import sys
import time
from pathlib import Path

BACKOFF_SECONDS = (15, 45)
REQUEST = re.compile(r"Could not (?:GET|HEAD) 'https://(?:repo\.maven\.apache\.org|repo1\.maven\.org)/maven2/[^']+'\.?$")
RATE_LIMITED = re.compile(r"Received status code 429 from server(?::.*)?$")


def is_central_rate_limit(lines):
    """每个 Gradle 失败摘要的最末层原因都必须是对应 Central 请求的 429。"""
    failures = []
    current = None
    for line in lines:
        stripped = line.strip()
        if stripped == "* What went wrong:":
            current = []
            failures.append(current)
        elif stripped.startswith("* "):
            current = None
        elif current is not None and stripped:
            match = re.match(r"^(\s*)>\s+(.*)$", line)
            current.append((len(match[1]), match[2]) if match else (-1, stripped))
    if not failures:
        return False
    for details in failures:
        if not details:
            return False
        # 同一摘要可能聚合多个失败依赖，逐一校验原因树的全部叶节点。
        parents = []
        for index, (indent, message) in enumerate(details):
            while parents and parents[-1][0] >= indent:
                parents.pop()
            if index + 1 == len(details) or details[index + 1][0] <= indent:
                if RATE_LIMITED.fullmatch(message) and parents and REQUEST.fullmatch(parents[-1][1]):
                    parents.append((indent, message))
                    continue
                request, separator, status = message.partition(" Received status code ")
                if not (separator and REQUEST.fullmatch(request) and RATE_LIMITED.fullmatch("Received status code " + status)):
                    return False
            parents.append((indent, message))
    return True


def run_once(command):
    # 合并日志流以保留因果顺序，转发原始字节以兼容 Windows Gradle 输出编码。
    lines = []
    with subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT) as process:
        for line in process.stdout:
            sys.stdout.buffer.write(line)
            sys.stdout.buffer.flush()
            lines.append(line.decode("utf-8", errors="replace").rstrip("\r\n"))
        return process.wait(), lines


def gradle_command(root, args):
    shell = "bash"
    if os.name == "nt":
        # Windows 的 bash.exe 可能是 WSL 启动器，优先使用工作流的 Git Bash。
        git_bash = Path(os.environ.get("ProgramFiles", r"C:\Program Files")) / "Git/bin/bash.exe"
        if git_bash.is_file():
            shell = str(git_bash)
    gradle_options = args[:args.index("--")] if "--" in args else args
    default_console = [] if any(
        arg == "--console" or arg.startswith("--console=") for arg in gradle_options
    ) else ["--console=plain"]
    return [shell, (root / "gradlew").as_posix(), *default_console, *args]


def run(command, runner=run_once, sleep=time.sleep):
    for attempt in range(len(BACKOFF_SECONDS) + 1):
        code, lines = runner(command)
        if code <= 0 or attempt == len(BACKOFF_SECONDS) or not is_central_rate_limit(lines):
            return 128 - code if code < 0 else code
        delay = BACKOFF_SECONDS[attempt]
        print(f"Maven Central 下载限流，{delay} 秒后重试 ({attempt + 1}/{len(BACKOFF_SECONDS)})", file=sys.stderr, flush=True)
        sleep(delay)


if __name__ == "__main__":
    root = Path(__file__).resolve().parents[1]
    sys.exit(run(gradle_command(root, sys.argv[1:])))
