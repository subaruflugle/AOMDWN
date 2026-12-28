import os, re, subprocess, time, xml.etree.ElementTree as ET
OUT="shots"; os.makedirs(OUT, exist_ok=True)
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.3/AOMDWN-1.3.3.apk"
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
def back(w=2): sh("shell","input","keyevent","4"); time.sleep(w)

sh("shell","settings","put","global","window_animation_scale","0")
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(6)
n=nodes("00-launch"); tap_text(n,["Allow","Don’t allow","Don't allow"])
time.sleep(2)
shot("01-home-ar"); nodes("01-home-ar")
# the bottom bar: five buttons across y=2258. With the bar mirrored the menu is the leftmost one.
tap(116, 2258, 3)
if "الإعدادات" not in " ".join(x["t"] for x in nodes("02-menu-ar")):
    tap(964, 2258, 3)
shot("02-menu-ar"); m=nodes("02-menu-ar")
print("MENU-AR",[(x["t"][:26]) for x in m if x["t"]][:14])
tap_text(m,["الإعدادات","Settings"],w=3)
shot("03-settings-ar"); s=nodes("03-settings-ar")
print("SETTINGS-AR",[(x["t"][:26]) for x in s if x["t"]][:14])
for i in range(3):
    sh("shell","input","swipe","540","1800","540","900","300"); time.sleep(1)
shot("04-settings-ar-bottom"); s2=nodes("04-settings-ar-bottom")
print("SETTINGS-AR2",[(x["t"][:26]) for x in s2 if x["t"]][:14])
tap_text(s2,["لغة الواجهة","Language"],w=3)
l=nodes("05-language")
print("LANG",[(x["t"][:20]) for x in l if x["t"]])
tap_text(l,["English","الإنجليزية"],w=5)
shot("06-settings-en"); nodes("06-settings-en")
back(2); back(2)
shot("07-home-en"); nodes("07-home-en")

# a download of our own APK
sh("shell","am","start","-a","android.intent.action.VIEW","-d","https://www.wikipedia.org/","-n","com.aomdwn.browser/.MainActivity")
time.sleep(18)
shot("08-apk-page"); p=nodes("08-apk-page")
print("PAGE",[(x["t"][:26],x["d"][:16]) for x in p if x["t"] or x["d"]][:10])
tap(1000,2050,3)
shot("09-sheet"); sh_=nodes("09-sheet")
print("SHEET",[(x["t"][:26],x["d"][:16]) for x in sh_ if x["t"] or x["d"]])
tap_text(sh_,["تنزيل الكل","تنزيل","Download","نزّل","Download all"],w=10)
shot("10-after")
print("FILES", sh("shell","ls","-la","/sdcard/Download/.AOMDWN").stdout)
out=sh("shell","dumpsys","notification","--noredact").stdout
open(os.path.join(OUT,"notifications.txt"),"w").write(out)
print("NOTIF",[l.strip()[:140] for l in out.splitlines() if "AOMDWN" in l or "aomdwn" in l][:10])
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("11-shade"); nd=nodes("11-shade")
tap_text(nd,["AOMDWN","Downloaded","تم التنزيل"],w=4)
shot("12-after-tap")
print("FILES2", sh("shell","ls","-la","/sdcard/Download/.AOMDWN").stdout)
