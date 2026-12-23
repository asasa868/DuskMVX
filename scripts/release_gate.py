"""校验候选提交、产物摘要与发布渠道响应，不创建标签或发布。"""

import argparse
import hashlib
import json
import re
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

try:
    import ui_fixture_evidence as ui_evidence
except ModuleNotFoundError:
    from scripts import ui_fixture_evidence as ui_evidence

REQUIRED_CHECKS = {"build", "tests", "lint", "candidate", "consumer", "ui-linux", "ui-windows", "runtime"}
REQUIRED_TEST_MODULES = ("dusk", "dusk-device", "dusk-ui")
COMMIT_PATTERN = re.compile(r"^[0-9a-f]{40}$")
VERSION_PATTERN = re.compile(r"^[0-9]+\.[0-9]+\.[0-9]+(?:[-+][0-9A-Za-z][0-9A-Za-z.-]*)?$")
SHA256_PATTERN = re.compile(r"^[0-9a-f]{64}$")
SINGLE_GROUP = "com.github.asasa868"
SINGLE_ARTIFACT = "DuskMVX"
FORBIDDEN_CONSUMER_MARKERS = (
    "com.lzq.dawn", "auto-service-ksp", "com.google.devtools.ksp", "com.google.auto.service",
    "junit", "kotlinx-coroutines-test", "robolectric", "mockwebserver",
)
TRIM_REQUIRED_ABSENT = (
    "com.lzq.dusk.testing",
    "com.lzq.dusk.network.stream.DuskSseClient",
    "com.lzq.dusk.network.stream.DuskWebSocketClient",
    "com.lzq.dusk.webview.tabs.DuskCustomTabs",
)
FRAMEWORK_PACKAGE_PREFIX = "com.lzq.dusk."
FRAMEWORK_FACADE_CLASS = "com.lzq.dusk.Dusk"
R8_MARKER_PREFIX = "R8$$"
R8_CLASS_LINE = re.compile(r"^([^#\s]\S*) -> (\S*):$", re.MULTILINE)


class GateError(ValueError):
    """候选或渠道证据不满足发布门禁。"""


def check_commit(commit):
    if not COMMIT_PATTERN.fullmatch(commit):
        raise GateError("必须使用完整提交标识")


def file_hashes(root, manifest):
    root = Path(root).resolve()
    manifest = Path(manifest).resolve()
    hashes = {}
    for path in sorted(root.rglob("*")):
        if path.is_symlink():
            raise GateError("候选包不得包含符号链接")
        if path.is_file() and path.resolve() != manifest:
            hashes[path.relative_to(root).as_posix()] = hashlib.sha256(path.read_bytes()).hexdigest()
    if not hashes:
        raise GateError("候选包为空")
    for suffix in (".pom", ".aar", ".module", "-sources.jar"):
        if not any(name.endswith(suffix) for name in hashes):
            raise GateError("候选缺少必要产物：" + suffix)
    return hashes


def count_tests(root):
    total = 0
    for path in Path(root).rglob("TEST-*.xml"):
        try:
            suite = ET.parse(path).getroot()
            if suite.tag == "testsuite":
                suites = [suite]
            elif suite.tag == "testsuites":
                suites = suite.findall("testsuite")
                if not suites:
                    raise GateError("测试报告不包含测试套件")
                for attribute in ("tests", "failures", "errors", "skipped"):
                    if attribute in suite.attrib:
                        reported = int(suite.attrib[attribute])
                        aggregated = sum(int(child.attrib.get(attribute, "0")) for child in suites)
                        if reported != aggregated:
                            raise GateError("测试报告汇总与测试套件不一致")
            else:
                raise GateError("测试报告根节点必须为测试套件集合")
            counts = [
                (int(item.attrib.get("tests", "0")),
                 int(item.attrib.get("failures", "0")) + int(item.attrib.get("errors", "0")),
                 int(item.attrib.get("skipped", "0")))
                for item in suites
            ]
        except (ET.ParseError, ValueError) as error:
            raise GateError("测试报告格式错误") from error
        for tests, failures, skipped in counts:
            if failures or skipped or tests <= 0 or tests < skipped:
                raise GateError("测试报告存在失败或跳过")
            total += tests - skipped
    if total == 0:
        raise GateError("没有实际执行通过的测试")
    return total


