#!/usr/bin/env python3
"""在专用模拟器核验两类公开归档消费者、压缩包与真实进程重启。"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--adb", required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    arguments = parser.parse_args()
    output = arguments.output
    output.mkdir(parents=True, exist_ok=False)
    commands = []

    def adb(*values, binary=False, check=True):
        command = [arguments.adb, "-s", arguments.serial, *values]
        result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=90)
        commands.append({"command": command, "code": result.returncode,
                         "output": "图片二进制" if binary else result.stdout.decode("utf-8", "replace"),
                         "error": result.stderr.decode("utf-8", "replace")})
        if check and result.returncode:
            raise AssertionError(commands[-1])
        return result.stdout if binary else result.stdout.decode("utf-8", "replace").strip()

    def layout(name):
        adb("shell", "uiautomator", "dump", "/sdcard/dusk-compose140.xml")
        contents = adb("shell", "cat", "/sdcard/dusk-compose140.xml")
        (output / (name + ".xml")).write_text(contents, encoding="utf-8")
        return ET.fromstring(contents[contents.index("<?xml"):])

    def wait_layout(name, predicate):
        deadline = time.monotonic() + 45
        while time.monotonic() < deadline:
            tree = layout(name)
            if predicate(tree):
                return tree
            time.sleep(0.2)
        raise AssertionError("页面未达到预期：" + name)

    def has_row(tree, number):
        return any(node.get("text", "").startswith(str(number) + " · ") for node in tree.iter("node"))

    def click(node):
        numbers = list(map(int, re.findall(r"\d+", node.attrib["bounds"])))
        assert len(numbers) == 4
        adb("shell", "input", "tap", str((numbers[0] + numbers[2]) // 2), str((numbers[1] + numbers[3]) // 2))

    def enter_query(tree):
        field = next(node for node in tree.iter("node") if node.get("class") == "android.widget.EditText")
        click(field)
        adb("shell", "input", "text", "Kotlin")
        adb("shell", "input", "keyevent", "BACK")

    summary = {"serial": arguments.serial, "sdk": adb("shell", "getprop", "ro.build.version.sdk"),
               "fingerprint": adb("shell", "getprop", "ro.build.fingerprint"), "results": []}
    try:
        for module, package, activity in [
            ("compose", "com.example.duskmvx.migration.compose", "com.example.main_compose.MainActivity"),
            ("viewbinding", "com.example.duskmvx.migration.binding", "com.lzq.dusk.content.ContentBindingActivity"),
        ]:
            for variant in ("debug", "release"):
                prefix = module + "-" + variant
                apk = arguments.root / module / "build/outputs/apk" / variant / (module + "-" + variant + ".apk")
                assert apk.is_file(), str(apk)
                digest = hashlib.sha256(apk.read_bytes()).hexdigest()
                adb("install", "-r", "-t", str(apk))
                installed = adb("shell", "pm", "path", package).splitlines()[0].removeprefix("package:")
                assert adb("shell", "sha256sum", installed).split()[0] == digest
                adb("shell", "am", "force-stop", package)
                adb("shell", "am", "start", "-W", "-n", package + "/" + activity)
                initial = wait_layout(prefix + "-initial", lambda tree: has_row(tree, 101) and has_row(tree, 102))
                (output / (prefix + "-initial.png")).write_bytes(adb("exec-out", "screencap", "-p", binary=True))
                enter_query(initial)
                filtered = wait_layout(prefix + "-filtered", lambda tree: has_row(tree, 102) and not has_row(tree, 101))
                (output / (prefix + "-filtered.png")).write_bytes(adb("exec-out", "screencap", "-p", binary=True))
                result = {"module": module, "variant": variant, "apkSha256": digest, "status": "passed", "checks": ["安装归档摘要一致", "真实列表", "本地搜索"]}
                # 压缩包保持正常权限运行；仅取证时借用专用调试镜像读取消费者私有证明。
                proof = ("run-as", package, "cat", "files/cold-start.json") if variant == "debug" else (
                    "su", "0", "cat", f"/data/user/0/{package}/files/cold-start.json")
                before = json.loads(adb("shell", *proof))
                pid = adb("shell", "pidof", package)
                assert str(before["pid"]) == pid
                adb("shell", "am", "force-stop", package)
                assert not adb("shell", "pidof", package, check=False), "旧进程未终止"
                adb("shell", "am", "start", "-W", "-n", package + "/" + activity)
                resumed = wait_layout(prefix + "-cold-restart", lambda tree: has_row(tree, 101) and has_row(tree, 102))
                after = json.loads(adb("shell", *proof))
                assert before["pid"] != after["pid"] and before["session"] != after["session"]
                assert before["model"] != after["model"] and after["requests"] == before["requests"] + 1
                field = next(node for node in resumed.iter("node") if node.get("class") == "android.widget.EditText")
                assert field.get("text", "") in ("", "搜索标题"), field.attrib
                result["coldRestart"] = {"before": before, "after": after, "queryAfter": field.get("text", "")}
                result["checks"] += ["真实进程终止", "新进程及新模型", "查询回初值", "仓库重新加载"]
                if variant == "release":
                    mapping = arguments.root / module / "build/outputs/mapping/release/mapping.txt"
                    assert mapping.is_file() and mapping.stat().st_size > 0
                    result["mappingSha256"] = hashlib.sha256(mapping.read_bytes()).hexdigest()
                    result["mappingBytes"] = mapping.stat().st_size
                    result["checks"] += ["压缩映射非空", "压缩后页面及服务启动"]
                    enter_query(resumed)
                    filtered = wait_layout(prefix + "-refiltered", lambda tree: has_row(tree, 102) and not has_row(tree, 101))
                    click(next(node for node in filtered.iter("node") if node.get("text") == "清空"))
                    wait_layout(prefix + "-cleared", lambda tree: has_row(tree, 101) and has_row(tree, 102))
                adb("shell", "am", "force-stop", package)
                summary["results"].append(result)
    except Exception as error:
        summary["failure"] = repr(error)
        raise
    finally:
        (output / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
        (output / "commands.json").write_text(json.dumps(commands, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False))


if __name__ == "__main__":
    main()
