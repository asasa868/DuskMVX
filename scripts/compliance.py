# @projectName DuskMVX
# @author Lzq
# @date Created by Lzq on 2026/12/15 08:20
# @version 2.7.0
# @description 汇总两个发布变体的依赖、许可证、公开公告及权限。
"""输入来自同一次构建的制品和运行依赖，联网复核公告，缺失或漂移即失败。"""
import argparse
import json
from pathlib import Path
import re
import time
import urllib.request
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
BASELINE = ROOT / 'docs/dusk-2.11-compliance.json'
LICENSES = {
    'The Apache Software License, Version 2.0', 'Apache-2.0', 'The Apache License, Version 2.0',
    'Apache License, Version 2.0', 'Apache 2.0', 'BSD-3-Clause', 'The MIT License',
    'Android Software Development Kit License',
}


def request(url, data=None):
    for attempt in range(3):
        try:
            req = urllib.request.Request(url, data, {'Content-Type': 'application/json'})
            with urllib.request.urlopen(req, timeout=45) as response:
                return response.read()
        except OSError:
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)


def inherited(coordinate):
    # 仅对本身没有声明的组件向上查父级，禁止猜测默认许可证。
    for _ in range(6):
        group, name, version = coordinate.split(':')
        if not re.fullmatch(r'[A-Za-z0-9_.:+-]+', coordinate):
            raise ValueError(coordinate)
        path = f'{group.replace(".", "/")}/{name}/{version}/{name}-{version}.pom'
        root = ET.fromstring(request('https://repo.maven.apache.org/maven2/' + path))
        names = sorted({x.text.strip() for x in root.findall('./{*}licenses/{*}license/{*}name')})
        if names:
            return names
        parent = root.find('{*}parent')
        if parent is None:
            break
        coordinate = ':'.join(parent.findtext('{*}' + key) for key in ('groupId', 'artifactId', 'version'))
    raise ValueError(f'缺少许可证 {coordinate}')


def advisories(coordinates):
    queries = [{'package': {'ecosystem': 'Maven', 'name': item.rsplit(':', 1)[0]},
                'version': item.split(':')[-1]} for item in coordinates]
    results = json.loads(request('https://api.osv.dev/v1/querybatch', json.dumps({'queries': queries}).encode()))['results']
    if not results or len(results) != len(queries):
        raise ValueError('公告响应不完整')
    found = {}
    for key, result in zip(coordinates, results):
        if result.get('next_page_token') or set(result) - {'vulns', 'next_page_token'}:
            raise ValueError('公告查询未完成')
        for item in result.get('vulns', []):
            code = item['id']
            detail = json.loads(request('https://api.osv.dev/v1/vulns/' + code))
            found.setdefault(key, []).append([code, *sorted(detail.get('aliases', []))])
    return found


def collect(build):
    licenses, permissions, modules = {}, {}, {}
    for module in ('dusk', 'dusk-ui'):
        report = json.loads((build / module / 'build/reports/compliance.json').read_text(encoding='utf-8'))
        if not report['licenses'] or (module == 'dusk' and not report['permissions'].get(':dusk')):
            raise ValueError(f'缺少依赖或权限 {module}')
        modules[module] = sorted(report['licenses'])
        permissions.update(report['permissions'])
        for key, names in report['licenses'].items():
            if key not in licenses:
                licenses[key] = names or inherited(key)
            if not set(licenses[key]) <= LICENSES:
                raise ValueError(f'许可证未审核 {key} {licenses[key]}')
    version = re.search(r'^PUBLISH_VERSION=(.+)$', (ROOT / 'gradle.properties').read_text(), re.M)[1]
    return dict(version=version, modules=modules, licenses=licenses, permissions=permissions,
                advisories=advisories(sorted(licenses)))


def verify(report, path, write=False):
    if report['advisories']:
        raise ValueError(f"依赖命中公开公告 {report['advisories']}")
    content = json.dumps(report, indent=2, ensure_ascii=False, sort_keys=True) + '\n'
    if write:
        path.write_text(content, encoding='utf-8')
    elif path.read_text(encoding='utf-8') != content:
        raise ValueError('依赖、权限或版本有变更，请重新生成清单并审查差异')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--build', type=Path, default=ROOT)
    parser.add_argument('--write', action='store_true')
    args = parser.parse_args()
    report = collect(args.build)
    verify(report, BASELINE, args.write)
    print(report['version'], len(report['licenses']), '项依赖，公告零命中，权限来源', len(report['permissions']))
