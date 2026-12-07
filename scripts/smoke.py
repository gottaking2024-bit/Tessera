#!/usr/bin/env python3
"""Verify process restart on a disposable Android emulator with UI tests already run."""
import json
import os
import subprocess
import time
import xml.etree.ElementTree as ET

ADB = os.environ.get("ADB", "adb")
PACKAGE = "dev.tessera.home"
ACTIVITY = PACKAGE + "/.MainActivity"

def shell(*args):
    return subprocess.check_output((ADB, "shell", *args), timeout=70, text=True, errors="replace")

def read_layout():
    xml = shell("run-as", PACKAGE, "cat", "shared_prefs/tessera.xml")
    return json.loads(ET.fromstring(xml).find("string").text)

def main():
    before = read_layout()
    assert before["pages"] > 1, "Add at least one desktop page before running this check"
    shell("am", "force-stop", PACKAGE)
    shell("am", "start", "-n", ACTIVITY)
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        activity = shell("dumpsys", "activity", "activities")
        if any("mResumedActivity" in line and PACKAGE in line for line in activity.splitlines()):
            break
        time.sleep(1)
    else:
        raise AssertionError("Tessera did not return to the foreground")
    after = read_layout()
    assert before == after, "Stored layout changed on restart"
    print(f"PASS restarted with {after['pages']} pages and {len(after['items'])} items")

if __name__ == "__main__":
    main()
