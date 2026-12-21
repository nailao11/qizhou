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
tap("会话")
capture("session-empty", "暂无会话")
tap("应用设置")
capture("settings", "终端设置")
tap("界面主题")
tap("松青")
capture("theme", "纯黑")
tap("纯黑")
capture("black", "石墨蓝")
tap("云白")
capture("light", "跟随系统")
adb("shell", "input", "keyevent", "4")
tap("终端设置")
tap("终端配色")
capture("palette", "取消")
adb("shell", "input", "keyevent", "4")
locate("终端字号")
adb("shell", "input", "keyevent", "4")
tap("界面主题")
tap("石墨蓝")
locate("跟随系统")
adb("shell", "input", "keyevent", "4")
tap("终端设置")
capture("terminal-preview", "终端字号")
tap("终端字号")
tap("增大")
capture("font-size", "应用")
tap("应用")
locate("14 sp")
tap("终端字号")
tap("默认")
tap("应用")
locate("13 sp")
adb("shell", "input", "keyevent", "4")
tap("安全与数据")
capture("security", "已信任的主机")
tap("已信任的主机")
locate("暂无已信任的主机")
adb("shell", "input", "keyevent", "4")
locate("导入连接配置")
adb("shell", "input", "keyevent", "4")
tap("关于栖舟")
capture("about", "检查更新")
before = ET.fromstring(adb("exec-out", "cat", "/sdcard/qizhou-ui.xml"))
assert not any("自动检查" in node.get("text", "") or "已是最新版本" in node.get("text", "") for node in before.iter("node"))
links_before = locate("版本记录")
tap("检查更新")
deadline = time.monotonic() + 35
while time.monotonic() < deadline:
    adb("shell", "uiautomator", "dump", "/sdcard/qizhou-ui.xml")
    root = ET.fromstring(adb("exec-out", "cat", "/sdcard/qizhou-ui.xml"))
    labels = [node.get("text", "") for node in root.iter("node")]
    if any(label.startswith(("已是最新版本", "发现新版本"))
           or label.endswith("可更新") for label in labels):
        if "已是最新版本" in labels:
            assert locate("版本记录") == links_before, "Update feedback moved the project list"
        (out / "update.png").write_bytes(adb("exec-out", "screencap", "-p"))
        break
    time.sleep(0.5)
else:
    raise RuntimeError("Manual update check did not confirm a release")
