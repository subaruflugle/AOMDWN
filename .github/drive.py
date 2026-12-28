import os, re, subprocess, time, xml.etree.ElementTree as ET
OUT="shots"; os.makedirs(OUT, exist_ok=True)
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.1/AOMDWN-1.3.1.apk"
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

sh("shell","am","start","-a","android.intent.action.VIEW","-d",APK,"-n","com.aomdwn.browser/.MainActivity")
time.sleep(16)
shot("01-apk-page")
n=nodes("01-apk-page")
print("PAGE",[(x["t"][:26],x["d"][:18],x["x"],x["y"]) for x in n if x["t"] or x["d"]][:12])
tap(1000,2050,3)
shot("02-sheet")
s=nodes("02-sheet")
print("SHEET",[(x["t"][:26],x["d"][:18]) for x in s if x["t"] or x["d"]])
tap_text(s,["تنزيل الكل","تنزيل","Download","نزّل"],w=10)
shot("03-after")
print("FILES", sh("shell","ls","-la","/sdcard/Download/.AOMDWN").stdout)
print("FILES2", sh("shell","ls","-la","/sdcard/Download").stdout)
out=sh("shell","dumpsys","notification","--noredact").stdout
open(os.path.join(OUT,"notifications.txt"),"w").write(out)
print("NOTIF",[l.strip()[:140] for l in out.splitlines() if "AOMDWN" in l or "aomdwn" in l][:10])
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("04-shade")
nd=nodes("04-shade")
tap_text(nd,["AOMDWN","تم التنزيل","Downloaded","تنزيل"],w=4)
shot("05-after-tap")
print("FILES3", sh("shell","ls","-la","/sdcard/Download/.AOMDWN").stdout)
