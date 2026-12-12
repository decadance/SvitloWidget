"""On-device QA crawl for Світлограф 2.0 (app.svitlograf.v2).

Opens each tab, dumps the UI with uiautomator, taps every clickable element of the app one by one (re-opening the tab
after each tap), presses Back whenever another app comes up (never approves system dialogs), and checks logcat for
crashes and ANRs. Screenshots are taken only while the app itself is in front.

Usage: python device_crawl.py OUTDIR
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "app.svitlograf.v2"
OUT = sys.argv[1] if len(sys.argv) > 1 else "crawl"
os.makedirs(OUT, exist_ok=True)
ENV = dict(os.environ, MSYS_NO_PATHCONV="1")


def adb(*args, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True, env=ENV)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def front():
    m = re.search(r"topResumedActivity=.*? ([\w.]+)/", adb("shell", "dumpsys", "activity", "activities"))
    return m.group(1) if m else ""


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/qa_ui.xml")
    raw = adb("exec-out", "cat", "/sdcard/qa_ui.xml")
    try:
        return ET.fromstring(raw[raw.index("<?xml"):] if "<?xml" in raw else raw)
    except Exception:
        return None


def bounds(n):
    a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
    return (a + c) // 2, (b + d) // 2, (c - a) * (d - b)


def clickables(root):
    out = []
    for n in root.iter("node"):
        if n.get("package") != PKG or n.get("clickable") != "true" or n.get("enabled") != "true":
            continue
        x, y, area = bounds(n)
        if area <= 0:
            continue
        label = n.get("resource-id", "").split("/")[-1] or n.get("text") or n.get("content-desc") or n.get("class").split(".")[-1]
        out.append((label, x, y))
    return out


def shot(name):
    if front() != PKG:
        return
    png = adb("exec-out", "screencap", "-p", binary=True)
    with open(os.path.join(OUT, re.sub(r"[^\w.-]+", "_", name)[:80] + ".png"), "wb") as f:
        f.write(png)


def back_to_app():
    for _ in range(4):
        if front() == PKG:
            return True
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.8)
    return front() == PKG


def open_tab(tab):
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/app.svitlograf.HomeActivity")
    time.sleep(1.2)
    root = dump()
    if root is None:
        return False
    for n in root.iter("node"):
        if n.get("resource-id", "").endswith("/" + tab):
            x, y, _ = bounds(n)
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(1.0)
            return True
    return False


SKIP = re.compile(r"hero_share|btn_privacy|update_button|btn_check_updates", re.I)  # leave the app or hit the network: checked in Robolectric
log = []
adb("logcat", "-c")
for tab in ["nav_now", "nav_schedule", "nav_places", "nav_settings"]:
    if not open_tab(tab):
        log.append(f"{tab}: could not open")
        continue
    shot(f"{tab}_00")
    root = dump()
    targets = clickables(root) if root is not None else []
    log.append(f"{tab}: {len(targets)} clickable")
    for i in range(len(targets)):
        open_tab(tab)
        root = dump()
        now = clickables(root) if root is not None else []
        if i >= len(now):
            break
        label, x, y = now[i]
        if SKIP.search(label):
            log.append(f"  skip {label}")
            continue
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(1.2)
        where = front()
        log.append(f"  tap {label} → {where}")
        if where == PKG:
            shot(f"{tab}_{i:02d}_{label}")
        if not back_to_app():
            log.append(f"  !! could not return to the app after {label}")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")  # close sheets/dialogs the tap opened
        time.sleep(0.6)

crash = adb("logcat", "-d", "-b", "crash")
main = adb("logcat", "-d", "*:E")
problems = [l for l in (crash + main).splitlines() if PKG in l and re.search(r"FATAL|ANR|StrictMode|Exception", l)]
with open(os.path.join(OUT, "crawl-log.txt"), "w", encoding="utf-8") as f:
    f.write("\n".join(log) + "\n\n== problems ==\n" + "\n".join(problems) + "\n\n== crash buffer ==\n" + crash)
print("\n".join(log[-40:]))
print("problems:", len(problems))
