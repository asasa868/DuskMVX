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


ROOT = Path(__file__).resolve().parents[1]
SOURCE_SUFFIXES = {".kt", ".java"}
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


def strip_comments_and_strings(text, strip_strings=False):
    """移除注释，并按需用空格替换字符串，保留换行以维持行号。"""
    output = list(text)
    length = len(text)

    def blank(start, end):
        for index in range(start, end):
            if output[index] != "\n":
                output[index] = " "

    index = 0
    while index < length:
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
        if text.startswith('"""', index):
            end = index + 3
            while end < length and not text.startswith('"""', end):
                end += 1
            if end < length:
                end += 3
            if strip_strings:
                blank(index, end)
            index = end
            continue
        if text[index] in ('"', "'"):
            quote = text[index]
            end = index + 1
            while end < length:
                if text[end] == "\\":
                    end += 2
                    continue
                if text[end] == quote:
                    end += 1
                    break
                end += 1
            if strip_strings:
                blank(index, end)
            index = end
            continue
        index += 1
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
    """检查 dusk-ui 主源集与测试源集的业务、示例和 Material3 控件边界。"""
    for source_set in ("dusk-ui/src/main", "dusk-ui/src/test"):
        source_root = root / source_set
        if not source_root.is_dir():
            add_violation(violations, seen, f"缺少 UI 源码目录：{source_set}")
            continue
        for path in sorted(source_root.rglob("*")):
            if not path.is_file() or path.suffix not in SOURCE_SUFFIXES:
                continue
            relative = path.relative_to(root).as_posix()
            original = path.read_text(encoding="utf-8")
            without_comments = strip_comments_and_strings(original, strip_strings=False)
            code = strip_comments_and_strings(original, strip_strings=True)

            for match in IMPORT_PATTERN.finditer(without_comments):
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

            if source_set != "dusk-ui/src/main":
                continue
            for match in MATERIAL3_IMPORT_PATTERN.finditer(without_comments):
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
    print("UI 边界检查通过：dusk-ui 无业务/示例/Material3 控件回归，发布模块与 ui-modules 边界保持收口")
    return 0


if __name__ == "__main__":
    sys.exit(main())
