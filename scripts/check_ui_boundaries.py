# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/22 14:10
# @version 2.10.0
# @description 检查 UI 发布边界、阅读业务隔离与自绘组件回归
"""检查 dusk-ui、根发布模块与非阅读业务边界，违规时返回非零退出码。"""
import argparse
from pathlib import Path
import re
import sys

if __package__:
    from . import dependency_boundaries
else:
    import dependency_boundaries


ROOT = Path(__file__).resolve().parents[1]
SOURCE_SUFFIXES = {".kt", ".java"}
UI_CONSUMER_FIXTURES = ("consumer-ui-core", "consumer-ui-studio")
UI_SOURCE_ROOTS = (
    ("dusk-ui/src/main", True, True),
    ("dusk-ui/src/test", False, True),
) + tuple(
    (f"scripts/fixtures/{fixture}/src/{source_set}", source_set == "main", source_set != "androidTest")
    for fixture in UI_CONSUMER_FIXTURES
    for source_set in ("main", "test", "androidTest")
)
FORBIDDEN_PRODUCTION_PACKAGES = (
    "com.lzq.dusk.camera", "com.lzq.dusk.media", "com.lzq.dusk.push",
    "com.lzq.dusk.session", "com.lzq.dusk.network", "com.lzq.dusk.storage",
    "com.lzq.dusk.webview", "com.lzq.dusk.navigation", "com.lzq.dusk.work",
    "com.lzq.dusk.auth", "com.lzq.dusk.debug", "com.lzq.dusk.telemetry",
    "com.lzq.dusk.testing", "androidx.appcompat", "androidx.fragment",
    "com.google.gson", "io.reactivex", "org.greenrobot.eventbus", "com.lzq.dawn",
    "com.google.auto.service", "androidx.media3", "androidx.camera",
    "androidx.compose.material.icons", "com.google.android.material",
    "org.junit", "junit", "kotlin.test", "kotlinx.coroutines.test",
    "org.robolectric", "okhttp3.mockwebserver", "mockwebserver3",
    "androidx.compose.ui.test", "androidx.test", "io.github.takahirom.roborazzi",
)
ALLOWED_DIRECT_DUSK_DEPENDENCY = "io.github.asasa868:Dusk-ui"
DEPENDENCY_DECLARATION_PATTERN = re.compile(
    r"\b(implementation|api|compileOnly|runtimeOnly|annotationProcessor|"
    r"[A-Za-z_]\w*(?:Implementation|Api|CompileOnly|RuntimeOnly|AnnotationProcessor)|add)\s*\("
)
FORBIDDEN_FIXTURE_REFERENCE = re.compile(r"(?:^|[/:.])(?:examples|ui-modules)(?:$|[/:.])|\bcom\.example\b")
TEST_DEPENDENCY_PATTERN = re.compile(
    r"(?:junit|robolectric|roborazzi|mockwebserver|mockk|mockito)|"
    r"androidx\.test:|androidx\.compose\.ui:ui-test|kotlinx-coroutines-test|kotlin-test"
)
GRADLE_CONFIG_NAMES = {
    "settings.gradle.kts",
    "build.gradle.kts",
    "settings.gradle",
    "build.gradle",
    "gradle.properties",
}
READING_PACKAGE = "com.lzq.dusk.ui.modules"
READING_BUSINESS_TYPES = frozenset({
    "Account",
    "AccountGateway",
    "AccountLabels",
    "AccountPage",
    "Accounts",
    "AgreementPage",
    "Favorites",
    "FavoritesPage",
    "FeedbackGateway",
    "FeedbackPage",
    "GuestGateway",
    "History",
    "HistoryPage",
    "LocalFeedback",
    "LocalSearch",
    "MemoryRecords",
    "MemorySessions",
    "MemorySettings",
    "Message",
    "MessageLabels",
    "MessagePage",
    "MessageSource",
    "Messages",
    "ModulePage",
    "Record",
    "RecordStore",
    "RecordStoreKt",
    "SearchKt",
    "SearchLabels",
    "SearchPage",
    "SearchSource",
    "SessionStore",
    "Sessions",
    "Setting",
    "SettingsKt",
    "SettingsPage",
    "SettingsSource",
    "SignIn",
    "SignInMode",
    "AboutPage",
    "preferenceRecords",
})
ALLOWED_MATERIAL3_IMPORTS = frozenset({
    "androidx.compose.material3.ColorScheme",
    "androidx.compose.material3.LocalContentColor",
    "androidx.compose.material3.MaterialTheme",
    "androidx.compose.material3.MotionScheme",
    "androidx.compose.material3.Shapes",
    "androidx.compose.material3.Typography",
    "androidx.compose.material3.darkColorScheme",
    "androidx.compose.material3.dynamicDarkColorScheme",
    "androidx.compose.material3.dynamicLightColorScheme",
    "androidx.compose.material3.lightColorScheme",
})
ALLOWED_PUBLISH_FILES = frozenset({
    "dusk/build.gradle.kts",
    "dusk-ui/build.gradle.kts",
})
IMPORT_PATTERN = re.compile(
    r"(?m)^\s*(?:package|import)\s+(?:static\s+)?([A-Za-z_][\w.]*(?:\.\*)?)"
)
MATERIAL3_IMPORT_PATTERN = re.compile(
    r"(?m)^\s*import\s+(androidx\.compose\.material3\.(?:\*|[A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*))"
)
MATERIAL3_REFERENCE_PATTERN = re.compile(
    r"\bandroidx\.compose\.material3\.([A-Za-z_]\w*)"
)
INCLUDE_PATTERN = re.compile(r"\binclude\s*\(([^)]*)\)", re.DOTALL)
STRING_PATTERN = re.compile(r'"([^"]+)"|\'([^\']+)\'')
MAVEN_PUBLISH_PATTERN = re.compile(
    r'\b(?:maven-publish|MavenPublication|mavenPublish)\b|\bpublishing\s*\{'
)
UI_MODULES_PUBLISH_PATTERN = re.compile(
    r"\b(?:maven-publish|MavenPublication|publishing)\b|\bPUBLISH_[A-Z0-9_]+\b|"
    r"\b(?:groupId|artifactId)\b"
)


