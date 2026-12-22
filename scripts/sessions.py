import stat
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


class Directory(paramiko.SFTPServerInterface):
    tree = {"/": ["logs", "readme.txt"], "/logs": ["app.log", "events.txt"]}

    def stat(self, path):
        info = paramiko.SFTPAttributes()
        name = self.canonicalize(path)
        info.filename = name.rsplit("/", 1)[-1]
        info.st_mode = stat.S_IFDIR | 0o755 if name in self.tree else stat.S_IFREG | 0o644
        info.st_size = 128
        info.st_uid = info.st_gid = 0
        info.st_atime = info.st_mtime = 1700000000
        return info

    lstat = stat

    def list_folder(self, path):
        root = self.canonicalize(path)
        return [self.stat(root.rstrip("/") + "/" + name) for name in self.tree[root]]


def serve(client, index):
    server = Endpoint()
    server.ready = threading.Event()
    with paramiko.Transport(client) as transport:
        transport.add_server_key(host_key)
        transport.set_subsystem_handler("sftp", paramiko.SFTPServer, Directory)
        transport.start_server(server=server)
        channel = transport.accept(30)
        if index == 3:
            while transport.is_active():
                time.sleep(.2)
            return
        assert channel and server.ready.wait(30)
        channel.sendall(f"Session {index}\r\ndemo@localhost $ ".encode())
        while data := channel.recv(1024):
            if b"\x1b" in data:
                events.put(-index)
            if b"\t" in data:
                events.put(index)
                channel.sendall(f"input {index}\r\n".encode())


def accept(listener):
    for index in (1, 2, 3):
        client, _ = listener.accept()
        threading.Thread(target=serve, args=(client, index), daemon=True).start()


def adb(*args):
    return subprocess.check_output(["adb", *args])


def tap(label, field=False, confirm=False, inspect=False):
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/sessions.xml")
        tree = ET.fromstring(adb("exec-out", "cat", "/sdcard/sessions.xml"))
        for node in tree.iter("node"):
            if confirm and node.get("text") != label:
                continue
            if field and node.get("class") != "android.widget.EditText":
                continue
            if any((node.get(attr) or "").startswith(label) for attr in ("text", "content-desc")):
                if inspect:
                    return tree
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
    modern = int(adb("shell", "getprop", "ro.build.version.sdk")) >= 33
    if modern:
        adb("shell", "pm", "grant", "com.anqu.ssh", "android.permission.POST_NOTIFICATIONS")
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
        assert b"Success" in adb("install", "-r", "qizhou-v0.10.0.apk")
        adb("shell", "am", "start", "-W", "-n", "com.anqu.ssh/.MainActivity")
        time.sleep(2)
        tap("Local的详情")
        tap("终端", confirm=True)
    else:
        tap("保存并连接")
    tap("确认并信任")
    time.sleep(2)
    tab(1)
    if "--upgrade" in sys.argv:
        sys.exit(0)
    tap("键盘")
    tap("会话管理")
    tap("隐藏标题栏")
    tap("显示标题栏", inspect=True)
    Path("screenshots/compact.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tap("键盘")
    tap("显示标题栏", inspect=True)
    adb("shell", "input", "keyevent", "4")
    tap("会话管理", inspect=True)
    tab(1)
    tap("Esc")
    assert events.get(timeout=12) == -1
    tap("会话管理")
    tap("隐藏标题栏")
    tap("显示标题栏")
    if modern:
        adb("shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.systemui.navbar.gestural")
        time.sleep(2)
        tap("会话管理")
        tap("隐藏标题栏")
        tap("显示标题栏", inspect=True)
        adb("shell", "input", "touchscreen", "swipe", "1", "1250", "510", "1250", "320")
        tap("会话管理", inspect=True)
        tab(1)
    tap("断开")
    tap("断开当前会话", inspect=True)
    Path("screenshots/disconnect.png").write_bytes(adb("exec-out", "screencap", "-p"))
    adb("shell", "input", "keyevent", "4")
    tab(1)
    tap("键盘")
    time.sleep(.7)
    keyboard_open = b"mInputShown=true" in adb("shell", "dumpsys", "input_method")
    adb("shell", "input", "keyevent", "4")
    if keyboard_open:
        tap("会话管理", inspect=True)
        assert b"mInputShown=true" not in adb("shell", "dumpsys", "input_method")
        adb("shell", "input", "keyevent", "4")
    listing = tap("Local的详情", inspect=True)
    card = next(n for n in listing.iter("node") if n.get("content-desc") == "Local的详情")
    bounds = list(map(int, re.findall(r"\d+", card.get("bounds"))))
    assert bounds[3] - bounds[1] < bounds[2] - bounds[0], bounds
    Path("screenshots/servers.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tap("Local的详情")
    tap("管理服务器", inspect=True)
    Path("screenshots/detail.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tap("管理服务器")
    tap("编辑服务器")
    tap("保存服务器", inspect=True)
    adb("shell", "input", "keyevent", "4")
    tap("服务器详情", inspect=True)
    adb("shell", "input", "keyevent", "4")
    tap("会话", confirm=True)
    tap("已连接", inspect=True)
    Path("screenshots/session-list.png").write_bytes(adb("exec-out", "screencap", "-p"))
    adb("shell", "input", "keyevent", "4")
    tap("活动会话")
    tap("#1 ")
    tab(1)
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
    tap("应用", confirm=True)
    tap("14 sp", inspect=True)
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
    tap("文件")
    tap("logs")
    tap("events.txt", inspect=True)
    Path("screenshots/files.png").write_bytes(adb("exec-out", "screencap", "-p"))
    tap("搜索")
    input_text("文件名", "app")
    tap("搜索", confirm=True)
    result = tap("app.log", inspect=True)
    assert all(n.get("text") != "events.txt" for n in result.iter("node"))
    adb("shell", "input", "keyevent", "4")
    tap("events.txt", inspect=True)
    adb("shell", "input", "keyevent", "4")
    tap("readme.txt", inspect=True)
    adb("shell", "input", "keyevent", "4")
    tab(2)
