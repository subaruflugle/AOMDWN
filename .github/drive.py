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
    print("TAP-"+what,x,y,flush=True); sh("shell","input","tap",str(int(x)),str(int(y)))
def openurl(u, wait=4):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity"); time.sleep(wait)
def ui(tag):
    sh("shell","uiautomator","dump","/sdcard/ui.xml", t=60)
    xml = sh("shell","cat","/sdcard/ui.xml", t=60).stdout
    print("UIDUMP-"+tag+"-LEN", len(xml), flush=True)
    found = {}
    for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        t = m.group(1)
        if t and any(k in t for k in ("صور","فيديو","الكل","تنزيل")):
            x1,y1,x2,y2 = map(int, m.groups()[1:])
            found[t] = (x1,y1,x2,y2)
            print("UI", t, "bounds", x1,y1,x2,y2, "center", (x1+x2)//2, (y1+y2)//2, flush=True)
    return found

sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:16].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)

openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny", 14); shot("01-wiki")
tap(64,1962,"fab"); time.sleep(7); shot("02-sheet")
f = ui("sheet")
def center_of(sub):
    for t,b in f.items():
        if sub in t:
            return ((b[0]+b[2])//2, (b[1]+b[3])//2)
    return None
c = center_of("صور")
print("CENTER-IMAGES", c, flush=True)
if c is None:
    c = (694,1048)
    print("FALLBACK-COORD", c, flush=True)
tap(c[0], c[1], "filter-images"); time.sleep(4); shot("03-filter-images")
v = center_of("فيديو")
print("CENTER-VIDEO", v, flush=True)
if v:
    tap(v[0], v[1], "filter-video"); time.sleep(4); shot("04-filter-video")