def strip_comments_and_strings(text, strip_strings=False, keep_expressions=False):
    """移除注释，并按需用空格替换字符串，保留换行以维持行号。"""
    output = list(text)
    length = len(text)

    def blank(start, end):
        for index in range(start, min(end, length)):
            if output[index] != "\n":
                output[index] = " "

    index = 0
    expressions = []
    quote = None
    while index < length:
        if quote:
            if text.startswith(quote, index):
                index += len(quote)
                if strip_strings:
                    blank(start, index)
                quote = None
            elif len(quote) == 1 and text[index] == "\\":
                index += 2
            elif keep_expressions and quote != "'" and text.startswith("${", index):
                # 字面量内的模板表达式是可执行代码，花括号可再嵌套字符串与表达式。
                expressions.append((quote, 1))
                index += 2
                blank(start, index)
                quote = None
            else:
                index += 1
            continue
        if expressions and text[index] in "{}":
            outer, depth = expressions.pop()
            depth += 1 if text[index] == "{" else -1
            if depth:
                expressions.append((outer, depth))
            else:
                quote, start = outer, index
            index += 1
            continue
        if text.startswith("//", index):
            end = index + 2
            while end < length and text[end] != "\n":
                end += 1
            blank(index, end)
            index = end
            continue
        if text.startswith("/*", index):
            end = index + 2
            depth = 1
            while end < length and depth:
                if text.startswith("/*", end):
                    depth += 1
                    end += 2
                elif text.startswith("*/", end):
                    depth -= 1
                    end += 2
                else:
                    end += 1
            blank(index, end)
            index = end
            continue
        if text[index] in ('"', "'"):
            start = index
            quote = '"""' if text.startswith('"""', index) else text[index]
            index += len(quote)
            continue
        index += 1
    if quote and strip_strings:
        blank(start, length)
    return "".join(output)


