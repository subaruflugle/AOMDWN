import os, re, subprocess, time
OUT = "shots"; os.makedirs(OUT, exist_ok=True)
PKG = "com.aomdwn.browser"

def sh(*a, t=120):
    try:
        return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t)
    except Exception as e:
        class R: stdout = ""; stderr = str(e)
        return R()

def shot(n):
    p = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
    open(os.path.join(OUT, n + ".png"), "wb").write(p); print("shot", n, flush=True)

def tap(x, y, what):
    print("TAP", what, int(x), int(y), flush=True)
    sh("shell", "input", "tap", str(int(x)), str(int(y)))

def dump():
    sh("shell", "uiautomator", "dump", "/sdcard/ui.xml", t=60)
    return sh("shell", "cat", "/sdcard/ui.xml", t=60).stdout

def nodes(x):
    out = []
    for m in re.finditer(r'<node[^>]*>', x):
        s = m.group(0)
        cls = re.search(r'class="([^"]*)"', s); txt = re.search(r' text="([^"]*)"', s)
        b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', s)
        ch = re.search(r'checked="(\w+)"', s)
        de = re.search(r'content-desc="([^"]*)"', s)
        if cls and b:
            out.append(dict(cls=cls.group(1), text=(txt.group(1) if txt else ""),
                            b=tuple(map(int, b.groups())), checked=(ch.group(1) if ch else None),
                            desc=(de.group(1) if de else "")))
    return out

def switches(x):
    """Switches sit on the left in an RTL layout; the label is the TextView to their right."""
    ns = nodes(x); res = []
    for n in ns:
        if n["cls"] != "android.widget.Switch": continue
        x1, y1, x2, y2 = n["b"]; cy = (y1 + y2) // 2
        labels = [o for o in ns if o["cls"] == "android.widget.TextView" and o["text"]
                  and abs((o["b"][1] + o["b"][3]) // 2 - cy) <= 34 and o["b"][0] >= x2 - 12]
        labels.sort(key=lambda o: -o["b"][0])
        res.append(dict(b=n["b"], checked=n["checked"],
                        label=(labels[0]["text"] if labels else "?" + str(n["b"]))))
    return res

def find_by_bounds(ss, b):
    for s in ss:
        if s["b"] == b: return s
    cx, cy = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
    best = None
    for s in ss:
        sx, sy = (s["b"][0] + s["b"][2]) // 2, (s["b"][1] + s["b"][3]) // 2
        d = abs(sx - cx) + abs(sy - cy)
        if d <= 40 and (best is None or d < best[0]): best = (d, s)
    return best[1] if best else None

def dismiss_anr():
    """A system 'isn't responding' dialog steals the dump; clear it before reading anything."""
    for _ in range(2):
        x = dump()
        if "responding" not in x.lower() and "لا يستجيب" not in x:
            return False
        hit = False
        for n in nodes(x):
            if n["text"] in ("Wait", "انتظار", "Close app", "إغلاق التطبيق"):
                b = n["b"]; tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, "anr:" + n["text"])
                time.sleep(2); hit = True; break
        if not hit: return False
    return True

def to_top():
    for _ in range(6):
        sh("shell", "input", "swipe", "540", "800", "540", "1900", "200"); time.sleep(0.6)

def find_text(label, scrolls=6):
    for i in range(scrolls + 1):
        for n in nodes(dump()):
            if n["text"] and label in n["text"]:
                return n["b"]
        if i < scrolls:
            sh("shell", "input", "swipe", "540", "1700", "540", "900", "250"); time.sleep(1.5)
    return None

def tap_text(label):
    b = find_text(label)
    if not b:
        print("NO-ROW", label, flush=True); return False
    tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, "row:" + label)
    return True

def allow_notif():
    for n in nodes(dump()):
        if n["text"].strip() in ("Allow", "السماح"):
            b = n["b"]; tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, "notif-allow"); time.sleep(2); return True
    return False

def wait_for(pred, seconds=20, step=2):
    end = time.time() + seconds
    while time.time() < end:
        if pred(): return True
        time.sleep(step)
    return False

def has_desc(prefix):
    return any(n["desc"].startswith(prefix) for n in nodes(dump()))

def tap_desc(prefix):
    for n in nodes(dump()):
        if n["desc"].startswith(prefix):
            b = n["b"]; tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, prefix); return True
    print("NO-DESC", prefix, flush=True); return False

def tap_exact(label):
    for n in nodes(dump()):
        if n["text"].strip() == label:
            b = n["b"]; tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, "exact:" + label); return True
    print("NO-EXACT", label, flush=True); return False

def state(tag):
    ss = switches(dump())
    print("STATE-" + tag, " | ".join("%s=%s" % (s["label"], s["checked"]) for s in ss), flush=True)
    return ss

def prefs(tag):
    p = sh("shell", "cat", "/data/data/%s/shared_prefs/aomdwn_prefs.xml" % PKG).stdout
    m = re.search(r'name="font" value="(\d+)"', p)
    print("PREFS-" + tag, "font=" + (m.group(1) if m else "?"), flush=True)

def back():
    sh("shell", "input", "keyevent", "4"); time.sleep(3)

