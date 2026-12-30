import os, re, subprocess, time
OUT = "shots"; os.makedirs(OUT, exist_ok=True)
PKG = "com.aomdwn.browser"

def sh(*a, t=180):
    try:
        return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t)
    except Exception as e:
        class R: stdout = ""; stderr = str(e)
        return R()

def shot(n):
    p = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=90).stdout
    open(os.path.join(OUT, n + ".png"), "wb").write(p); print("shot", n, flush=True)

def dump():
    sh("shell", "uiautomator", "dump", "/sdcard/ui.xml", t=90)
    return sh("shell", "cat", "/sdcard/ui.xml", t=90).stdout

def nodes(x):
    out = []
    for m in re.finditer(r'<node[^>]*>', x):
        s = m.group(0)
        txt = re.search(r' text="([^"]*)"', s)
        b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', s)
        if b:
            out.append(dict(text=(txt.group(1) if txt else ""), b=tuple(map(int, b.groups()))))
    return out

def tap_text(x, want, exact=False):
    for n in nodes(x):
        t = n["text"]
        if not t: continue
        if (t == want) or (not exact and want in t):
            x1, y1, x2, y2 = n["b"]
            print("TAP", want, "->", t, flush=True)
            sh("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            return True
    return False

sh("shell", "settings", "put", "global", "window_animation_scale", "0")
sh("shell", "am", "start", "-n", PKG + "/.VpnActivity")
time.sleep(6)
shot("vpn1_opening")
x = dump()
tap_text(x, "تحديث القائمة")
time.sleep(22)
shot("vpn2_countries")
x = dump()
open(os.path.join(OUT, "ui_countries.xml"), "w").write(x)
tried = 0
for want in ["ألمانيا", "هولندا", "أمريكا", "اليابان"]:
    if tap_text(x, want):
        tried += 1
        break
time.sleep(5)
x = dump()
# the system VPN consent dialog
for label in ["OK", "موافق", "Allow", "السماح"]:
    if tap_text(x, label, exact=True):
        break
time.sleep(4)
shot("vpn3_connecting")
for i in range(8):
    time.sleep(6)
    x = dump()
    if "متصل" in x and "الـIP" in x:
        break
shot("vpn4_connected")
open(os.path.join(OUT, "ui_connected.xml"), "w").write(x)
print("tried a country:", tried, flush=True)
