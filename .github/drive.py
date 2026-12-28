import os, re, subprocess, time, xml.etree.ElementTree as ET
OUT="shots"; os.makedirs(OUT, exist_ok=True)
LINKS=[("apk","https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.3/AOMDWN-1.3.3.apk"),
       ("mp4","https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"),
       ("pdf","https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf")]
def sh(*a): return subprocess.run(["adb",*a],capture_output=True,text=True)
def shot(n):
    open(os.path.join(OUT,n+".png"),"wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout); print("shot",n)
def nodes(name):
    sh("shell","uiautomator","dump","/sdcard/ui.xml"); raw=sh("shell","cat","/sdcard/ui.xml").stdout
    open(os.path.join(OUT,name+".xml"),"w").write(raw); out=[]
    try: root=ET.fromstring(raw)
    except Exception: return out
    for n in root.iter("node"):
        t=(n.get("text") or "").strip(); d=(n.get("content-desc") or "").strip()
        m=re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
        if not m: continue
        x1,y1,x2,y2=map(int,m.groups()); out.append({"t":t,"d":d,"x":(x1+x2)//2,"y":(y1+y2)//2})
    return out
def tap(x,y,w=2): sh("shell","input","tap",str(x),str(y)); time.sleep(w)
def tap_text(ns,wants,w=2):
    for wd in wants:
        for n in ns:
            if wd and (wd in n["t"] or wd in n["d"]): tap(n["x"],n["y"],w); print("tapped",wd); return True
    print("not found",wants); return False
def files(tag): print("FILES-"+tag, sh("shell","ls","-la","/sdcard/Download/.AOMDWN").stdout.replace("\n"," | "))

sh("shell","settings","put","global","window_animation_scale","0")
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(6)
n=nodes("00-launch"); tap_text(n,["Allow","Don’t allow","Don't allow"])
time.sleep(2)
shot("01-home-ar"); nodes("01-home-ar")

for tag,url in LINKS:
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",url,"-n","com.aomdwn.browser/.MainActivity")
    time.sleep(13)
    shot(f"02-{tag}-page"); p=nodes(f"02-{tag}-page")
    print("PAGE-"+tag,[(x["t"][:24],x["d"][:18]) for x in p if x["t"] or x["d"]][:8])
    tap(1000,2050,3)
    shot(f"03-{tag}-sheet"); s=nodes(f"03-{tag}-sheet")
    print("SHEET-"+tag,[(x["t"][:24],x["d"][:18]) for x in s if x["t"] or x["d"]][:10])
    tap_text(s,["تنزيل الكل","تنزيل","Download","نزّل","Download all"],w=8)
    shot(f"04-{tag}-after")
    files(tag)

out=sh("shell","dumpsys","notification","--noredact").stdout
open(os.path.join(OUT,"notifications.txt"),"w").write(out)
print("NOTIF",[l.strip()[:120] for l in out.splitlines() if "aomdwn" in l.lower()][:12])
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("05-shade")
nd=nodes("05-shade")
tap_text(nd,["AOMDWN","Downloaded","تم التنزيل","تنزيل"],w=5)
shot("06-after-tap")
files("final")
tap(116,2258,3)                 # the menu
m=nodes("07-menu")
tap_text(m,["التنزيلات","Downloads"],w=4)
shot("08-downloads-screen")
