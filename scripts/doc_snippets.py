#!/usr/bin/env python3
"""DuskMVX 文档代码块与真实源码锚点同源同步及 CI 校验工具。"""

from __future__ import annotations

import argparse
import difflib
from pathlib import Path
import re
import sys
import textwrap
from urllib.parse import unquote

# 强制全代码块绑定同源锚点的受管文档清单；1.x 用法指南已随 2.0 移除
DEFAULT_MANAGED_DOCS = [
    "docs/dusk-2.0-quick-start.zh-CN.md",
    "docs/dusk-2.0-migration-from-1.7.zh-CN.md",
    "docs/dusk-2.0-rollback-to-1.7.zh-CN.md",
    "docs/dusk-2.1-offline-first.zh-CN.md",
    "docs/dusk-2.1-upgrade-from-2.0.zh-CN.md",
    "docs/dusk-2.2-navigation-auth.zh-CN.md",
    "docs/dusk-2.2-upgrade-from-2.1.zh-CN.md",
    "docs/dusk-2.3-media-camera.zh-CN.md",
    "docs/dusk-2.3-upgrade-from-2.2.zh-CN.md",
    "docs/dusk-2.4-runtime-capabilities.zh-CN.md",
    "docs/dusk-2.4-upgrade-from-2.3.zh-CN.md",
    "docs/dusk-2.4-recipes.zh-CN.md",
    "docs/dusk-2.5-ui.zh-CN.md",
    "docs/dusk-2.5-upgrade-from-2.4.zh-CN.md",
    "docs/dusk-2.6-reliability.zh-CN.md",
    "docs/dusk-2.6-ui.zh-CN.md",
    "docs/dusk-2.6-upgrade-from-2.5.zh-CN.md",
    "docs/dusk-2.7-modules.zh-CN.md",
    "docs/dusk-2.7-operations.zh-CN.md",
    "docs/dusk-2.7-compliance.zh-CN.md",
    "docs/dusk-2.7-starter.zh-CN.md",
    "docs/dusk-2.7-upgrade-from-2.6.zh-CN.md",
    "docs/dusk-2.8-adaptation.zh-CN.md",
    "docs/dusk-2.8-media.zh-CN.md",
    "docs/dusk-2.8-upgrade-from-2.7.zh-CN.md",
]

# 明确不强制绑定源码锚点的文档及原因；新增含 Kotlin/Java 代码块的文档必须先归类。
EXEMPT_DOCS = {
    "README.md": "项目总览与快速开始示例，面向首次接入而非单一源码摘录",
    "docs/dusk-2.10-upgrade-from-2.9.zh-CN.md": "迁移前后对照与外部宿主接入示例，仓库无对应源码锚点",
    "docs/integration.md": "接入总览的最小依赖声明示例，不是单一源码摘录",
    "docs/ui/README.md": "界面库入口与主题用法示意，按宿主组合方式展示",
    "docs/ui/components.md": "多个组件的宿主用法示例，参数组合由文档独立维护",
    "docs/ui/glass.md": "玻璃主题 opt-in 组合示例，演示层次关系而非源码摘录",
    "docs/ui/preview.md": "固定预览调用示例；文件已声明不在强制受管清单且无源码锚点",
    "docs/ui/theme.md": "主题组合示例，覆盖多种宿主页面写法",
    "docs/showcase/wanandroid/README.md": "示例工程主题组合示例，依赖示例私有实现",
    "docs/showcase/wanandroid/modules.md": "阅读业务模块 import 对照示例",
}

REGION_START_RE = re.compile(r"^\s*//\s*region\s+snippet:([A-Za-z0-9._-]+)\s*$")
REGION_END_RE = re.compile(r"^\s*//\s*endregion(?:\s+snippet:([A-Za-z0-9._-]+))?\s*$")