def count_module_tests(root):
    """分别核验必要模块，防止其他模块的报告掩盖缺失或未执行的测试。"""
    return {module: count_tests(Path(root) / "reports" / module / "test-results")
            for module in REQUIRED_TEST_MODULES}


def record_candidate(root, output, commit, checks, version):
    check_commit(commit)
    if set(checks) != REQUIRED_CHECKS or any(value != "passed" for value in checks.values()):
        raise GateError("构建、测试、静态检查、产物和消费者检查必须全部通过")
    manifest = {"schema": 2, "commit": commit, "version": validate_version(version),
                "checks": dict(checks),
                "tests": count_tests(root), "consumerTests": count_consumer_tests(root),
                "moduleTests": count_module_tests(root),
                "consumer": consumer_evidence(root, version),
                "uiConsumers": ui_consumer_evidence(root, commit),
                "runtime": runtime_evidence(root, commit),
                "sha256": file_hashes(root, output)}
    Path(output).write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return manifest


def verify_candidate(root, manifest_path, commit, version):
    check_commit(commit)
    try:
        manifest = json.loads(Path(manifest_path).read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as error:
        raise GateError("候选清单不可读取") from error
    if not isinstance(manifest, dict) or manifest.get("schema") != 2 or manifest.get("commit") != commit:
        raise GateError("候选提交与标签提交不一致")
    if manifest.get("version") != version:
        raise GateError("候选清单版本与本次发布版本不一致")
    checks = manifest.get("checks")
    if not isinstance(checks, dict) or set(checks) != REQUIRED_CHECKS or any(v != "passed" for v in checks.values()):
        raise GateError("候选存在未通过门禁")
    if manifest.get("sha256") != file_hashes(root, manifest_path):
        raise GateError("候选产物摘要不匹配或文件集合变化")
    if manifest.get("tests") != count_tests(root):
        raise GateError("测试报告与候选清单不一致")
    if manifest.get("consumerTests") != count_consumer_tests(root):
        raise GateError("消费者报告与候选清单不一致")
    if manifest.get("moduleTests") != count_module_tests(root):
        raise GateError("必要模块报告与候选清单不一致")
    if manifest.get("consumer") != consumer_evidence(root, version):
        raise GateError("消费者单坐标或裁剪证据与候选清单不一致")
    if manifest.get("uiConsumers") != ui_consumer_evidence(root, commit):
        raise GateError("界面消费证据与候选清单不一致")
    if manifest.get("runtime") != runtime_evidence(root, commit):
        raise GateError("运行观测证据与候选清单不一致")
    return manifest


def ui_consumer_evidence(root, commit):
    """两夹具在两平台均为候选必需证据，不能被归档消费者报告替代。"""
    try:
        return {fixture: {platform: ui_evidence.validate(
            Path(root) / "reports" / ("consumer-ui-" + fixture) / platform,
            fixture, platform, commit) for platform in ("linux", "windows")}
            for fixture in ("core", "studio")}
    except (OSError, ValueError, TypeError, KeyError, ET.ParseError) as error:
        raise GateError("界面消费证据不完整或无效：" + str(error)) from error


def runtime_evidence(root, commit):
    """绑定独立主库宿主、调试观测与发布零激活回归。"""
    try:
        return ui_evidence.validate_runtime(Path(root) / "reports/runtime-observe", commit)
    except (OSError, ValueError, TypeError, KeyError, ET.ParseError) as error:
        raise GateError("运行观测证据不完整或无效：" + str(error)) from error


def count_consumer_tests(root):
    consumer = Path(root) / "reports" / "consumer"
    count = count_tests(consumer / "test-results")
    if count < 2:
        raise GateError("消费者实际用例不足")
    report = consumer / "consumer-dependencies.txt"
    if not report.is_file() or not report.read_text(encoding="utf-8").strip():
        raise GateError("消费者依赖验证报告缺失")
    return count


def validate_version(version):
    """发布版本必须是完整语义化版本，非法值在写入门禁清单前拒绝。"""
    if not isinstance(version, str) or not VERSION_PATTERN.fullmatch(version):
        raise GateError("发布版本格式非法")
    return version


def read_text_evidence(path):
    """读取消费者证据文本，缺失或为空时拒绝继续。"""
    path = Path(path)
    if not path.is_file():
        raise GateError("消费者证据缺失：" + path.name)
    text = path.read_text(encoding="utf-8")
    if not text.strip():
        raise GateError("消费者证据为空：" + path.name)
    return text


CONSUMER_HEADERS = {"version", "coordinate", "sha256", "uiCoordinate", "uiSha256"}


def is_dusk_family(item):
    """判断坐标是否属于本仓库发布的 Dusk 制品族；JitPack 模块坐标使用点号分组。"""
    group = item.partition(":")[0]
    return group == SINGLE_GROUP or group.startswith(SINGLE_GROUP + ".")


def verify_single_coordinate(text, version):
    """确认消费者只解析主库坐标与可选的 UI 坐标，且不携带 1.x 归档、处理器或测试库。"""
    validate_version(version)
    expected = SINGLE_GROUP + ":" + SINGLE_ARTIFACT + ":" + version
    dual = tuple(map(int, version.split(".")[:2])) >= (2, 5)
    if dual:
        expected = "com.github.asasa868.DuskMVX:dusk:" + version
    headers = {}
    coordinates = []
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("["):
            continue
        key, separator, value = line.partition("=")
        if separator and key in CONSUMER_HEADERS:
            if key in headers:
                raise GateError("消费者报告字段重复：" + key)
            headers[key] = value.strip()
            continue
        if separator:
            raise GateError("消费者报告包含未知字段：" + key)
        if line.startswith(":"):
            continue
        coordinates.append(line)
    if headers.get("version") != version:
        raise GateError("消费者报告版本与发布版本不一致")
    if headers.get("coordinate") != expected:
        raise GateError("消费者报告坐标不是主库坐标")
    if not SHA256_PATTERN.fullmatch(headers.get("sha256", "")):
        raise GateError("消费者报告缺少归档 SHA-256")
    expected_family = {expected}
    ui_coordinate = headers.get("uiCoordinate")
    if dual and ui_coordinate != "com.github.asasa868.DuskMVX:ui:" + version:
        raise GateError("双制品消费者必须解析同版界面库模块")
    if ui_coordinate is not None:
        ui_group, ui_separator, ui_rest = ui_coordinate.partition(":")
        ui_artifact, ui_version_separator, ui_version = ui_rest.partition(":")
        if (not ui_separator or not ui_artifact or not ui_version_separator
                or ui_version != version or not ui_group.startswith(SINGLE_GROUP)):
            raise GateError("消费者报告 UI 坐标格式或版本非法")
        if not SHA256_PATTERN.fullmatch(headers.get("uiSha256", "")):
            raise GateError("消费者报告缺少 UI 归档 SHA-256")
        expected_family.add(ui_coordinate)
    family = {item for item in coordinates if is_dusk_family(item)}
    if family != expected_family:
        raise GateError("消费者解析到的 Dusk 坐标与报告不一致：" + ", ".join(sorted(family)))
    leaks = [item for item in coordinates
             if any(marker in item for marker in FORBIDDEN_CONSUMER_MARKERS)]
    if leaks:
        raise GateError("消费者混入 1.x 归档、处理器或测试库：" + ", ".join(leaks))
    if any(item.endswith("-ksp") or ":ksp:" in item for item in coordinates):
        raise GateError("消费者不得携带 KSP 分类器")
    evidence = {"coordinate": expected, "sha256": headers["sha256"],
                "dependencyCount": len(set(coordinates))}
    if ui_coordinate is not None:
        evidence["uiCoordinate"] = ui_coordinate
        evidence["uiSha256"] = headers["uiSha256"]
    return evidence


def retained_framework_classes(mapping):
    """列出映射到真实类名的框架类；R8$$ 标记与空目标都不算保留。

    门面 com.lzq.dusk.Dusk 的方法被 R8 内联进调用方后，类本身会被移除，
    映射里只剩 R8$$REMOVED$$CLASS 标记，不能当作「报告可信」的对照。
    """
    return [original for original, target in R8_CLASS_LINE.findall(mapping)
            if original.startswith(FRAMEWORK_PACKAGE_PREFIX)
            and target and not target.startswith(R8_MARKER_PREFIX)]


def facade_mapping_line(mapping):
    """返回 Dusk 门面类那一行的原文；映射里没有这一行时返回 none。"""
    pattern = r"^" + re.escape(FRAMEWORK_FACADE_CLASS) + r" -> \S*:$"
    match = re.search(pattern, mapping, re.MULTILINE)
    return match.group(0) if match else "none"


def verify_r8_trimming(mapping, usage):
    """确认 R8 映射中未引用能力与 testing 包全部被裁剪，且至少保留一个框架类作对照。"""
    if " -> " not in mapping:
        raise GateError("R8 映射报告不可信")
    for name in TRIM_REQUIRED_ABSENT:
        if name + " ->" in mapping or name + "." in mapping or name + "$" in mapping:
            raise GateError("R8 未裁剪未引用能力：" + name)
    if "com.lzq.dusk.testing.harness.DuskTestHarness" not in usage:
        raise GateError("R8 使用报告缺少 testing 包裁剪证据")
    retained = retained_framework_classes(mapping)
    if not retained:
        raise GateError("R8 映射没有映射到真实类名的 " + FRAMEWORK_PACKAGE_PREFIX + " 框架类，裁剪报告不可信")
    return {"trimmed": list(TRIM_REQUIRED_ABSENT),
            "retainedFrameworkClasses": len(retained),
            "facadeMapping": facade_mapping_line(mapping)}


def verify_consumer_proguard(text):
    """确认消费者没有新增混淆指令，也没有重新引入 1.x 规则。"""
    directives = [line.split("#", 1)[0].strip() for line in text.splitlines()]
    directives = [line for line in directives if line]
    if directives:
        raise GateError("消费者不得新增混淆指令：" + "；".join(directives))
    lowered = text.lower()
    if any(marker in lowered for marker in ("com.lzq.dawn", "eventbus", "baseapplicationlifecycle")):
        raise GateError("消费者规则包含 1.x 污染")
    return {"directives": 0}


def verify_consumer_artifact(root, sha256, ui_sha256=None):
    """确认夹具实际消费的归档与候选包内 AAR 逐字节一致；双坐标时必须恰好两个不同 AAR。"""
    root = Path(root)
    artifacts = [path for path in root.rglob("*.aar")
                 if "reports" not in path.relative_to(root).parts]
    expected = [sha256] if ui_sha256 is None else [sha256, ui_sha256]
    if len(artifacts) != len(expected):
        raise GateError("候选包 AAR 数量必须与消费者坐标数量一致：" + str(len(expected)))
    digests = [hashlib.sha256(path.read_bytes()).hexdigest() for path in artifacts]
    for digest, label in zip(expected, ("主库", "UI")):
        if digests.count(digest) != 1:
            raise GateError("消费者实际消费的" + label + "归档与候选 AAR 摘要不一致")
    if len(set(expected)) != len(expected):
        raise GateError("主库与 UI 的归档摘要不得相同")
    return digests


def consumer_evidence(root, version):
    """汇总消费者双坐标、R8 裁剪与混淆规则证据，供候选清单绑定与复核。"""
    consumer = Path(root) / "reports" / "consumer"
    single = verify_single_coordinate(read_text_evidence(consumer / "consumer-dependencies.txt"), version)
    verify_consumer_artifact(root, single["sha256"], single.get("uiSha256"))
    trimming = verify_r8_trimming(
        read_text_evidence(consumer / "r8-mapping.txt"),
        read_text_evidence(consumer / "r8-usage.txt"),
    )
    proguard = verify_consumer_proguard(read_text_evidence(consumer / "proguard-rules.pro"))
    evidence = {
        "coordinate": single["coordinate"],
        "sha256": single["sha256"],
        "dependencies": single["dependencyCount"],
        "trimmed": trimming["trimmed"],
        "proguardDirectives": proguard["directives"],
    }
    if "uiCoordinate" in single:
        evidence["uiCoordinate"] = single["uiCoordinate"]
        evidence["uiSha256"] = single["uiSha256"]
    return evidence


def validate_release_tag(tag, version):
    """只接受候选配置中的版本及其带小写版本前缀的标签，非法值抛出门禁异常。"""
    if not VERSION_PATTERN.fullmatch(version) or tag not in {version, "v" + version}:
        raise GateError("发布标签必须匹配候选配置版本，可使用小写版本前缀")
    return tag


TAG_BYPASS_ALWAYS = "always"
INTEGRATION_BYPASS = "Integration"
REPOSITORY_ROLE_BYPASS = "RepositoryRole"
REQUIRED_PERSONAL_TAG_RULES = {"deletion", "update"}


def _valid_tag_bypasses(actors, allowed_types):
    """确认旁路至多一个、类型受支持、标识为正整数且始终生效；空列表表示没有旁路。"""
    if not isinstance(actors, list) or len(actors) > 1:
        return False
    return all(
        isinstance(actor, dict) and actor.get("actor_type") in allowed_types
        and type(actor.get("actor_id")) is int and actor["actor_id"] > 0
        and actor.get("bypass_mode") == TAG_BYPASS_ALWAYS
        for actor in actors)


def _tag_rule_types(ruleset):
    """返回规则集声明的规则类型集合，规则结构不合法时返回 None。"""
    rules = ruleset.get("rules")
    if not isinstance(rules, list):
        return None
    return {rule.get("type") for rule in rules if isinstance(rule, dict)}


def _valid_tag_ruleset(ruleset):
    """按组织仓库与个人仓库两种形态核验标签规则集是否满足发布门禁。"""
    if not isinstance(ruleset, dict):
        return False
    if ruleset.get("target") != "tag" or ruleset.get("enforcement") != "active":
        return False
    conditions = ruleset.get("conditions")
    names = conditions.get("ref_name") if isinstance(conditions, dict) else None
    if not isinstance(names, dict) or not isinstance(names.get("include"), list):
        return False
    if "~ALL" not in names["include"] or names.get("exclude") != []:
        return False
    rule_types = _tag_rule_types(ruleset)
    if rule_types is None:
        return False
    bypasses = ruleset.get("bypass_actors")
    if "creation" in rule_types:
        # 形态 A：规则集拦截标签创建，仅允许单一自动化应用始终绕过；
        # 人工角色绕过会与创建限制自相矛盾，按非法策略拒绝。
        return _valid_tag_bypasses(bypasses, {INTEGRATION_BYPASS})
    # 形态 B：个人仓库不允许配置 GitHub Actions 应用旁路，创建环节交给发布门禁，
    # 规则集必须同时保护标签删除与移动，旁路至多一个自动化应用或仓库角色。
    if not REQUIRED_PERSONAL_TAG_RULES <= rule_types:
        return False
    return _valid_tag_bypasses(bypasses, {INTEGRATION_BYPASS, REPOSITORY_ROLE_BYPASS})


def validate_release_policy(policy):
    """核验接口返回的人工审核与标签规则集保护，缺失或存在非法绕过时拒绝发布。"""
    if not isinstance(policy, dict):
        raise GateError("发布策略格式错误")
    environment = policy.get("environment")
    if not isinstance(environment, dict):
        raise GateError("发布环境策略缺失")
    protections = environment.get("protection_rules", [])
    if not isinstance(protections, list) or not any(
            isinstance(rule, dict) and rule.get("type") == "required_reviewers"
            and isinstance(rule.get("reviewers"), list) and rule["reviewers"]
            for rule in protections):
        raise GateError("发布环境必须配置人工审核")
    rulesets = policy.get("rulesets")
    if not isinstance(rulesets, list):
        raise GateError("标签保护策略缺失")
    if not any(_valid_tag_ruleset(ruleset) for ruleset in rulesets):
        raise GateError(
            "必须配置覆盖全部标签且无排除项的有效标签规则集：拦截创建时仅允许单一自动化应用绕过；"
            "不拦截创建时必须同时保护标签删除与更新，且旁路至多一个自动化应用或仓库角色")


def read_release_policy(path):
    """读取本次接口查询保存的策略文件，不读取认证信息。"""
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as error:
        raise GateError("发布策略不可读取") from error


def authorize_tag_creation(root, manifest, commit, policy, tag, version):
    """候选、提交、远端策略及版本均符合约束时返回可创建标签，否则抛出门禁异常。"""
    verify_candidate(root, manifest, commit, version)
    validate_release_policy(policy)
    return validate_release_tag(tag, version)


def validate_jitpack(status_code, response_body, commit, tag, module=None):
    check_commit(commit)
    if not 200 <= status_code < 300:
        raise GateError("发布渠道请求失败，状态码：" + str(status_code))
    try:
        result = json.loads(response_body)
    except (json.JSONDecodeError, UnicodeDecodeError, TypeError) as error:
        raise GateError("发布渠道未返回合法数据") from error
    if not isinstance(result, dict) or result.get("status") != "ok":
        raise GateError("发布渠道构建未成功")
    if result.get("commit") != commit or result.get("version") != tag:
        raise GateError("发布渠道提交或版本与候选不一致")
    modules = result.get("modules")
    if not isinstance(modules, list):
        raise GateError("发布渠道未声明模块列表")
    # 单产物仓库的 JitPack 响应 modules 为空，只有多模块响应才校验模块名。
    if module and modules and module not in modules:
        raise GateError("发布渠道未声明预期模块")
    return result


def probe_url(url, timeout=30):
    """用 HEAD 探测发布渠道文件；部分渠道不支持 HEAD 时回退 GET。"""
    for method in ("HEAD", "GET"):
        try:
            request = Request(url, method=method, headers={
                "Accept": "*/*",
                "User-Agent": "DuskMVX-release-gate",
            })
            with urlopen(request, timeout=timeout) as response:
                return 200 <= response.status < 300
        except HTTPError as error:
            if method == "HEAD" and error.code in (405, 501):
                continue
            return False
        except (URLError, TimeoutError, OSError):
            return False
    return False


def verify_aggregate_pom(data, version):
    """核对仓库级入口及其直接依赖，防止依赖管理或间接依赖掩盖缺失模块。"""
    try:
        root = ET.fromstring(data)
    except ET.ParseError as error:
        raise GateError("聚合描述文件格式错误") from error

    def field(node, name, default=""):
        return node.findtext("{*}" + name, default).strip()

    def coordinate(node):
        return tuple(field(node, name) for name in ("groupId", "artifactId", "version"))

    if coordinate(root) != (SINGLE_GROUP, SINGLE_ARTIFACT, version):
        raise GateError("仓库级坐标不匹配")
    actual = [coordinate(node) + (field(node, "type"), field(node, "scope", "compile"),
                                  field(node, "optional", "false"), field(node, "classifier"))
              for node in root.findall("{*}dependencies/{*}dependency")]
    expected = [("com.github.asasa868.DuskMVX", name, version, "aar", "compile", "false", "")
                for name in ("dusk", "ui")]
    if sorted(actual) != expected:
        raise GateError("聚合入口必须直接依赖同版主库与界面库归档")


def fetch_jitpack(url, commit, tag, module=None, artifacts=(), timeout=0, interval=0):
    if not url.startswith("https://jitpack.io/api/builds/"):
        raise GateError("只允许查询指定发布渠道")
    deadline = time.monotonic() + timeout
    last_error = "尚未返回可下载产物"
    while True:
        try:
            request = Request(url, headers={"Accept": "application/json", "User-Agent": "DuskMVX-release-gate"})
            with urlopen(request, timeout=60) as response:
                body = response.read()
            try:
                payload = json.loads(body)
            except (json.JSONDecodeError, UnicodeDecodeError, TypeError) as error:
                raise GateError("发布渠道未返回合法数据") from error
            if isinstance(payload, dict) and str(payload.get("status", "")).lower() == "error":
                raise GateError("发布渠道构建未成功")
            result = validate_jitpack(200, body, commit, tag, module)
            version = str(result.get("version", tag))
            resolved = [artifact.replace("{version}", version).replace("{tag}", tag)
                        for artifact in artifacts]
            if all(probe_url(artifact) for artifact in resolved):
                if any("/ui/" in artifact for artifact in resolved):
                    if sorted(result["modules"]) != ["dusk", "ui"]:
                        raise GateError("渠道模块清单不匹配")
                    aggregate = f"https://jitpack.io/com/github/asasa868/DuskMVX/{version}/DuskMVX-{version}.pom"
                    with urlopen(aggregate, timeout=30) as response:
                        verify_aggregate_pom(response.read(), version)
                return result
            last_error = "构建产物尚不可下载"
        except GateError as error:
            last_error = str(error)
        except (HTTPError, URLError, TimeoutError, OSError) as error:
            last_error = "发布渠道网络请求失败"
        if time.monotonic() >= deadline:
            raise GateError("发布渠道未在限定时间内就绪：" + last_error)
        time.sleep(max(interval, 0))


def central_artifact_urls(base_url, group, artifact, version):
    path = group.replace(".", "/")
    prefix = base_url.rstrip("/") + "/" + path + "/" + artifact + "/" + version + "/" + artifact + "-" + version
    return [prefix + suffix for suffix in (".pom", ".aar", "-sources.jar", ".module")]


def verify_central(base_url, group, artifact, version, timeout=0, interval=0):
    """确认 Maven Central 已可下载完整产物，并校验 POM 坐标。"""
    urls = central_artifact_urls(base_url, group, artifact, version)
    deadline = time.monotonic() + timeout
    while True:
        missing = [url for url in urls if not probe_url(url)]
        if not missing:
            try:
                request = Request(urls[0], headers={"Accept": "application/xml", "User-Agent": "DuskMVX-release-gate"})
                with urlopen(request, timeout=60) as response:
                    pom = response.read().decode("utf-8", "replace")
            except (HTTPError, URLError, TimeoutError, OSError) as error:
                raise GateError("Central POM 不可读取") from error
            if (f"<groupId>{group}</groupId>" not in pom
                    or f"<artifactId>{artifact}</artifactId>" not in pom
                    or f"<version>{version}</version>" not in pom):
                raise GateError("Central POM 坐标不一致")
            return urls
        if time.monotonic() >= deadline:
            raise GateError("Central 产物未在限定时间内就绪：" + ", ".join(missing))
        time.sleep(max(interval, 0))


def main(argv=None):
    parser = argparse.ArgumentParser(description="候选发布校验")
    commands = parser.add_subparsers(dest="command", required=True)
    record = commands.add_parser("record")
    record.add_argument("--root", required=True)
    record.add_argument("--manifest", required=True)
    record.add_argument("--commit", required=True)
    record.add_argument("--check", action="append", default=[])
    record.add_argument("--version", required=True)
    verify = commands.add_parser("verify")
    verify.add_argument("--root", required=True)
    verify.add_argument("--manifest", required=True)
    verify.add_argument("--commit", required=True)
    verify.add_argument("--version", required=True)
    channel = commands.add_parser("jitpack")
    channel.add_argument("--url", required=True)
    channel.add_argument("--commit", required=True)
    channel.add_argument("--tag", required=True)
    channel.add_argument("--module")
    channel.add_argument("--artifact-url", action="append", default=[])
    channel.add_argument("--timeout", type=int, default=1800)
    channel.add_argument("--interval", type=int, default=30)
    central = commands.add_parser("central")
    central.add_argument("--base-url", default="https://repo1.maven.org/maven2")
    central.add_argument("--group", required=True)
    central.add_argument("--artifact", required=True)
    central.add_argument("--version", required=True)
    central.add_argument("--timeout", type=int, default=1800)
    central.add_argument("--interval", type=int, default=30)
    tag = commands.add_parser("tag")
    tag.add_argument("--tag", required=True)
    tag.add_argument("--version", required=True)
    policy = commands.add_parser("policy")
    policy.add_argument("--path", required=True)
    authorize = commands.add_parser("authorize-tag")
    authorize.add_argument("--root", required=True)
    authorize.add_argument("--manifest", required=True)
    authorize.add_argument("--commit", required=True)
    authorize.add_argument("--policy", required=True)
    authorize.add_argument("--tag", required=True)
    authorize.add_argument("--version", required=True)
    args = parser.parse_args(argv)
    try:
        if args.command == "record":
            checks = {}
            for item in args.check:
                name, separator, value = item.partition("=")
                if not separator or name in checks:
                    raise GateError("检查参数重复或格式错误")
                checks[name] = value
            record_candidate(args.root, args.manifest, args.commit, checks, args.version)
        elif args.command == "verify":
            verify_candidate(args.root, args.manifest, args.commit, args.version)
        elif args.command == "tag":
            validate_release_tag(args.tag, args.version)
        elif args.command == "policy":
            validate_release_policy(read_release_policy(args.path))
        elif args.command == "authorize-tag":
            authorize_tag_creation(args.root, args.manifest, args.commit,
                                   read_release_policy(args.policy), args.tag, args.version)
        elif args.command == "central":
            verify_central(args.base_url, args.group, args.artifact, args.version,
                           args.timeout, args.interval)
        else:
            fetch_jitpack(args.url, args.commit, args.tag, args.module,
                          args.artifact_url, args.timeout, args.interval)
        print("发布门禁通过")
    except GateError as error:
        print(str(error), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())

