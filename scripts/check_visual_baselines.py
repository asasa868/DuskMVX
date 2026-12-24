# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/24 11:30
# @version 2.11.0
# @description 核对暮光阅读示例四个模式的 96 张视觉基线及零差异结果
"""校验视觉基线文件集合、跳过状态与逐图像素比较结果，缺失或伪造即返回非零。"""
import argparse
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_MODULE = ROOT / 'examples/wanandroid/ui-modules'
SUITE_NAME = 'TEST-com.example.duskmvx.wanandroid.ui.visual.DuskVisualTest.xml'
MODES = {'light', 'dark', 'rtl', 'large'}
SCENES = {
    'widget', 'scan', 'player', 'gallery', 'controls', 'pickers', 'media', 'list', 'detail', 'form',
    'settings', 'search', 'login', 'about', 'account', 'inbox', 'favorites', 'history', 'lookup',
    'preferences', 'profile', 'agreement', 'feedback', 'adaptive',
}
COMPARED = re.compile(r'Roborazzi: ([a-z0-9_-]+[.]png) .*pixelDifferences=0,.*changed:false')


def expected_baselines():
    return {f'{scene}-{mode}.png' for scene in SCENES for mode in MODES}


def verify(module_root=DEFAULT_MODULE):
    """核对视觉测试报告与基线集合，返回逐像素一致的截图数量。"""
    module = Path(module_root)
    report = module / 'build/test-results/testDebugUnitTest' / SUITE_NAME
    try:
        suite = ET.parse(report).getroot()
    except (OSError, ET.ParseError) as error:
        raise ValueError(f'视觉测试报告不可读取：{report}（{error}）') from error
    expected = expected_baselines()
    baselines = {path.name for path in (module / 'src/test/screenshots').glob('*.png')}
    output = suite.findtext('system-out') or ''
    compared = set(COMPARED.findall(output))
    if suite.get('skipped') != '0' or expected != baselines or compared != baselines:
        raise ValueError(
            f'基线差异 {sorted(expected ^ baselines)}，未通过逐像素比对 {sorted(baselines ^ compared)}')
    return len(compared)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--module', type=Path, default=DEFAULT_MODULE, help='UI 模块目录')
    args = parser.parse_args(argv)
    try:
        count = verify(args.module)
    except ValueError as error:
        print(f'视觉基线校验失败：{error}', file=sys.stderr)
        return 1
    print(f'已核对 {count} 张截图，像素差异为零')
    return 0


if __name__ == '__main__':
    sys.exit(main())
