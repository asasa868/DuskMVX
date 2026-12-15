# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/15 16:36
# @version 2.8.0
# @description 校验双制品及依赖的原生装载段
"""输入为合规任务采集的程序头，安装包的压缩和页边界由宿主另验。"""
import base64
import json
from pathlib import Path
import struct
import sys


def load_alignments(data):
    if len(data) < 64 or data[:4] != b'ELF' or data[4] not in (1, 2) or data[5] != 1:
        raise ValueError('无法识别安卓原生库')
    wide = data[4] == 2
    offset, = struct.unpack_from('<Q' if wide else '<I', data, 32 if wide else 28)
    size, count = struct.unpack_from('<HH', data, 54 if wide else 42)
    if size != (56 if wide else 32) or offset + size * count > len(data):
        raise ValueError('程序头缺失或超出采集区间')
    loads = []
    for index in range(count):
        fields = struct.unpack_from('<II6Q' if wide else '<8I', data, offset + size * index)
        if fields[0] == 1:
            pos = 2 if wide else 1
            if (fields[pos] - fields[pos + 1]) % 16384:
                raise ValueError('装载段文件偏移与虚拟地址不同余')
            loads.append(fields[-1])
    if not loads or any(n < 16384 or n & (n - 1) for n in loads):
        raise ValueError(f'原生装载段未按至少 16 KB 对齐 {loads}')
    return loads


def verify(root):
    for module in ('dusk', 'dusk-ui'):
        report = root / module / 'build/reports/native-headers.json'
        artifacts = json.loads(report.read_text(encoding='utf-8'))
        if ':' + module not in artifacts or len(artifacts) < 2:
            raise ValueError(f'{module} 缺少自身制品或运行依赖')
        total = 0
        for name, entries in artifacts.items():
            for path, header in entries.items():
                total += 1
                try:
                    values = load_alignments(base64.b64decode(header, validate=True))
                except ValueError as error:
                    raise ValueError(f'{name} {path} {error}') from error
                print(name, path, min(values))
        print(f'{module} 共检查 {len(artifacts)} 个制品，含 {total} 个原生库')


if __name__ == '__main__':
    verify(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[1])
