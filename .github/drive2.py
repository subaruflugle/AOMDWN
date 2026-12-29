import os, re, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
PKG="com.aomdwn.browser"
def sh(*a, t=120):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t)
    except Exception as e:
        class R: stdout=""; stderr=str(e)
        return R()
def shot(n):
    p=subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,timeout=60).stdout
    open(os.path.join(OUT,n+".png"),"wb").write(p); print("shot",n,flush=True)
def tap(x,y,what):
    print("TAP",what,int(x),int(y),flush=True); sh("shell","input","tap",str(int(x)),str(int(y)))
def dump():
    sh("shell","uiautomator","dump","/sdcard/ui.xml",t=60)
    return sh("shell","cat","/sdcard/ui.xml",t=60).stdout
def nodes(x):
    out=[]
    for m in re.finditer(r'<node[^>]*>', x):
        s=m.group(0)
        cls=re.search(r'class="([^"]*)"',s); txt=re.search(r' text="([^"]*)"',s)
        b=re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',s)
        ch=re.search(r'checked="(\w+)"',s)
        if cls and b:
            out.append(dict(cls=cls.group(1), text=(txt.group(1) if txt else ""),
                            b=tuple(map(int,b.groups())), checked=(ch.group(1) if ch else None)))
    return out
def switches(x):
    ns=nodes(x); res=[]
    for n in ns:
        if n["cls"]!="android.widget.Switch": continue
        x1,y1,x2,y2=n["b"]; cy=(y1+y2)//2
        labels=[o["text"] for o in ns if o["cls"]=="android.widget.TextView" and o["text"]
                and abs((o["b"][1]+o["b"][3])//2-cy)<=34 and o["b"][2]<=x1+5]
        res.append(dict(b=n["b"], checked=n["checked"], label=(labels[0] if labels else "?")))
    return res
def state(tag):
    ss=switches(dump())
    print("STATE-"+tag, " | ".join("%s=%s@%s"%(s["label"],s["checked"],s["b"]) for s in ss), flush=True)
    return ss
def prefs(tag):
    p=sh("shell","cat","/data/data/%s/shared_prefs/aomdwn_prefs.xml"%PKG).stdout
    print("PREFS-"+tag, re.sub(r'\s+',' ',p)[:900], flush=True)
def back():
    sh("shell","input","keyevent","4"); time.sleep(3)
def open_settings():
    sh("shell","am","start","-n",PKG+"/.SettingsActivity"); time.sleep(5)
def seekbar():
    for n in nodes(dump()):
        if n["cls"]=="android.widget.SeekBar": return n["b"]
    return None
def seek(where, tag):
    b=seekbar()
    if not b: print("NO-SEEKBAR",tag,flush=True); return
    x1,y1,x2,y2=b; cy=(y1+y2)//2
    x = x1+6 if where=="min" else (x2-6 if where=="max" else (x1+x2)//2)
    tap(x,cy,"seek-"+tag); time.sleep(2)
    prefs(tag)
    for m in re.finditer(r' text="(\d+%)"', dump()): print("BADGE-"+tag, m.group(1), flush=True)
    shot("badge-"+tag)

sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(10)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:20].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device",t=90); time.sleep(3)

# ---- font size: a tab that is already open ----
sh("shell","am","start","-a","android.intent.action.VIEW","-d","https://en.wikipedia.org/wiki/Cat","-n",PKG+"/.MainActivity")
time.sleep(14); shot("01-page-100"); prefs("p100")
open_settings(); shot("02-settings-top")
seek("max","120"); back(); shot("03-page-120")
open_settings(); seek("min","80"); back(); shot("04-page-80")
open_settings(); seek("mid","100"); back(); shot("05-page-100-again")

# ---- every switch, one by one ----
open_settings(); shot("06-settings-start")
tested={}; page=0; results=[]
while page < 8:
    ss=switches(dump())
    todo=[s for s in ss if s["label"] not in tested]
    if not todo:
        sh("shell","input","swipe","540","1800","540","1000","300"); time.sleep(2); page+=1; continue
    for s in todo:
        x1,y1,x2,y2=s["b"]; cx,cy=(x1+x2)//2,(y1+y2)//2
        before=s["checked"]; lab=s["label"]
        tap(cx,cy,"sw:"+lab); time.sleep(2)
        mid=[t for t in switches(dump()) if t["label"]==lab]
        after=mid[0]["checked"] if mid else "?"
        tap(cx,cy,"sw-back:"+lab); time.sleep(2)
        end=[t for t in switches(dump()) if t["label"]==lab]
        again=end[0]["checked"] if end else "?"
        tested[lab]=True
        results.append((lab,s["b"],before,after,again))
        print("SW %s bounds=%s before=%s after1=%s after2=%s"%(lab,s["b"],before,after,again), flush=True)
shot("07-settings-end-of-sweep")

# ---- persistence: set a known state, kill the app, look again ----
def setsw(lab, want):
    for s in switches(dump()):
        if s["label"]==lab:
            x1,y1,x2,y2=s["b"]
            if s["checked"]!=want: tap((x1+x2)//2,(y1+y2)//2,"set:"+lab); time.sleep(2)
            return
for lab,want in [("الكوكيز","false"),("حجب الصور","true"),("إشعارات التنزيل","false")]:
    setsw(lab,want)
before=state("before-kill")
sh("shell","am","force-stop",PKG); time.sleep(2)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(8)
open_settings(); after=state("after-restart"); shot("08-settings-after-restart")
bmap={s["label"]:s["checked"] for s in before}
amap={s["label"]:s["checked"] for s in after}
for k in sorted(set(bmap)|set(amap)):
    print("PERSIST %s before=%s after=%s %s"%(k,bmap.get(k),amap.get(k),"OK" if bmap.get(k)==amap.get(k) else "MISMATCH"), flush=True)
print("DONE", flush=True)