def line_number(text, offset):
    """将字符偏移换算为从 1 开始的行号。"""
    return text.count("\n", 0, offset) + 1


def add_violation(violations, seen, message):
    """按出现顺序记录唯一边界违规。"""
    if message not in seen:
        seen.add(message)
        violations.append(message)


def read_config_files(root):
    """收集参与发布和模块边界的 Gradle 配置与属性文件。"""
    files = []
    for path in sorted(root.rglob("*")):
        relative = path.relative_to(root)
        if any(part in {".git", ".gradle", ".idea", "build", "__pycache__"} for part in relative.parts):
            continue
        if path.is_file() and path.name in GRADLE_CONFIG_NAMES:
            files.append(path)
    return files


def check_ui_sources(root, violations, seen):
    """检查组件库与两个消费夹具，生产源码额外限制控件、重型能力和测试设施。"""
    for source_set, production, required in UI_SOURCE_ROOTS:
        source_root = root / source_set
        if not source_root.is_dir():
            if required:
                add_violation(violations, seen, f"缺少 UI 源码目录：{source_set}")
            continue
        for path in sorted(source_root.rglob("*")):
            if not path.is_file() or path.suffix not in SOURCE_SUFFIXES:
                continue
            relative = path.relative_to(root).as_posix()
            original = path.read_text(encoding="utf-8")
            without_comments = strip_comments_and_strings(original, strip_strings=False)
            code = strip_comments_and_strings(original, strip_strings=True)

            for match in IMPORT_PATTERN.finditer(code):
                symbol = match.group(1)
                if symbol == READING_PACKAGE or symbol.startswith(READING_PACKAGE + "."):
                    add_violation(
                        violations,
                        seen,
                        f"{relative}:{line_number(without_comments, match.start())} 禁止依赖阅读业务包 {symbol}",
                    )
                if symbol == "com.example" or symbol.startswith("com.example."):
                    add_violation(
                        violations,
                        seen,
                        f"{relative}:{line_number(without_comments, match.start())} 禁止依赖示例或 com.example {symbol}",
                    )
                if symbol == "examples" or symbol.startswith("examples."):
                    add_violation(
                        violations,
                        seen,
                        f"{relative}:{line_number(without_comments, match.start())} 禁止依赖 examples 包 {symbol}",
                    )

            if READING_PACKAGE in code:
                offset = code.index(READING_PACKAGE)
                add_violation(
                    violations,
                    seen,
                    f"{relative}:{line_number(code, offset)} 禁止引用阅读业务包 {READING_PACKAGE}",
                )

            for business_type in sorted(READING_BUSINESS_TYPES):
                match = re.search(
                    rf"(?<![A-Za-z0-9_]){re.escape(business_type)}(?![A-Za-z0-9_])",
                    code,
                )
                if match:
                    add_violation(
                        violations,
                        seen,
                        f"{relative}:{line_number(code, match.start())} 禁止引入阅读业务类型 {business_type}",
                    )

            for match in re.finditer(r"\b(?:com\.example|examples)(?:\.[A-Za-z_]\w*)+", code):
                add_violation(
                    violations, seen,
                    f"{relative}:{line_number(code, match.start())} 禁止引用示例或 com.example {match.group(0)}",
                )

            if not production:
                continue
            if source_set.startswith("scripts/fixtures/"):
                for match in re.finditer(r"\bcom\.lzq\.dusk\.(?!ui(?:\.|\b))[A-Za-z_][\w.]*", code):
                    add_violation(violations, seen,
                                  f"{relative}:{line_number(code, match.start())} 生产源码禁止直接主库引用 {match.group(0)}")
            for package in FORBIDDEN_PRODUCTION_PACKAGES:
                match = re.search(rf"(?<![\w.]){re.escape(package)}(?=\.|\b)", code)
                if match:
                    add_violation(
                        violations, seen,
                        f"{relative}:{line_number(code, match.start())} 生产源码禁止重型能力或测试设施 {package}",
                    )
            for match in MATERIAL3_IMPORT_PATTERN.finditer(code):
                imported = match.group(1)
                if imported not in ALLOWED_MATERIAL3_IMPORTS:
                    add_violation(
                        violations,
                        seen,
                        f"{relative}:{line_number(without_comments, match.start())} 禁止 Material3 控件或未白名单 import {imported}",
                    )
            for match in MATERIAL3_REFERENCE_PATTERN.finditer(code):
                symbol = match.group(1)
                qualified = "androidx.compose.material3." + symbol
                if qualified not in ALLOWED_MATERIAL3_IMPORTS:
                    add_violation(
                        violations,
                        seen,
                        f"{relative}:{line_number(code, match.start())} 禁止直接引用 Material3 控件或未白名单 API {qualified}",
                    )


