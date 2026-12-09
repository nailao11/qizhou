"""Capture public screenshots from a clean Android emulator with the debug APK installed."""
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

out = Path("screenshots")
out.mkdir(exist_ok=True)


def adb(*args):
    return subprocess.check_output(["adb", *args])


def locate(label):
    for _ in range(8):
        adb("shell", "uiautomator", "dump", "/sdcard/qizhou-ui.xml")
        root = ET.fromstring(adb("exec-out", "cat", "/sdcard/qizhou-ui.xml"))
        for node in root.iter("node"):
            if label in (node.get("text"), node.get("content-desc")):
                return list(map(int, re.findall(r"\d+", node.attrib["bounds"])))
        time.sleep(0.4)
    raise RuntimeError(f"Missing UI element: {label}")


def tap(label):
    x1, y1, x2, y2 = locate(label)
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def capture(name, visible):
    locate(visible)
    (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


adb("shell", "am", "start", "-W", "-n", "com.anqu.ssh/.MainActivity")
capture("home", "暂无服务器")
tap("添加服务器")
capture("server", "服务器地址")
adb("shell", "input", "keyevent", "4")
tap("应用设置")
capture("settings", "终端字号")
