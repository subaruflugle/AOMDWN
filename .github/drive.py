import os, re, subprocess, time, xml.etree.ElementTree as ET

OUT = "shots"; os.makedirs(OUT, exist_ok=True)
def sh(*a): return subprocess.run(["adb", *a], capture_output=True, text=True)
def shot(n):
    png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    open(os.path.join(OUT, n + ".png"), "wb").write(png); print("shot", n, len(png))
def nodes(name):
    sh("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    raw = sh("shell", "cat", "/sdcard/ui.xml").stdout
    open(os.path.join(OUT, name + ".xml"), "w").write(raw)
    out = []
    try: root = ET.fromstring(raw)
    except Exception: return out
    for n in root.iter("node"):
        t = (n.get("text") or "").strip(); d = (n.get("content-desc") or "").strip()
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
        if not m: continue
        x1, y1, x2, y2 = map(int, m.groups())
        out.append({"t": t, "d": d, "x": (x1+x2)//2, "y": (y1+y2)//2})
    return out
def tap(x, y, wait=2):
    sh("shell", "input", "tap", str(x), str(y)); time.sleep(wait)
def tap_text(ns, wants, wait=2):
    for w in wants:
        for n in ns:
            if w and (w in n["t"] or w in n["d"]):
                tap(n["x"], n["y"], wait); print("tapped", w); return True
    print("not found", wants); return False
def back(wait=2):
    sh("shell", "input", "keyevent", "4"); time.sleep(wait)

sh("shell", "settings", "put", "global", "window_animation_scale", "0")
sh("shell", "settings", "put", "global", "transition_animation_scale", "0")
sh("shell", "settings", "put", "global", "animator_duration_scale", "0")

sh("shell", "am", "start", "-n", "com.aomdwn.browser/.MainActivity")
time.sleep(6)
n = nodes("00-launch")
tap_text(n, ["Allow", "Don’t allow", "Don't allow", "سماح", "عدم السماح"])
time.sleep(2)
shot("01-home")

tap(972, 2270)          # the menu
time.sleep(2)
shot("02-menu")
m = nodes("02-menu")
print("MENU", [(x["t"][:24], x["d"][:20]) for x in m if x["t"] or x["d"]])

tap_text(m, ["الإعدادات", "Settings", "settings"], wait=3)
shot("03-settings")
s = nodes("03-settings")
print("SETTINGS", [(x["t"][:24], x["d"][:20]) for x in s if x["t"] or x["d"]])

# scroll to the bottom of the settings to see every row
for i in range(3):
    sh("shell", "input", "swipe", "540", "1800", "540", "900", "300"); time.sleep(1)
shot("04-settings-bottom")
s2 = nodes("04-settings-bottom")
print("SETTINGS2", [(x["t"][:24], x["d"][:20]) for x in s2 if x["t"] or x["d"]])

tap_text(s2, ["تحديث", "Filter", "update", "قوايم", "قوائم"], wait=4)
shot("05-filters-updated")
f = nodes("05-filters-updated")
print("FILTERS", [(x["t"][:30], x["d"][:20]) for x in f if x["t"] or x["d"]])

tap_text(f, ["اللغة", "Language"], wait=3)
shot("06-language")
l = nodes("06-language")
print("LANG", [(x["t"][:20], x["d"][:20]) for x in l if x["t"] or x["d"]])
tap_text(l, ["English", "الإنجليزية"], wait=3)
shot("07-english")
back(2); back(2)
shot("08-home-english")

sh("shell", "am", "start", "-a", "android.intent.action.VIEW",
   "-d", "https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg",
   "-n", "com.aomdwn.browser/.MainActivity")
time.sleep(14)
shot("09-image-page")
tap(1000, 2050)
time.sleep(3)
shot("10-media-sheet")
ms = nodes("10-media-sheet")
print("SHEET", [(x["t"][:24], x["d"][:20]) for x in ms if x["t"] or x["d"]])
tap_text(ms, ["تنزيل", "Download", "نزّل"], wait=6)
shot("11-after-download")
out = sh("shell", "dumpsys", "notification", "--noredact").stdout
open(os.path.join(OUT, "notifications.txt"), "w").write(out)
print("NOTIF", [l.strip() for l in out.splitlines() if "AOMDWN" in l][:10])