def check_dusk_ui_build(root, violations, seen):
    """确认 dusk-ui 构建脚本不引入示例或 ui-modules。"""
    build_file = root / "dusk-ui" / "build.gradle.kts"
    if not build_file.is_file():
        add_violation(violations, seen, "缺少 dusk-ui/build.gradle.kts")
        return
    text = strip_comments_and_strings(build_file.read_text(encoding="utf-8"), strip_strings=False)
    forbidden = (
        (re.compile(r"(?<![\w-])ui-modules(?![\w-])"), "ui-modules"),
        (re.compile(r"examples/"), "examples/"),
        (re.compile(r"\bcom\.example\b"), "com.example"),
    )
    for pattern, label in forbidden:
        match = pattern.search(text)
        if match:
            add_violation(
                violations,
                seen,
                f"dusk-ui/build.gradle.kts:{line_number(text, match.start())} 禁止依赖 {label}",
            )


def check_root_settings(root, violations, seen):
    """确认根 settings 只注册 :dusk 与 :dusk-ui 两个发布模块。"""
    settings = root / "settings.gradle.kts"
    if not settings.is_file():
        add_violation(violations, seen, "缺少根 settings.gradle.kts")
        return
    text = strip_comments_and_strings(settings.read_text(encoding="utf-8"), strip_strings=False)
    includes = []
    for match in INCLUDE_PATTERN.finditer(text):
        for literal in STRING_PATTERN.finditer(match.group(1)):
            includes.append(literal.group(1) or literal.group(2))
    duplicates = sorted({name for name in includes if includes.count(name) > 1})
    if duplicates:
        add_violation(violations, seen, f"根 settings.gradle.kts 重复 include：{', '.join(duplicates)}")
    expected = {":dusk", ":dusk-ui"}
    actual = set(includes)
    missing = sorted(expected - actual)
    extra = sorted(actual - expected)
    if missing or extra:
        detail = []
        if missing:
            detail.append("缺少 " + "、".join(missing))
        if extra:
            detail.append("多出 " + "、".join(extra))
        add_violation(
            violations,
            seen,
            "根 settings.gradle.kts 只能包含 :dusk 与 :dusk-ui（" + "；".join(detail) + "）",
        )


def check_example_ui_modules(root, violations, seen):
    """确认示例内部 ui-modules 不配置发布插件或发布坐标。"""
    module_root = root / "examples" / "wanandroid" / "ui-modules"
    build_file = module_root / "build.gradle.kts"
    if not build_file.is_file():
        add_violation(violations, seen, "缺少 examples/wanandroid/ui-modules/build.gradle.kts")
        return
    for path in sorted(module_root.rglob("*")):
        if not path.is_file() or path.name not in GRADLE_CONFIG_NAMES:
            continue
        text = strip_comments_and_strings(path.read_text(encoding="utf-8"), strip_strings=False)
        match = UI_MODULES_PUBLISH_PATTERN.search(text)
        if match:
            relative = path.relative_to(root).as_posix()
            add_violation(
                violations,
                seen,
                f"{relative}:{line_number(text, match.start())} 示例 ui-modules 不得配置发布能力 {match.group(0)}",
            )


