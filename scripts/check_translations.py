# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/15 16:40
# @version 2.8.0
# @description 校验基础库译文完整性、复数分支和格式参数
"""默认检查主库、debug 与界面库资源，可选输出伪语言预览，不写入打包资源。"""
import argparse
from collections import Counter
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


RES = Path(__file__).resolve().parents[1] / 'dusk/src/main/res'
DEBUG_RES = Path(__file__).resolve().parents[1] / 'dusk/src/debug/res'
RES_DIRS = (RES, DEBUG_RES, Path(__file__).resolve().parents[1] / 'dusk-ui/src/main/res')
LANGUAGE = re.compile(r'values-(?!car$)([a-z]{2,3}(?:-r[A-Z]{2})?|b\+[\w+]+)')
QUANTITIES = {'zero', 'one', 'two', 'few', 'many', 'other'}
# 只比较参数位置、类型和出现次数，允许译者调整语序、宽度和精度。
TOKEN = re.compile(r'%(?:[%n]|(?:([1-9]\d*)\$)?[-#+ 0,(]*\d*(?:\.\d+)?'
                   r'([bBhHsScCdoxXeEfgGaA]|[tT][HIklMSLNpzZsQBbhAaCYyjmdeRTrDFc]))')


def signature(text):
    """将隐式参数换算成序号，拒绝无法解析的格式符。"""
    result = Counter()
    implicit = 0
    offset = 0
    while (offset := text.find('%', offset)) >= 0:
        match = TOKEN.match(text, offset)
        if not match:
            raise ValueError(f'格式符非法，位置 {offset}，原文 {text!r}')
        offset = match.end()
        index, kind = match.groups()
        if kind is None:
            result[0, match[0]] += 1
        else:
            if index is None:
                implicit += 1
            result[int(index) if index else implicit, kind] += 1
    if implicit and sum(count for (index, _), count in result.items() if index) > 1:
        raise ValueError(f'多个参数必须显式编号，原文 {text!r}')
    return result


def read_catalog(directory):
    """同一语言的不同文件合并检查，允许按功能重新拆分译文。"""
    catalog = {}
    for path in sorted(directory.glob('*.xml')):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as error:
            raise ValueError(f'{path} 解析失败，{error}') from error
        if root.tag != 'resources':
            raise ValueError(f'{path} 根节点必须为 resources')
        for entry in root:
            if entry.tag not in ('string', 'plurals', 'string-array'):
                continue
            name = entry.get('name')
            key = (entry.tag, name)
            if not name or key in catalog:
                raise ValueError(f'{path} 资源名缺失或重复 {name}')
            if entry.get('translatable') == 'false':
                if directory.name != 'values':
                    raise ValueError(f'{path} 译文不可禁用翻译 {name}')
                continue
            forms = {}
            items = [entry] if entry.tag == 'string' else entry
            for index, item in enumerate(items):
                if item is not entry and item.tag != 'item':
                    raise ValueError(f'{path} {name} 非法子节点 {item.tag}')
                form = item.get('quantity') if entry.tag == 'plurals' else str(index)
                if entry.tag == 'plurals' and (form not in QUANTITIES or form in forms):
                    raise ValueError(f'{path} {name} 复数分支非法或重复 {form}')
                text = ''.join(item.itertext()).strip()
                if not text:
                    raise ValueError(f'{path} {name} 存在空文案')
                formatted = entry.get('formatted') != 'false'
                try:
                    forms[form] = (text, signature(text) if formatted else None)
                except ValueError as error:
                    raise ValueError(f'{path} {name} {form} {error}') from error
            if not forms or (entry.tag == 'plurals' and 'other' not in forms):
                raise ValueError(f'{path} {name} 缺少内容或复数通用分支 other')
            catalog[key] = forms
    if not catalog:
        raise ValueError(f'{directory} 没有可翻译资源')
    return catalog


def check(res=RES_DIRS):
    """默认检查 dusk、debug 与 dusk-ui 三个资源根；传入单个目录时只校验该目录。"""
    if isinstance(res, (str, Path)):
        return check_directory(Path(res))
    return {key: forms for _, catalog in _checked_catalogs(res) for key, forms in catalog.items()}


def _checked_catalogs(roots):
    """按输入顺序校验各目录，拒绝跨目录重复的同类型资源名。"""
    seen = set()
    for root in roots:
        catalog = check_directory(Path(root))
        duplicates = seen & catalog.keys()
        if duplicates:
            raise ValueError(f'{root} 资源名与先前资源根重复：{sorted(duplicates)}')
        seen.update(catalog)
        yield root, catalog


def check_directory(res):
    """中文默认与英文必须全量同键，其他语言允许子集并回退默认。"""
    source = read_catalog(res / 'values')
    if not (res / 'values-en').is_dir():
        raise ValueError(f'{res} 缺少英文译文目录 values-en')
    targets = sorted(d for d in res.iterdir() if d.is_dir() and LANGUAGE.fullmatch(d.name))
    if not targets:
        raise ValueError(f'{res} 缺少译文目录')
    for directory in targets:
        target = read_catalog(directory)
        missing = source.keys() - target.keys()
        extra = target.keys() - source.keys()
        if directory.name == 'values-en':
            if missing or extra:
                raise ValueError(
                    f'{directory} 英文必须与默认资源同键，缺少 {sorted(missing)}，多余 {sorted(extra)}'
                )
        elif extra:
            raise ValueError(f'{directory} 包含默认资源不存在的多余键 {sorted(extra)}')
        for (kind, name), forms in target.items():
            original = source[kind, name]
            if kind == 'plurals':
                if directory.name.split('-')[1] in ('de', 'en') and 'one' not in forms:
                    raise ValueError(f'{directory} {name} 缺少单数分支 one')
            elif forms.keys() != original.keys():
                raise ValueError(f'{directory} {name} 数组长度不一致')
            for form, (_, actual) in forms.items():
                expected = original[form if form in original else 'other'][1]
                if actual != expected:
                    raise ValueError(f'{directory} {name} {form} 格式参数不一致，应为 {expected}，实际为 {actual}')
    return source


def pseudo(text, locale):
    """拉长文案或模拟反向排版，保留格式参数及其顺序，供人工预览。"""
    if locale == 'en-XA':
        return '[Åççéñţ ' + text + ' ' + '～' * max(1, len(text) // 3) + ']'
    if locale != 'ar-XB':
        raise ValueError(f'未知伪语言 {locale}')
    parts = []
    start = 0
    for token in TOKEN.finditer(text):
        if token.start() > start:
            parts.append('\u202e' + text[start:token.start()] + '\u202c')
        parts.append(token[0])
        start = token.end()
    if start < len(text):
        parts.append('\u202e' + text[start:] + '\u202c')
    return '\u2067' + ''.join(parts) + '\u2069'


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--res', type=Path, action='append', default=None,
                        help='安卓资源目录，可重复；默认检查 dusk、debug 与 dusk-ui')
    parser.add_argument('--pseudo', choices=['en-XA', 'ar-XB'], help='输出扩展或反向文案预览')
    args = parser.parse_args(argv)
    try:
        sources = list(_checked_catalogs(args.res or RES_DIRS))
    except (ValueError, OSError) as error:
        print(f'翻译校验失败，{error}', file=sys.stderr)
        return 1
    for root, source in sources:
        print(f'翻译校验通过：{root}，共 {len(source)} 项资源')
    if args.pseudo:
        for _, source in sources:
            for (_, name), forms in source.items():
                for form, (text, _) in forms.items():
                    print(name, form, pseudo(text, args.pseudo))
    return 0


if __name__ == '__main__':
    sys.exit(main())
