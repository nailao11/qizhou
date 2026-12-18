import sys
import socket
import threading
import queue
import time
import subprocess
import xml.etree.ElementTree as ET
import re
from pathlib import Path
import paramiko

host_key = paramiko.RSAKey.generate(2048)
events = queue.Queue()


class Endpoint(paramiko.ServerInterface):
    def check_auth_password(self, username, password):
        if username == "demo" and password == "fixture":
            return paramiko.AUTH_SUCCESSFUL
        return paramiko.AUTH_FAILED

    def get_allowed_auths(self, username):
        return "password"

    def check_channel_request(self, kind, chanid):
        return paramiko.OPEN_SUCCEEDED if kind == "session" else paramiko.OPEN_FAILED_ADMINISTRATIVELY_PROHIBITED

    def check_channel_pty_request(self, *args):
        return True

    def check_channel_window_change_request(self, *args):
        return True

    def check_channel_shell_request(self, channel):
        self.ready.set()
        return True


def serve(client, index):
    server = Endpoint()
    server.ready = threading.Event()
    with paramiko.Transport(client) as transport:
        transport.add_server_key(host_key)
        transport.start_server(server=server)
        channel = transport.accept(30)
        assert channel and server.ready.wait(30)
        channel.sendall(f"Session {index}\r\ndemo@localhost $ ".encode())
        while data := channel.recv(1024):
            if b"\t" in data:
                events.put(index)
                channel.sendall(f"input {index}\r\n".encode())


def accept(listener):
    for index in (1, 2):
        client, _ = listener.accept()
        threading.Thread(target=serve, args=(client, index), daemon=True).start()


def adb(*args):
    return subprocess.check_output(["adb", *args])


def tap(label, field=False, confirm=False):
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/sessions.xml")
        tree = ET.fromstring(adb("exec-out", "cat", "/sdcard/sessions.xml"))
        for node in tree.iter("node"):
            if confirm and node.get("text") != label:
                continue
            if field and node.get("class") != "android.widget.EditText":
                continue
            if any((node.get(attr) or "").startswith(label) for attr in ("text", "content-desc")):
                a, b, c, d = map(int, re.findall(r"\d+", node.get("bounds")))
                adb("shell", "input", "tap", str((a+c)//2), str((b+d)//2))
                return
        if label == "保存并连接":
            adb("shell", "input", "swipe", "100", "860", "100", "190", "450")
        time.sleep(.5)
    raise AssertionError((label, [n.get("text") for n in tree.iter("node") if n.get("text")]))


def input_text(field, value):
    tap(field, True)
    adb("shell", "input", "text", value)


def tab(index):
    tap("Tab")
    assert events.get(timeout=12) == index


with socket.socket() as listener:
    listener.bind(("127.0.0.1", 0))
    listener.listen(2)
    threading.Thread(target=accept, args=(listener,), daemon=True).start()
    adb("reverse", "tcp:2222", f"tcp:{listener.getsockname()[1]}")
    adb("shell", "am", "force-stop", "com.anqu.ssh")
    adb("shell", "wm", "density", "160")
    adb("shell", "wm", "size", "900x2400")
    adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "0")
    adb("shell", "am", "start", "-W", "-n", "com.anqu.ssh/.MainActivity")
    tap("添加第一台服务器")
    input_text("显示名称", "Local")
    input_text("服务器地址", "127.0.0.1")
    input_text("端口", "22")
    input_text("用户名", "demo")
    input_text("服务器密码", "fixture")
    if "--upgrade" in sys.argv:
        Path("screenshots").mkdir(exist_ok=True)
        tap("保存服务器")
        time.sleep(2)
        adb("shell", "am", "force-stop", "com.anqu.ssh")
        assert b"Success" in adb("install", "-r", "qizhou-v0.8.0.apk")
        adb("shell", "am", "start", "-W", "-n", "com.anqu.ssh/.MainActivity")
        time.sleep(2)
        tap("Local")
    else:
        tap("保存并连接")
    tap("确认并信任")
    time.sleep(2)
    tab(1)
    if "--upgrade" in sys.argv:
        sys.exit(0)
    Path("screenshots/terminal.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tap("会话管理")
    tap("查找与复制历史输出")
    input_text("搜索", "Session")
    tap("查找")
    tap("定位到终端")
    tap("会话管理")
    tap("终端设置")
    tap("终端字号")
    tap("增大")
    tap("应用")
    adb("shell", "input", "keyevent", "4")
    tab(1)
    tap("会话管理")
    tap("新建同主机会话")
    time.sleep(2)
    tab(2)
    tap("会话管理")
    time.sleep(.6)
    Path("screenshots/sessions.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tap("#1 ")
    tab(1)
    tap("断开")
    tap("断开", confirm=True)
    tab(2)
    tap("会话管理")
    tap("#2 ")
    tab(2)
