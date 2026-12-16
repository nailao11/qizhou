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

# Exercise the manual check even when startup has already checked for updates.
width, height = map(int, re.findall(rb"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
adb("shell", "input", "swipe", str(width // 2), str(height * 4 // 5),
    str(width // 2), str(height // 5), "280")
tap("检查更新")
deadline = time.monotonic() + 35
while time.monotonic() < deadline:
    adb("shell", "uiautomator", "dump", "/sdcard/qizhou-ui.xml")
    root = ET.fromstring(adb("exec-out", "cat", "/sdcard/qizhou-ui.xml"))
    labels = [node.get("text", "") for node in root.iter("node")]
    if any(label.startswith(("已是最新版本", "暂无正式版本", "发现新版本"))
           or label.endswith("可更新") or label == "查看发布页"
           or "点击「检查更新」重试" in label for label in labels):
        (out / "update.png").write_bytes(adb("exec-out", "screencap", "-p"))
        break
    time.sleep(0.5)
else:
    raise RuntimeError("Manual update check did not show a result")
