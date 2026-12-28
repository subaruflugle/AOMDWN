import os, re, subprocess, time, xml.etree.ElementTree as ET
OUT="shots"; os.makedirs(OUT, exist_ok=True)
def sh(*a): return subprocess.run(["adb",*a],capture_output=True,text=True)
def shot(n):
    open(os.path.join(OUT,n+".png"),"wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
    print("shot",n)
def nodes(name):
    sh("shell","uiautomator","dump","/sdcard/ui.xml")
    raw=sh("shell","cat","/sdcard/ui.xml").stdout
    open(os.path.join(OUT,name+".xml"),"w").write(raw)
    out=[]
    try: root=ET.fromstring(raw)
    except Exception: return out
    for n in root.iter("node"):
        t=(n.get("text") or "").strip(); d=(n.get("content-desc") or "").strip()
        m=re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
        if not m: continue
        x1,y1,x2,y2=map(int,m.groups())
        out.append({"t":t,"d":d,"x":(x1+x2)//2,"y":(y1+y2)//2})
    return out
def tap(x,y,w=2): sh("shell","input","tap",str(x),str(y)); time.sleep(w)
def tap_text(ns,wants,w=2):
    for wd in wants:
        for n in ns:
            if wd and (wd in n["t"] or wd in n["d"]):
                tap(n["x"],n["y"],w); print("tapped",wd); return True
    print("not found",wants); return False

sh("shell","settings","put","global","window_animation_scale","0")
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(6)
n=nodes("00-launch"); tap_text(n,["Allow","Don’t allow","Don't allow"])
sh("shell","am","start","-a","android.intent.action.VIEW","-d","https://raw.githubusercontent.com/github/explore/main/topics/kotlin/kotlin.png","-n","com.aomdwn.browser/.MainActivity")
time.sleep(14)
shot("01-page")
n=nodes("01-page")
print("PAGE",[(x["t"][:22],x["d"][:18],x["x"],x["y"]) for x in n if x["t"] or x["d"]][:10])
tap(1000,2050,3)
shot("02-sheet")
s=nodes("02-sheet")
print("SHEET",[(x["t"][:24],x["d"][:18]) for x in s if x["t"] or x["d"]])
tap_text(s,["تنزيل","Download","نزّل","تنزيل الكل"],w=8)
shot("03-after")
out=sh("shell","dumpsys","notification","--noredact").stdout
open(os.path.join(OUT,"notifications.txt"),"w").write(out)
print("NOTIF",[l.strip()[:120] for l in out.splitlines() if "AOMDWN" in l][:8])
shot("04-notif")
