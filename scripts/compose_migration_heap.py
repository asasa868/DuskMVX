#!/usr/bin/env python3
"""解析安卓堆中从保留模型出发的强引用路径，结合设备弱引用断言核验页面释放。"""
import argparse
from collections import deque
import json
from pathlib import Path
import struct


def audit(path, diagnose=False):
    data = path.read_bytes()
    end = data.index(b"\0")
    size = struct.unpack_from(">I", data, end + 1)[0]
    position = end + 13
    strings, names, classes, instances, arrays = {}, {}, {}, {}, {}
    roots, statics = {}, {}
    widths = {2: size, 4: 1, 5: 2, 6: 4, 7: 8, 8: 1, 9: 2, 10: 4, 11: 8}

    def number(offset, length):
        return int.from_bytes(data[offset:offset + length], "big")

    def heap(start, stop):
        cursor = start
        while cursor < stop:
            tag = data[cursor]
            cursor += 1
            if tag == 0xFE:
                cursor += 4 + size
            elif tag in (0xFF, 0x05, 0x07, 0x89, 0x8A, 0x8B, 0x8C, 0x8D, 0x90):
                roots[number(cursor, size)] = f"根标签 {tag:#x}"
                cursor += size
            elif tag == 0x01:
                roots[number(cursor, size)] = "JNI 全局根"
                cursor += size * 2
            elif tag in (0x02, 0x03, 0x08, 0x8E):
                roots[number(cursor, size)] = f"线程根 {tag:#x}"
                cursor += size + 8
            elif tag in (0x04, 0x06):
                roots[number(cursor, size)] = f"线程根 {tag:#x}"
                cursor += size + 4
            elif tag == 0x20:
                identity = number(cursor, size)
                cursor += size + 4
                parent = number(cursor, size)
                cursor += size * 6 + 4
                count = number(cursor, 2)
                cursor += 2
                for _ in range(count):
                    kind = data[cursor + 2]
                    cursor += 3 + widths[kind]
                count = number(cursor, 2)
                cursor += 2
                static_fields = []
                for _ in range(count):
                    name = number(cursor, size)
                    kind = data[cursor + size]
                    if kind == 2:
                        static_fields.append((name, number(cursor + size + 1, size)))
                    cursor += size + 1 + widths[kind]
                statics[identity] = static_fields
                count = number(cursor, 2)
                cursor += 2
                fields = []
                for _ in range(count):
                    fields.append((number(cursor, size), data[cursor + size]))
                    cursor += size + 1
                classes[identity] = parent, fields
            elif tag == 0x21:
                identity = number(cursor, size)
                kind = number(cursor + size + 4, size)
                length = number(cursor + size * 2 + 4, 4)
                cursor += size * 2 + 8
                instances[identity] = kind, cursor, length
                cursor += length
            elif tag == 0x22:
                identity = number(cursor, size)
                count = number(cursor + size + 4, 4)
                cursor += size * 2 + 8
                arrays[identity] = cursor, count
                cursor += count * size
            elif tag in (0x23, 0xC3):
                count = number(cursor + size + 4, 4)
                kind = data[cursor + size + 8]
                cursor += size + 9
                if tag != 0xC3:
                    cursor += count * widths[kind]
            else:
                raise AssertionError(f"未知堆标签 {tag:#x}，位置 {cursor - 1}")
        assert cursor == stop

    while position < len(data):
        tag, _, length = struct.unpack_from(">BII", data, position)
        start = position + 9
        stop = start + length
        if tag == 0x01:
            strings[number(start, size)] = data[start + size:stop].decode("utf-8", "replace")
        elif tag == 0x02:
            names[number(start + 4, size)] = number(start + 8 + size, size)
        elif tag in (0x0C, 0x1C):
            heap(start, stop)
        position = stop
    names = {identity: strings[name].replace("/", ".") for identity, name in names.items()}

    def hierarchy(identity):
        seen = set()
        while identity in classes and identity not in seen:
            seen.add(identity)
            yield identity
            identity = classes[identity][0]

    def class_name(identity):
        if identity in names:
            return "类：" + names[identity]
        return names.get(instances.get(identity, (0, 0, 0))[0], "数组或未知对象")

    def lineage(identity):
        return [names.get(kind, "") for kind in hierarchy(instances.get(identity, (0, 0, 0))[0])]

    def edges(identity):
        if identity in statics:
            for name, target in statics[identity]:
                if target:
                    yield strings.get(name, "未知静态字段"), target
        elif identity in arrays:
            start, count = arrays[identity]
            for index in range(count):
                target = number(start + index * size, size)
                if target:
                    yield str(index), target
        elif identity in instances:
            kind, cursor, length = instances[identity]
            start = cursor
            for owner in hierarchy(kind):
                for name, field_type in classes[owner][1]:
                    field_name = strings.get(name, "未知字段")
                    if field_type == 2:
                        target = number(cursor, size)
                        # 弱、软、终结引用的目标不属于模型拥有的强引用。
                        weak = names.get(owner) == "java.lang.ref.Reference" and field_name == "referent"
                        if target and not weak:
                            yield field_name, target
                    cursor += widths[field_type]
            assert cursor - start == length, (class_name(identity), cursor - start, length)

    models = [identity for identity in instances if class_name(identity) == "com.example.main_compose.content.ContentListViewModel"]
    assert models, "堆中没有保留模型，不能证明模型的引用边界"
    forbidden = []
    boundaries = set()
    visited = set(models)
    queue = deque((identity, [class_name(identity)]) for identity in models)
    while queue:
        identity, trail = queue.popleft()
        ancestors = lineage(identity)
        name = class_name(identity)
        # 类元数据属于虚拟机全局，方法引用的声明类不拥有其静态字段或缓存中的页面。
        # 反向根诊断仍保留这些边，只有模型所有权遍历在这里停止。
        if identity in names or "java.lang.Class" in ancestors:
            boundaries.add(name)
            continue
        if "android.app.Activity" in ancestors or "android.view.View" in ancestors or ".databinding." in name:
            forbidden.append(trail)
            continue
        # 应用和调度器是借用的全局资源；不把系统调度中的当前页面算成模型拥有。
        if any(value in ancestors for value in ("android.app.Application", "kotlinx.coroutines.CoroutineDispatcher", "java.lang.Thread", "java.lang.ClassLoader", "android.os.Looper")):
            boundaries.add(name)
            continue
        for field, target in edges(identity):
            if target not in visited:
                visited.add(target)
                queue.append((target, trail + [field + " → " + class_name(target)]))
    result = {"file": str(path), "models": len(models), "instances": len(instances), "visited": len(visited),
              "borrowedBoundaries": sorted(boundaries), "forbiddenPaths": forbidden, "passed": not forbidden}
    if diagnose:
        # 失败取证另追实际 GC 根，不把系统持有与模型拥有混为一谈。
        reverse = {}
        for identity in (*instances, *arrays, *statics):
            for field, target in edges(identity):
                reverse.setdefault(target, []).append((identity, field))
        trails = []
        activities = [identity for identity in instances if class_name(identity) in (
            "com.lzq.dusk.content.ContentBindingActivity", "com.example.main_compose.MainActivity")]
        for activity in activities:
            seen = {activity}
            pending = deque([(activity, [class_name(activity)])])
            found = []
            while pending and len(found) < 5:
                identity, trail = pending.popleft()
                if identity in roots or identity in statics:
                    found.append([roots.get(identity, "静态字段根")] + trail)
                    continue
                if len(trail) >= 16:
                    continue
                for owner, field in reverse.get(identity, []):
                    if owner not in seen:
                        seen.add(owner)
                        pending.append((owner, [class_name(owner) + "." + field] + trail))
            trails.append({"activity": hex(activity), "paths": found})
        result["activityRetainers"] = trails
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("heap", nargs="+", type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--diagnose-retainers", action="store_true")
    arguments = parser.parse_args()
    results = [audit(path, arguments.diagnose_retainers) for path in arguments.heap]
    arguments.output.write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(results, ensure_ascii=False))
    assert all(result["passed"] for result in results), "模型保留了页面引用"


if __name__ == "__main__":
    main()