def open_settings():
    sh("shell", "am", "start", "-n", PKG + "/.SettingsActivity"); time.sleep(5)
    dismiss_anr()

def seekbar():
    for n in nodes(dump()):
        if n["cls"] == "android.widget.SeekBar": return n["b"]
    return None

def seek(where, tag):
    b = seekbar()
    if not b:
        print("NO-SEEKBAR", tag, flush=True); return None
    x1, y1, x2, y2 = b; cy = (y1 + y2) // 2
    # The bar is mirrored in RTL: the maximum is on the left.
    x = x1 + 8 if where == "max" else (x2 - 8 if where == "min" else (x1 + x2) // 2)
    tap(x, cy, "seek-" + tag); time.sleep(2)
    prefs(tag)
    val = None
    for m in re.finditer(r' text="(\d+%)"', dump()):
        val = m.group(1)
    print("BADGE-" + tag, val, flush=True)
    shot("badge-" + tag)
    return val

def setsw(lab, want):
    to_top()
    for _ in range(7):
        for s in switches(dump()):
            if s["label"] == lab:
                x1, y1, x2, y2 = s["b"]
                if s["checked"] != want:
                    tap((x1 + x2) // 2, (y1 + y2) // 2, "set:" + lab); time.sleep(2)
                print("SET-OK", lab, want, flush=True)
                return True
        sh("shell", "input", "swipe", "540", "1700", "540", "900", "250"); time.sleep(1.2)
    print("SET-MISSING", lab, flush=True)
    return False

# ---------------------------------------------------------------- boot hygiene
# Play Services once ANR'd and took our app with it; the notification banner and the
# launcher's own ANR dialog both steal the dump. Keep them off the screen, not off the device.
sh("shell", "settings", "put", "global", "heads_up_notifications_enabled", "0")
sh("shell", "am", "start", "-n", PKG + "/.MainActivity"); time.sleep(10)
dismiss_anr()
print("VER", sh("shell", "dumpsys", "package", PKG).stdout.split("versionName=")[1][:20].replace("\n", " "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)

# ---------------------------------------------------------------- font size on a tab that was already open
loaded = False
for attempt in range(3):
    sh("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", "https://en.wikipedia.org/wiki/Cat",
       "-n", PKG + "/.MainActivity")
    time.sleep(15)
    dismiss_anr()
    loaded = "wikipedia" in dump().lower()
    print("PAGE-LOADED try%d" % attempt, loaded, flush=True)
    if loaded: break
shot("01-page-100"); prefs("p100")
open_settings(); shot("02-settings-top")
seek("max", "200"); back(); shot("03-page-200")
open_settings(); seek("min", "50"); back(); shot("04-page-50")
open_settings(); seek("mid", "100"); back(); shot("05-page-100-again")

# ---------------------------------------------------------------- every switch, one at a time
open_settings(); shot("06-settings-start")
tested = {}; page = 0
while page < 10:
    ss = switches(dump())
    todo = [s for s in ss if s["label"] not in tested]
    if not todo:
        sh("shell", "input", "swipe", "540", "1900", "540", "900", "300"); time.sleep(2); page += 1; continue
    for s in todo:
        b = s["b"]; x1, y1, x2, y2 = b; cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
        lab = s["label"]
        tap(cx, cy, "sw:" + lab); time.sleep(2)
        m1 = find_by_bounds(switches(dump()), b); after1 = m1["checked"] if m1 else "?"
        tap(cx, cy, "sw-back:" + lab); time.sleep(2)
        m2 = find_by_bounds(switches(dump()), b); after2 = m2["checked"] if m2 else "?"
        tested[lab] = True
        print("SW %s bounds=%s before=%s after1=%s after2=%s" % (lab, b, s["checked"], after1, after2), flush=True)
shot("07-settings-end-of-sweep")

# ---------------------------------------------------------------- persistence: change three, kill the app, look again
for lab, want in [("مانع الكوكيز", "false"), ("حجب الصور", "true"), ("حجب إشعارات المواقع", "true")]:
    setsw(lab, want)
to_top(); before = state("before-kill")
sh("shell", "am", "force-stop", PKG); time.sleep(2)
sh("shell", "am", "start", "-n", PKG + "/.MainActivity"); time.sleep(8)
open_settings(); to_top(); after = state("after-restart"); shot("08-settings-after-restart")
bmap = {s["label"]: s["checked"] for s in before}
amap = {s["label"]: s["checked"] for s in after}
for k in sorted(set(bmap) | set(amap)):
    print("PERSIST %s before=%s after=%s %s" % (k, bmap.get(k), amap.get(k),
          "OK" if bmap.get(k) == amap.get(k) else "MISMATCH"), flush=True)

# ---------------------------------------------------------------- the new dialog look, the folder picker and the menu
sh("shell", "am", "start", "-n", PKG + "/.MainActivity"); time.sleep(6)
open_settings(); to_top()
if tap_text("مسار التنزيل"):
    time.sleep(2); shot("10-dlg-download-path")
    if tap_text("اختيار مجلد"):
        time.sleep(7); shot("11-folder-picker")
        if tap_text("Download"):
            time.sleep(3); shot("11b-picker-download")
            if tap_text("USE THIS FOLDER"):
                time.sleep(6); shot("11c-path-after-pick")
        back(); time.sleep(2)
    back(); time.sleep(1)
to_top()
if tap_text("محرك البحث"):
    time.sleep(2); shot("12-dlg-engine"); back(); time.sleep(1)
to_top()
if tap_text("لغة الواجهة"):
    time.sleep(2); shot("13-dlg-language"); back(); time.sleep(1)
to_top()
if tap_text("السجل"):
    time.sleep(4)
    if tap_text("مسح السجل"):
        time.sleep(2); shot("14-dlg-confirm"); back(); time.sleep(1)
    back(); time.sleep(2)
to_top(); shot("15-settings-cards")
back(); time.sleep(3)
opened = False
for n in nodes(dump()):
    if n["desc"] == "menu":
        b = n["b"]; tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, "menu"); opened = True; break
time.sleep(2)
print("MENU-OPENED", opened, "MENU-ITEMS", "جديد" in dump(), flush=True)
shot("16-menu")
time.sleep(1); shot("17-menu-settled")
# ---------------------------------------------------------------- the other screens
sh("shell", "input", "keyevent", "4"); time.sleep(2)
open_settings(); to_top()
if tap_text("السجل"):
    time.sleep(4); shot("18-history"); back(); time.sleep(2)
open_settings(); to_top()
if tap_text("الإحصائيات"):
    time.sleep(4); shot("19-stats"); back(); time.sleep(2)
open_settings(); to_top()
if tap_text("مسار التنزيل"):
    back(); time.sleep(1); to_top()
    if tap_text("إشعار التنزيل"):
        pass
for n in nodes(dump()):
    if n["text"] and n["text"].strip() == "التنزيلات":
        b = n["b"]; tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, "downloads-row"); break
time.sleep(4); shot("20-downloads"); back(); time.sleep(2)
back(); time.sleep(3)
opened_tabs = False
for n in nodes(dump()):
    if n["desc"] == "tabs":
        b = n["b"]; tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, "tabs"); opened_tabs = True; break