def check_publish_boundaries(root, violations, seen):
    """确认只有 dusk 与 dusk-ui 使用 maven-publish，且不存在 dusk-ui-skin 制品。"""
    for path in read_config_files(root):
        relative = path.relative_to(root).as_posix()
        text = strip_comments_and_strings(path.read_text(encoding="utf-8"), strip_strings=False)
        lowered_path = relative.lower()
        lowered_text = text.lower()
        if "dusk-ui-skin" in lowered_path or "dusk-ui-skin" in lowered_text or "ui-skin" in lowered_text:
            add_violation(violations, seen, f"{relative} 禁止出现 dusk-ui-skin 制品配置")
        if relative in ALLOWED_PUBLISH_FILES:
            continue
        match = MAVEN_PUBLISH_PATTERN.search(text)
        if match:
            add_violation(
                violations,
                seen,
                f"{relative}:{line_number(text, match.start())} 仅 dusk 与 dusk-ui 可以配置 maven-publish",
            )


def dependency_declarations(text):
    """提取常见依赖调用，借助脱敏文本匹配括号，避免扫描验证样例中的坐标。"""
    code = strip_comments_and_strings(text, strip_strings=True)
    for match in DEPENDENCY_DECLARATION_PATTERN.finditer(code):
        start = match.end()
        end = start
        depth = 1
        while end < len(code) and depth:
            depth += (code[end] == "(") - (code[end] == ")")
            end += 1
        arguments = text[start:end - 1] if not depth else text[start:]
        configuration = match.group(1)
        if configuration == "add":
            literal = re.match(r"\s*([\"'])([^\"']+)\1\s*,", arguments)
            if not literal:
                continue
            configuration = literal.group(2)
            arguments = arguments[literal.end():]
        yield configuration, arguments, match.start()


