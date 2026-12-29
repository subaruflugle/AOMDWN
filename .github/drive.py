import os, re, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
PKG="com.aomdwn.browser"
def sh(*a, t=90):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t)
    except Exception as e:
        class R: stdout=""; stderr=str(e)
        return R()
def shot(n):
    p=subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,timeout=60).stdout
    open(os.path.join(OUT,n+".png"),"wb").write(p); print("shot",n,flush=True)
def tap(x,y,what):
    print("TAP-"+what,int(x),int(y),flush=True); sh("shell","input","tap",str(int(x)),str(int(y)))
def xml():
    sh("shell","uiautomator","dump","/sdcard/ui.xml", t=60)
    return sh("shell","cat","/sdcard/ui.xml", t=60).stdout
def sw(tag):
    x = xml(); out=[]
    for m in re.finditer(r'<node[^>]*class="android.widget.Switch"[^>]*>', x):
        node=m.group(0)
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        c=re.search(r'checked="(\w+)"', node)
        if b:
            x1,y1,x2,y2=map(int,b.groups())
            out.append(((x1,y1,x2,y2), c.group(1) if c else "?"))
    print("SW-"+tag, " ".join("%s@%s"%(b,ch) for b,ch in out), flush=True)
    return out
def prefs(tag):
    p = sh("shell","cat","/data/data/com.aomdwn.browser/shared_prefs/aomdwn_prefs.xml").stdout
    p = re.sub(r'\s+',' ', p)
    print("PREFS-"+tag, p[:700], flush=True)

sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:16].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.SettingsActivity"); time.sleep(6); shot("01-settings")
s = sw("start"); prefs("start")

# A) tap the ROW (label side) of the first switch twice
if s:
    (x1,y1,x2,y2),_ = s[0]
    ry = (y1+y2)//2
    tap(800, ry, "row0-once"); time.sleep(2); sw("row1"); prefs("row1"); shot("02-row-once")
    tap(800, ry, "row0-twice"); time.sleep(2); sw("row2"); prefs("row2"); shot("03-row-twice")

# B) tap a bottom feature switch (index 5) twice on its centre
if len(s) > 5:
    (x1,y1,x2,y2),_ = s[5]
    cx,cy = (x1+x2)//2, (y1+y2)//2
    tap(cx, cy, "sw5-once"); time.sleep(2); sw("sw5a"); prefs("sw5a"); shot("04-sw5-on")
    tap(cx, cy, "sw5-twice"); time.sleep(2); sw("sw5b"); prefs("sw5b"); shot("05-sw5-off")

# C) font slider to max, then check a page
x = xml()
m = re.search(r'class="android.widget.SeekBar"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
if m:
    x1,y1,x2,y2 = map(int, m.groups()); y=(y1+y2)//2
    tap(x1+8, y, "seek-min"); time.sleep(1); prefs("font-min"); shot("06-font-min")
    tap(x2-8, y, "seek-max"); time.sleep(1); prefs("font-max"); shot("07-font-max")
    x2b = xml()
    for mm in re.finditer(r'text="([^"]*%)"[^>]*bounds', x2b):
        print("BADGE", mm.group(1), flush=True)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(4)
sh("shell","am","start","-a","android.intent.action.VIEW","-d","https://en.wikipedia.org/wiki/Cat","-n",PKG+"/.MainActivity"); time.sleep(12)
shot("08-page-max")
