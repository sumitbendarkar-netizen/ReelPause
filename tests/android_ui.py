"""Exercise the installed APK on the disposable Actions emulator, with monitoring off."""

import subprocess as sp
import time
import xml.etree.ElementTree as ET
import re


def adb(*args):
    return sp.check_output(["adb", "shell", *args], text=True)


def find(label):
    for attempt in range(3):
        time.sleep(1)
        adb("uiautomator", "dump", "/sdcard/bloom.xml")
        xml = ET.fromstring(adb("cat", "/sdcard/bloom.xml"))
        nodes = xml.findall(".//node")
        match = next(
            (n for n in nodes if n.attrib.get("text", "").lower() == label.lower()),
            None,
        )
        if match is not None:
            return match
    raise AssertionError((label, [n.attrib.get("text") for n in nodes]))


def tap(label):
    bounds = find(label).attrib["bounds"]
    x, y, x2, y2 = map(int, re.findall(r"\d+", bounds))
    adb("input", "tap", str((x + x2) // 2), str((y + y2) // 2))


find("Your daily balance")
tap("Rules")
find("Your rules")
tap("Choose apps")
find("Instagram")
adb("input", "keyevent", "4")
tap("Focus")
find("Focus garden")
tap("Insights")
find("Your patterns")
tap("Today")
tap("Take a break")
find("Breathing in progress")
print("Navigation, app picker and breathing timer passed")