def check_ui_consumer_builds(root, violations, seen):
    """限定消费夹具直接依赖和复合构建入口，禁止示例模块与新增发布配置。"""
    for fixture in UI_CONSUMER_FIXTURES:
        fixture_root = root / "scripts" / "fixtures" / fixture
        direct_dusk = []
        for name in ("settings.gradle.kts", "build.gradle.kts"):
            path = fixture_root / name
            if not path.is_file():
                add_violation(violations, seen, f"缺少 UI 夹具配置：scripts/fixtures/{fixture}/{name}")
        for path in read_config_files(fixture_root):
            relative = path.relative_to(root).as_posix()
            text = strip_comments_and_strings(path.read_text(encoding="utf-8"), strip_strings=False)
            code = strip_comments_and_strings(text, strip_strings=True)
            for match in re.finditer(r"\b(include|includeBuild)\s*\(([^)]*)\)", text):
                if not re.match(r"(?:include|includeBuild)\s*\(", code[match.start():]):
                    continue
                for literal in STRING_PATTERN.finditer(match.group(2)):
                    target = literal.group(1) or literal.group(2)
                    if FORBIDDEN_FIXTURE_REFERENCE.search(target) or (
                        match.group(1) == "includeBuild" and target != "../../.."
                    ):
                        add_violation(
                            violations, seen,
                            f"{relative}:{line_number(text, match.start())} UI 夹具禁止 include 示例、ui-modules 或其他复合构建 {target}",
                        )
            for configuration, arguments, offset in dependency_declarations(text):
                literals = [item.group(1) or item.group(2) for item in STRING_PATTERN.finditer(arguments)]
                label = f"{relative}:{line_number(text, offset)}"
                if any(FORBIDDEN_FIXTURE_REFERENCE.search(value) for value in literals):
                    add_violation(violations, seen, f"{label} UI 夹具禁止依赖示例或 ui-modules")
                is_test = "test" in configuration.lower()
                if is_test:
                    if any(re.match(r"(?:io\.github\.asasa868|com\.github\.asasa868)(?=[:.]|$)", value)
                           for value in literals):
                        add_violation(violations, seen, f"{label} 测试依赖不得绕过唯一生产 Dusk 依赖")
                    continue
                argument_code = strip_comments_and_strings(arguments, strip_strings=True)
                if re.search(r"\bproject\s*\(", argument_code):
                    add_violation(violations, seen, f"{label} UI 夹具禁止直接生产 project 依赖")
                dusk_literals = [value for value in literals if re.match(
                    r"(?:io\.github\.asasa868|com\.github\.asasa868)(?=[:.]|$)", value
                )]
                if dusk_literals:
                    direct_dusk.extend(dusk_literals)
                    if (path != fixture_root / "build.gradle.kts" or
                            literals != [ALLOWED_DIRECT_DUSK_DEPENDENCY] or
                            arguments.strip() not in (f'"{ALLOWED_DIRECT_DUSK_DEPENDENCY}"', f"'{ALLOWED_DIRECT_DUSK_DEPENDENCY}'")):
                        add_violation(
                            violations, seen,
                            f"{label} 唯一直接生产 Dusk 依赖必须为无版本 {ALLOWED_DIRECT_DUSK_DEPENDENCY}",
                        )
                for value in literals:
                    if (configuration == "debugImplementation" and
                            value == "androidx.compose.ui:ui-test-manifest"):
                        continue
                    if TEST_DEPENDENCY_PATTERN.search(value):
                        add_violation(violations, seen, f"{label} 生产依赖禁止测试设施 {value}")
        if direct_dusk != [ALLOWED_DIRECT_DUSK_DEPENDENCY]:
            add_violation(
                violations, seen,
                f"scripts/fixtures/{fixture} 必须且只能声明一个无版本直接生产 Dusk 依赖 {ALLOWED_DIRECT_DUSK_DEPENDENCY}",
            )


def check(root=ROOT):
    """执行全部 UI 边界检查并返回违规描述列表。"""
    root = Path(root).resolve()
    violations = []
    seen = set()
    check_ui_sources(root, violations, seen)
    check_dusk_ui_build(root, violations, seen)
    check_root_settings(root, violations, seen)
    check_example_ui_modules(root, violations, seen)
    check_publish_boundaries(root, violations, seen)
    check_ui_consumer_builds(root, violations, seen)
    for directory in ("dusk/src/main", "dusk/src/debug", "dusk/src/release", "dusk-ui/src/main"):
        for path in sorted((root / directory).rglob("*")):
            if path.suffix not in SOURCE_SUFFIXES or not path.is_file():
                continue
            code = strip_comments_and_strings(path.read_text(encoding="utf-8"), strip_strings=True,
                                              keep_expressions=path.suffix == ".kt")
            violations.extend(dependency_boundaries.violations(path.relative_to(root).as_posix(), code))
    return violations


def main(arguments=None):
    """命令行入口：默认检查当前仓库，存在违规时返回 1。"""
    parser = argparse.ArgumentParser(description="检查 DuskMVX UI 发布与自绘边界")
    parser.add_argument("root", nargs="?", default=str(ROOT), help="待检查仓库根目录")
    options = parser.parse_args(arguments)
    violations = check(Path(options.root))
    if violations:
        print(f"UI 边界检查失败：{len(violations)} 项", file=sys.stderr)
        for violation in violations:
            print(f"- {violation}", file=sys.stderr)
        return 1
    print("UI 边界检查通过，已核对主库 main、debug、release 与组件库 main 的依赖方向及发布边界")
    return 0


if __name__ == "__main__":
    sys.exit(main())
