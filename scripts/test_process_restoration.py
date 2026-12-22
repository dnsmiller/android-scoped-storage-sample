"""Run outside the app so the test survives Android killing the app process."""

import argparse
from pathlib import Path
import re
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET

APP = "com.example.android_scoped_storage_example"
ACTIVITY = APP + "/com.sample.scoped_storage.MainActivity"
CAMERA = "com.android.camera2"
IMAGES = "content://media/external/images/media"


def wait_for(description, probe, timeout=20):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = probe()
        if result:
            return result
        time.sleep(0.25)
    raise AssertionError(f"Timed out waiting for {description}")


class Emulator:
    def __init__(self, serial):
        if not re.fullmatch(r"emulator-[0-9]+", serial):
            raise ValueError("Pass an explicit emulator serial, e.g. emulator-5554")
        self.serial = serial
        if self.adb("shell", "getprop", "ro.kernel.qemu") != "1":
            raise ValueError("This test requires an Android emulator")

    def adb(self, *args):
        return subprocess.check_output(
            ["adb", "-s", self.serial, *args], text=True, timeout=30
        ).strip()

    def pid(self):
        # pidof returns exit code 1 while the process is absent.
        return self.adb("shell", f"pidof {APP} || true")

    def screen(self, rotation=None):
        xml = self.adb("exec-out", "uiautomator", "dump", "/dev/tty")
        # UI Automator can return an empty root during window transitions.
        start, end = xml.find("<hierarchy"), xml.find("</hierarchy>")
        if start < 0 or end < 0:
            return []
        root = ET.fromstring(xml[start:end + len("</hierarchy>")])
        if rotation is not None and root.get("rotation") != rotation:
            return []
        return list(root.iter("node"))

    def wait_package(self, package):
        wait_for(package, lambda: any(n.get("package") == package for n in self.screen()))

    def back(self):
        self.adb("shell", "input", "keyevent", "KEYCODE_BACK")

    def press(self, bounds, long=False):
        left, top, right, bottom = map(int, re.findall(r"-?\d+", bounds))
        x, y = str((left + right) // 2), str((top + bottom) // 2)
        if long:
            self.adb("shell", "input", "swipe", x, y, x, y, "800")
        else:
            self.adb("shell", "input", "tap", x, y)

    def tap(self, text, long=False):
        def find_label():
            for node in self.screen():
                if node.get("package") == APP and node.get("text") == text:
                    return node.get("bounds")

        self.press(wait_for(text, find_label), long)

    def wait_filter(self, label):
        def selected():
            return any(
                node.get("package") == APP
                and (node.get("checked") == "true" or node.get("selected") == "true")
                and any(child.get("text") == label for child in node.iter())
                for node in self.screen()
            )

        wait_for(f"Media Store with {label} selected", selected)

    def restore_dialog(self):
        # Transparent dialogs leave the app paused. Home lets Android save the stopped activity.
        original = wait_for("app process", self.pid)
        activities = self.adb("shell", "dumpsys", "activity", "activities")
        task = re.search(re.escape(ACTIVITY) + r" t(\d+)\b", activities)
        if not task:
            raise AssertionError("Cannot identify the sample task")
        self.adb("shell", "input", "keyevent", "KEYCODE_HOME")

        def kill_background_process():
            self.adb("shell", "am", "kill", "--user", "current", APP)
            return not self.pid()

        wait_for("background process to exit", kill_background_process)
        # Starting MainActivity again can create a new screen above the pending dialog.
        self.adb("shell", "am", "task", "focus", task.group(1))
        restored = wait_for("process behind the restored dialog", self.pid)
        if restored == original:
            raise AssertionError("The original process is still running")
        print(f"Restored task {task.group(1)} (PID {original} -> {restored})")


def check_permission_dialog(device, rotate):
    def visible(rotation=None):
        return any(
            node.get("package", "").endswith(".permissioncontroller")
            and node.get("resource-id", "").endswith(":id/permission_allow_button")
            for node in device.screen(rotation)
        )

    wait_for("system permission dialog", visible)
    if not rotate:
        return

    previous = device.adb("shell", "wm", "user-rotation").split()
    if previous not in (["free"], ["lock", "0"]):
        raise ValueError("Start the emulator in portrait with rotation free or locked at 0")
    try:
        for angle in ("1", "0"):
            device.adb("shell", "wm", "user-rotation", "lock", angle)
            wait_for(f"permission dialog at rotation {angle}", lambda: visible(angle))
    finally:
        device.adb("shell", "wm", "user-rotation", *previous)
    print("Permission dialog survived landscape and portrait rotation")


def check_restoration(device, rotate, permission_death):
    if int(device.adb("shell", "getprop", "ro.build.version.sdk")) < 33:
        raise ValueError("The audio permission scenario requires API 33 or later")
    device.adb("shell", "am", "start", "-W", "-S", "--activity-clear-task", "-n", ACTIVITY)
    device.tap("Media Store")
    device.tap("Audio")
    device.wait_filter("Audio")
    original = wait_for("app process", device.pid)
    device.tap("Save photo preview")
    device.wait_package(CAMERA)

    # Keep the task and the pending Activity Result intact. Never force-stop here.
    device.adb("shell", "am", "kill", "--user", "current", APP)
    wait_for("background process to exit", lambda: not device.pid())
    device.back()
    device.wait_filter("Audio")
    restored = wait_for("restored process", device.pid)
    if restored == original:
        raise AssertionError("The original process is still running")
    print(f"Media Store restored with Audio selected (PID {original} -> {restored})")

    # A stale pending camera operation would block this request.
    device.tap("Grant access")
    check_permission_dialog(device, rotate)
    if permission_death:
        device.restore_dialog()
        check_permission_dialog(device, False)
    device.back()
    device.wait_filter("Audio")
    device.tap("Save photo preview")
    device.wait_package(CAMERA)
    device.back()
    device.wait_filter("Audio")
    print("Permission dismissal and a second camera request succeeded")


def image_uri(device, name):
    rows = device.adb("shell", "content", "query", "--uri", IMAGES, "--projection", "_id",
                      "--where", f"\"_display_name='{name}'\"")
    if rows == "No result found.":
        return None
    match = re.fullmatch(r"Row: 0 _id=(\d+)", rows)
    if not match:
        raise AssertionError(f"Unexpected MediaStore result: {rows}")
    return f"{IMAGES}/{match.group(1)}"


def delete_button(device, name, approve):
    # Never approve a dialog unless the system identifies our unique temporary image.
    nodes = [n for n in device.screen() if n.get("package", "").endswith(".providers.media.module")]
    if not any(name in (n.get("content-desc"), n.get("text")) for n in nodes):
        return None
    if not any("delete" in n.get("text", "").lower() for n in nodes):
        return None
    button = "android:id/button1" if approve else "android:id/button2"
    return next((n.get("bounds") for n in nodes if n.get("resource-id") == button), None)


def check_delete_restoration(device):
    grants = device.adb("shell", "dumpsys", "package", APP)
    if "android.permission.READ_MEDIA_IMAGES: granted=true" not in grants:
        raise ValueError("Grant image access on the disposable emulator before using --delete")
    # Shell owns this image, so the sample has to ask the system to delete it.
    name = f"test-{uuid.uuid4().hex[:12]}.webp"
    icon = Path(__file__).resolve().parents[1] / "app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp"
    device.adb("shell", "content", "insert", "--uri", IMAGES,
               "--bind", f"_display_name:s:{name}", "--bind", "mime_type:s:image/webp")
    uri = wait_for("temporary image", lambda: image_uri(device, name))
    try:
        subprocess.run(["adb", "-s", device.serial, "exec-in", "content", "write", "--uri", uri],
                       input=icon.read_bytes(), check=True, timeout=30)
        device.tap("Images")
        device.wait_filter("Images")
        for approve in (False, True):
            device.tap(name, long=True)
            device.tap("Remove")
            wait_for("system deletion request", lambda: delete_button(device, name, approve))
            device.restore_dialog()
            device.press(wait_for("restored deletion request", lambda: delete_button(device, name, approve)))
            device.wait_filter("Images")
            if not approve and image_uri(device, name) != uri:
                raise AssertionError("Cancelling deletion did not preserve the original URI")
        wait_for("approved deletion", lambda: image_uri(device, name) is None)
        wait_for("updated list", lambda: not any(n.get("text") == name for n in device.screen()))
        print("Cancellation preserved the image and approval removed it after process death")
    finally:
        if image_uri(device, name) == uri:
            device.adb("shell", "content", "delete", "--uri", uri)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial", help="Disposable Android emulator with the debug app installed")
    parser.add_argument("--rotate", action="store_true", help="Rotate during the audio request")
    parser.add_argument("--permission-death", action="store_true", help="Kill the app during the audio request")
    parser.add_argument("--delete", action="store_true", help="Test deletion of a temporary shell-owned image")
    args = parser.parse_args()
    emulator = Emulator(args.serial)
    check_restoration(emulator, args.rotate, args.permission_death)
    if args.delete:
        check_delete_restoration(emulator)