SNIPPET_BEGIN_RE = re.compile(
    r"^\s*<!--\s*snippet:begin\s+id=([A-Za-z0-9._-]+)\s+source=([^\s>]+)\s*-->\s*$"
)
SNIPPET_END_RE = re.compile(r"^\s*<!--\s*snippet:end\s+id=([A-Za-z0-9._-]+)\s*-->\s*$")
COMPILE_FAIL_RE = re.compile(r'^\s*<!--\s*snippet:compile-fail\s+reason="([^"]+)"\s*-->\s*$')
FENCE_OPEN_RE = re.compile(r"^\s*```([A-Za-z0-9_-]*)\s*$")
FENCE_CLOSE_RE = re.compile(r"^\s*```\s*$")
MD_LINK_RE = re.compile(r"!?\[[^\]]*\]\(([^)]+)\)")


def extract_source_snippets(source_path: Path) -> dict[str, str]:
    """从单个源码文件中提取全部 // region snippet:<id> 片段并规范缩进与换行。"""
    lines = source_path.read_text(encoding="utf-8").splitlines()
    snippets: dict[str, str] = {}
    stack: list[tuple[str, list[str]]] = []

    for line_no, line in enumerate(lines, start=1):
        start_m = REGION_START_RE.match(line)
        if start_m:
            sid = start_m.group(1)
            if sid in snippets or any(item[0] == sid for item in stack):
                raise ValueError(f"{source_path}:{line_no} 存在重复的 snippet 锚点 id={sid}")
            stack.append((sid, []))
            continue

        end_m = REGION_END_RE.match(line)
        if end_m:
            if not stack:
                raise ValueError(f"{source_path}:{line_no} 出现多余的 endregion 标记")
            closed_id = end_m.group(1)
            open_id, buf = stack.pop()
            if closed_id is not None and closed_id != open_id:
                raise ValueError(
                    f"{source_path}:{line_no} endregion 标识不匹配：期望 {open_id}，实际 {closed_id}"
                )
            raw_block = "\n".join(buf)
            dedented = textwrap.dedent(raw_block).strip("\n")
            snippets[open_id] = dedented
            continue

        # 支持嵌套 region：将非内层标记行同时写入当前激活栈上的所有片段
        for _, buf in stack:
            buf.append(line)

    if stack:
        unclosed = ", ".join(item[0] for item in stack)
        raise ValueError(f"{source_path} 存在未闭合的 snippet 锚点：{unclosed}")

    return snippets


def load_snippet(root: Path, source_rel: str, snippet_id: str, cache: dict[Path, dict[str, str]]) -> str:
    """加载并缓存指定源码锚点的规范化代码文本。"""
    source_path = (root / source_rel).resolve()
    if not source_path.is_file():
        raise FileNotFoundError(f"引用的源码文件不存在：{source_rel}")
    if source_path not in cache:
        cache[source_path] = extract_source_snippets(source_path)
    mapping = cache[source_path]
    if snippet_id not in mapping:
        raise KeyError(f"源码 {source_rel} 中未找到锚点 snippet:{snippet_id}")
    return mapping[snippet_id]


