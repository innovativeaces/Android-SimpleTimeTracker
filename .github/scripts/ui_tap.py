"""Tap the first on-screen element whose text or content-desc matches. Usage: ui_tap.py <needle> [exact]. Exit 1 if absent."""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

needle = sys.argv[1].lower()
exact = len(sys.argv) > 2
subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/w.xml"], check=True, capture_output=True)
subprocess.run(["adb", "pull", "/sdcard/w.xml", "/tmp/w.xml"], check=True, capture_output=True)
for node in ET.parse("/tmp/w.xml").iter("node"):
    for field in (node.get("text", ""), node.get("content-desc", "")):
        value = field.lower()
        if value and ((value == needle) if exact else (needle in value)):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                subprocess.run(["adb", "shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2)], check=True)
                print("tapped", sys.argv[1])
                sys.exit(0)
print("NOT FOUND", sys.argv[1])
sys.exit(1)
