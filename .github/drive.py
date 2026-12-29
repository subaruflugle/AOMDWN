import os, re, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
MEDIA="https://htmlpreview.github.io/?https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/media.html"
PKG="com.aomdwn.browser"

def sh(*a, t=90):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t)
    except Exception as e:
        class R: stdout=""; stderr=str(e)
        return R()

def shot(n):
    p=subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,timeout=60).stdout
    open(os.path.join(OUT,n+".png"),"wb").write(p); print("shot",n)

def tap(x,y,what):
    print("TAP-"+what, x, y)
    sh("shell","input","tap",str(x),str(y)); time.sleep(2)

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity"); time.sleep(3)

def ui(tag):
    for i in range(3):
        sh("shell","uiautomator","dump","/sdcard/ui.xml", t=40)
        x=sh("shell","cat","/sdcard/ui.xml").stdout
        if len(x) > 200:
            open(os.path.join(OUT,"ui-"+tag+".xml"),"w").write(x)
            return x
        time.sleep(2)
    open(os.path.join(OUT,"ui-"+tag+".xml"),"w").write("")
    print("UIEMPTY-"+tag); return ""

def find(x, keys, nth=0):
    hits=[]
    for m in re.finditer(r'<node[^>]*>', x):
        tag=m.group(0)
        t=re.search(r'text="([^"]*)"', tag); d=re.search(r'content-desc="([^"]*)"', tag)
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if not b: continue
        s=((t.group(1) if t else "")+" "+(d.group(1) if d else "")).strip()
        for k in keys:
            if k.lower() in s.lower():
                x1,y1,x2,y2=map(int,b.groups()); hits.append(((x1+x2)//2,(y1+y2)//2,s[:26])); break
    return hits[nth] if len(hits)>nth else None

def tapit(x, keys, what, nth=0, fallback=None):
    p=find(x, keys, nth)
    if p:
        tap(p[0],p[1],what); return True
    if fallback:
        tap(fallback[0],fallback[1],what+"-fb"); return True
    print("NOTFOUND-"+what); return False

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(8)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:8])

# the media sheet: htmlpreview twice, then Wikipedia, each with the floating button
openurl(MEDIA); time.sleep(11); shot("01-media-1")
tap(64,1962,"fab-media-1"); time.sleep(4); shot("02-sheet-1"); x=ui("sheet-1")
print("SHEET1", "عناصر" in x, len(x))
openurl(MEDIA); time.sleep(12); shot("03-media-2")
tap(64,1962,"fab-media-2"); time.sleep(4); shot("04-sheet-2"); x=ui("sheet-2")
print("SHEET2", "عناصر" in x, len(x))
openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny"); time.sleep(12)
tap(64,1962,"fab-wiki"); time.sleep(4); shot("05-sheet-3"); x=ui("sheet-3")
print("SHEET3", "عناصر" in x, len(x))

if "عناصر" in x or "تنزيل" in x:
    tapit(x, ["تنزيل الكل","download all"], "download-all"); time.sleep(4); shot("06-sheet-all")
    sh("shell","input","keyevent","4"); time.sleep(2)

# the shortcut dialog from home
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(7)
tap(144,1230,"add-tile"); time.sleep(4); shot("07-dialog"); x=ui("dialog")
f=find(x, ["http","رابط","url","link","اكتب"])
if f:
    tap(f[0],f[1],"field"); sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(6)
    shot("08-dialog-filled"); x=ui("dialog-filled")
    tapit(x, ["إضافة","حفظ","موافق","add","save"], "confirm", fallback=(540,1400)); time.sleep(5)
    shot("09-grid"); ui("grid")

# the menu, for the tabs and settings coordinates
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(6)
tap(108,2200,"menu"); time.sleep(3); shot("10-menu"); x=ui("menu")
tapit(x, ["تبويب جديد","new tab"], "new-tab", fallback=(135,700)); time.sleep(4)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(4)
tap(108,2200,"menu2"); time.sleep(3); x=ui("menu2")
tapit(x, ["تصفح خفي","incognito"], "incognito", fallback=(135,780)); time.sleep(5); shot("11-incognito")
x=ui("after-incognito")
tapit(x, ["التبويبات","tabs"], "tabs-screen", fallback=(414,2148)); time.sleep(4)
shot("12-tabs"); ui("tabs")
sh("shell","input","keyevent","4"); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(4)
tap(108,2200,"menu3"); time.sleep(3); x=ui("menu3")
tapit(x, ["الإعدادات","settings"], "settings", fallback=(135,1700)); time.sleep(5)
shot("13-settings"); ui("settings")