def process_markdown_file(
    root: Path,
    md_path: Path,
    is_managed: bool,
    sync: bool,
    cache: dict[Path, dict[str, str]],
) -> list[str]:
    """校验（或同步）单篇 Markdown 文档内的全部同源锚点与受管代码块。"""
    errors: list[str] = []
    rel_md = md_path.relative_to(root).as_posix()
    orig_text = md_path.read_text(encoding="utf-8")
    lines = orig_text.splitlines()

    output_lines: list[str] = []
    i = 0
    n = len(lines)
    pending_compile_fail = False

    while i < n:
        line = lines[i]

        # 检查是否声明了允许无源码锚点的编译失败/伪代码反例豁免
        if COMPILE_FAIL_RE.match(line):
            pending_compile_fail = True
            output_lines.append(line)
            i += 1
            continue

        # 遇到同源区块起始注释
        begin_m = SNIPPET_BEGIN_RE.match(line)
        if begin_m:
            pending_compile_fail = False
            sid = begin_m.group(1)
            source_rel = begin_m.group(2)
            output_lines.append(line)
            i += 1

            if i >= n:
                errors.append(f"{rel_md}:{i} snippet:begin id={sid} 缺少围栏代码块与结束标记")
                break

            fence_open = FENCE_OPEN_RE.match(lines[i])
            if not fence_open:
                errors.append(f"{rel_md}:{i + 1} snippet:begin id={sid} 后必须紧跟 ``` 代码块")
                continue

            open_fence_line = lines[i]
            i += 1
            body_lines: list[str] = []
            found_close_fence = False
            while i < n:
                if FENCE_CLOSE_RE.match(lines[i]):
                    found_close_fence = True
                    close_fence_line = lines[i]
                    i += 1
                    break
                body_lines.append(lines[i])
                i += 1

            if not found_close_fence:
                errors.append(f"{rel_md}:{i} snippet:begin id={sid} 代码块未闭合 ```")
                break

            if i >= n or not SNIPPET_END_RE.match(lines[i]):
                errors.append(f"{rel_md}:{i + 1} snippet id={sid} 缺少匹配的 <!-- snippet:end id={sid} -->")
                continue

            end_m = SNIPPET_END_RE.match(lines[i])
            if end_m.group(1) != sid:
                errors.append(
                    f"{rel_md}:{i + 1} snippet:end 标识不匹配：期望 {sid}，实际 {end_m.group(1)}"
                )

            end_comment_line = lines[i]
            i += 1

            try:
                expected_code = load_snippet(root, source_rel, sid, cache)
            except (FileNotFoundError, KeyError, ValueError) as exc:
                errors.append(f"{rel_md}: {exc}")
                output_lines.append(open_fence_line)
                output_lines.extend(body_lines)
                output_lines.append(close_fence_line)
                output_lines.append(end_comment_line)
                continue

            actual_code = "\n".join(body_lines).strip("\n")
            if actual_code != expected_code:
                if sync:
                    output_lines.append(open_fence_line)
                    if expected_code:
                        output_lines.extend(expected_code.split("\n"))
                    output_lines.append(close_fence_line)
                    output_lines.append(end_comment_line)
                    continue
                diff = "\n".join(
                    difflib.unified_diff(
                        actual_code.splitlines(),
                        expected_code.splitlines(),
                        fromfile=f"{rel_md}#{sid}",
                        tofile=f"{source_rel}#region:{sid}",
                        lineterm="",
                    )
                )
                errors.append(f"{rel_md} 锚点 id={sid} 与源码 {source_rel} 不一致：\n{diff}")

            output_lines.append(open_fence_line)
            output_lines.extend(body_lines)
            output_lines.append(close_fence_line)
            output_lines.append(end_comment_line)
            continue

        # 处理未纳入 snippet:begin 的普通围栏代码块
        fence_open = FENCE_OPEN_RE.match(line)
        if fence_open:
            lang = fence_open.group(1).lower()
            is_code_fence = lang in ("kotlin", "kt", "java")
            if is_managed and is_code_fence and not pending_compile_fail:
                errors.append(
                    f"{rel_md}:{i + 1} 受管文档中的 {lang} 代码块必须绑定 <!-- snippet:begin ... --> 或 <!-- snippet:compile-fail reason=\"...\" -->"
                )
            pending_compile_fail = False
            output_lines.append(line)
            i += 1
            while i < n:
                output_lines.append(lines[i])
                if FENCE_CLOSE_RE.match(lines[i]):
                    i += 1
                    break
                i += 1
            continue

        # 遇到多余的 snippet:end
        if SNIPPET_END_RE.match(line):
            errors.append(f"{rel_md}:{i + 1} 出现孤立的 snippet:end 标记")
            output_lines.append(line)
            i += 1
            continue

        if line.strip():
            pending_compile_fail = False
        output_lines.append(line)
        i += 1

    if sync and not errors:
        new_text = "\n".join(output_lines) + ("\n" if orig_text.endswith("\n") or output_lines else "")
        if new_text != orig_text:
            md_path.write_text(new_text, encoding="utf-8")

    return errors


def contains_code_fence(text: str) -> bool:
    """判断 Markdown 是否存在 kotlin/java 代码围栏，用于未归类文档检查。"""
    for line in text.splitlines():
        fence = FENCE_OPEN_RE.match(line)
        if fence and fence.group(1).lower() in ("kotlin", "kt", "java"):
            return True
    return False


