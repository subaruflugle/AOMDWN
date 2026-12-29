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
def switches(tag):
    x = xml()
    out=[]
    for m in re.finditer(r'<node[^>]*class="android.widget.Switch"[^>]*>', x):
        node=m.group(0)
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        c=re.search(r'checked="(\w+)"', node)
        t=re.search(r'text="([^"]*)"', node)
        if b:
            x1,y1,x2,y2=map(int,b.groups())
            out.append((((x1+x2)//2,(y1+y2)//2), c.group(1) if c else "?", t.group(1) if t else ""))
    print("SWITCHES-"+tag, len(out), flush=True)
    for i,(c,ch,t) in enumerate(out):
        print("  SW"+str(i), c, ch, repr(t), flush=True)
    return out
def prefs():
    p = sh("shell","cat","/data/data/com.aomdwn.browser/shared_prefs/aomdwn.xml").stdout
    p = re.sub(r'\s+',' ', p)
    print("PREFS", p[:900], flush=True)

sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:16].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.SettingsActivity"); time.sleep(6); shot("01-settings")
sw = switches("start")
prefs()
if sw:
    c = sw[0][0]
    tap(c[0], c[1], "switch0-once"); time.sleep(2); shot("02-after1")
    s2 = switches("after1")
    tap(c[0], c[1], "switch0-twice"); time.sleep(2); shot("03-after2")
    s3 = switches("after2")
    prefs()
# font slider: find the seekbar and drag it
x = xml()
m = re.search(r'class="android.widget.SeekBar"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
if m:
    x1,y1,x2,y2 = map(int, m.groups())
    print("SEEKBAR", x1,y1,x2,y2, flush=True)
    y=(y1+y2)//2
    tap(x2-20, y, "seek-max"); time.sleep(2); shot("04-seek-max")
    prefs()