time.sleep(2)
print("TABS-OPENED", opened_tabs, flush=True)
shot("21-tabs")
# ---------------------------------------------------------------- downloads: share and delete on a row
sh("shell", "am", "start", "-n", PKG + "/.MainActivity"); time.sleep(4)
sh("shell", "am", "start", "-a", "android.intent.action.VIEW",
   "-d", "https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.12/AOMDWN-1.4.12.apk",
   "-n", PKG + "/.MainActivity")
time.sleep(25)
sh("shell", "am", "start", "-n", PKG + "/.DownloadsActivity"); time.sleep(4)
allow_notif()
sh("shell", "am", "start", "-n", PKG + "/.DownloadsActivity"); time.sleep(4)
print("DL-ROWS", wait_for(lambda: has_desc("share:"), 20), flush=True)
shot("22-downloads-actions")
if tap_desc("share:"):
    time.sleep(5); shot("23-share-sheet")
    back(); time.sleep(2)
if tap_desc("delete:"):
    time.sleep(2); shot("24-dlg-delete")
    if tap_exact("حذف"):
        time.sleep(2); shot("24b-after-delete")
        print("DL-AFTER-DELETE rows=", has_desc("share:"), flush=True)

# ---------------------------------------------------------------- the in-app updater
sh("shell", "am", "start", "-n", PKG + "/.MainActivity"); time.sleep(5)
open_settings(); to_top()
if tap_text("تحديث التطبيق"):
    ok = wait_for(lambda: "تحديث متاح" in dump(), 25)
    print("OFFER", ok, flush=True)
    shot("25-update-offer")
    if ok and tap_exact("تنزيل"):
        time.sleep(3); shot("26-update-progress")
        time.sleep(30); shot("27-update-after-download")
        x = dump()
        print("AFTER-DL permission-dialog", "السماح" in x, "installer", "packageinstaller" in x.lower(), flush=True)
        if tap_exact("السماح"):
            time.sleep(4); shot("28-unknown-sources"); back(); time.sleep(4)
            shot("29-installer")
        print("INSTALLER-VISIBLE", "packageinstaller" in dump().lower(), flush=True)
# ---------------------------------------------------------------- the floating button only when there is something
def has_fab():
    return any(n["desc"] == "fab-download" for n in nodes(dump()))

sh("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", "https://example.com", "-n", PKG + "/.MainActivity")
time.sleep(12); dismiss_anr()
print("FAB-PLAIN-PAGE", has_fab(), flush=True)
shot("30-plain-page")
sh("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", "https://en.wikipedia.org/wiki/Cat", "-n", PKG + "/.MainActivity")
time.sleep(15); dismiss_anr()
print("FAB-MEDIA-PAGE", has_fab(), flush=True)
shot("31-media-page")
sh("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", "https://example.com", "-n", PKG + "/.MainActivity")
time.sleep(12); dismiss_anr()
print("FAB-BACK-TO-PLAIN", has_fab(), flush=True)
shot("32-back-to-plain")
print("DONE", flush=True)