def check_relative_links(root: Path) -> list[str]:
    """校验 README.md 与 docs/**/*.md 中所有相对路径链接是否存在。"""
    errors: list[str] = []
    targets: list[Path] = []
    readme = root / "README.md"
    if readme.is_file():
        targets.append(readme)
    docs_dir = root / "docs"
    if docs_dir.exists():
        targets.extend(sorted(docs_dir.rglob("*.md")))

    for md_path in targets:
        rel_md = md_path.relative_to(root).as_posix()
        text = md_path.read_text(encoding="utf-8")
        in_fence = False
        for line_no, line in enumerate(text.splitlines(), start=1):
            if FENCE_OPEN_RE.match(line) or FENCE_CLOSE_RE.match(line):
                in_fence = not in_fence
                continue
            if in_fence:
                continue
            for match in MD_LINK_RE.finditer(line):
                raw_target = match.group(1).strip()
                if not raw_target or raw_target.startswith(("http://", "https://", "mailto:", "#")):
                    continue
                target_no_anchor = unquote(raw_target.split("#", 1)[0].split(" ", 1)[0])
                if not target_no_anchor:
                    continue
                resolved = (md_path.parent / target_no_anchor).resolve()
                if not resolved.exists():
                    errors.append(f"{rel_md}:{line_no} 相对链接目标不存在：{raw_target}")
    return errors


def run_tool(
    root: Path,
    sync: bool = False,
    managed_docs: list[str] | None = None,
    skip_links: bool = False,
) -> tuple[bool, list[str], int]:
    """执行完整同源同步/检查与链接核验，返回 (是否成功, 错误列表, 检查文档数)。"""
    root = root.resolve()
    managed_set = set(managed_docs if managed_docs is not None else DEFAULT_MANAGED_DOCS)
    all_errors: list[str] = []
    cache: dict[Path, dict[str, str]] = {}

    md_files: list[Path] = []
    docs_dir = root / "docs"
    if docs_dir.exists():
        md_files.extend(sorted(docs_dir.rglob("*.md")))
    readme = root / "README.md"
    if readme.is_file():
        md_files.append(readme)

    # 先校验所有显式受管文档是否已存在，若缺失明确报告
    for rel in sorted(managed_set):
        if not (root / rel).is_file():
            all_errors.append(f"受管文档不存在：{rel}")
    if managed_docs is None:
        for rel in sorted(EXEMPT_DOCS):
            if rel in managed_set:
                all_errors.append(f"受管文档与豁免清单冲突：{rel}")
            if not (root / rel).is_file():
                all_errors.append(f"豁免文档不存在：{rel}")

    for md_path in md_files:
        rel = md_path.relative_to(root).as_posix()
        is_managed = rel in managed_set
        if (not is_managed and rel not in EXEMPT_DOCS
                and contains_code_fence(md_path.read_text(encoding="utf-8"))):
            all_errors.append(
                f"{rel} 包含未归类的 Kotlin/Java 代码块：请纳入受管文档或登记到 EXEMPT_DOCS 并说明理由")
        all_errors.extend(process_markdown_file(root, md_path, is_managed, sync, cache))

    if not skip_links:
        all_errors.extend(check_relative_links(root))

    return (len(all_errors) == 0), all_errors, len(md_files)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="DuskMVX 文档与真实源码同源同步及校验工具")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1], help="仓库根目录")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--check", action="store_true", help="只读校验模式（默认）")
    mode.add_argument("--sync", action="store_true", help="从源码锚点同步回写 Markdown 代码块")
    parser.add_argument(
        "--managed-docs",
        nargs="*",
        default=None,
        help="显式指定需要强制全代码块绑定锚点的受管文档相对路径",
    )
    parser.add_argument("--skip-links", action="store_true", help="跳过相对链接存在性检查")

    args = parser.parse_args(argv)
    ok, errors, checked_count = run_tool(
        root=args.root,
        sync=args.sync,
        managed_docs=args.managed_docs,
        skip_links=args.skip_links,
    )

    if ok:
        action = "同步并校验完成" if args.sync else "同源与链接校验通过"
        print(f"{action}：共扫描 {checked_count} 份 Markdown 文档，漂移 0，断链 0。")
        return 0

    print(f"校验失败：共发现 {len(errors)} 处问题：", file=sys.stderr)
    for err in errors:
        print(f"  - {err}", file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())
