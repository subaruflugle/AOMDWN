import os, re, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.2/AOMDWN-1.4.2.apk"
PAGE="https://htmlpreview.github.io/?https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/page.html"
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

def tree(tag):
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:500])

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:110].replace("\n"," "))

def ui(tag):
    sh("shell","uiautomator","dump","/sdcard/ui.xml", t=45)
    x=sh("shell","cat","/sdcard/ui.xml").stdout
    open(os.path.join(OUT,"ui-"+tag+".xml"),"w").write(x)
    return x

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
                x1,y1,x2,y2=map(int,b.groups())
                hits.append(((x1+x2)//2,(y1+y2)//2,s[:26])); break
    return hits[nth] if len(hits)>nth else None

def tap(x, keys, what, nth=0):
    p=find(x, keys, nth)
    if p:
        print("TAP-"+what, p[0], p[1], p[2])
        sh("shell","input","tap",str(p[0]),str(p[1])); time.sleep(3); return True
    print("NOTFOUND-"+what); return False

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity"); time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:8])
x=ui("home"); shot("01-home-light")

if tap(x, ["غامق","داكن","dark"], "theme-dark"):
    time.sleep(2); x=ui("home-dark"); shot("02-home-dark")
    tap(x, ["فاتح","light"], "theme-light"); time.sleep(2); shot("03-home-light-again")

# downloads and the open button
openurl(APK); time.sleep(20)
openurl(RAW+"dummy.pdf"); time.sleep(15)
openurl(RAW+"pic.png"); time.sleep(15)
tree("three")
r=sh("root"); print("ROOT", r.stdout.strip()[:26]); time.sleep(3); sh("wait-for-device")
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(7)
shot("04-downloads"); x=ui("downloads")
o=[m for m in re.finditer(r'text="فتح"', x)]
print("OPEN-BUTTONS", len(o))
for i,tag in enumerate(["pdf","image"]):
    if len(o)>i:
        m=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x[o[i]:o[i]+260])
        if m:
            b=list(map(int,m.groups())); cx,cy=(b[0]+b[2])//2,(b[1]+b[3])//2
            print("TAP-open-"+tag, cx, cy)
            sh("shell","input","tap",str(cx),str(cy)); time.sleep(7)
            shot("05-open-"+tag); where("open-"+tag)
            sh("shell","input","keyevent","3"); time.sleep(2)
            sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(5)
            x=ui("downloads-"+tag)

# the shortcut dialog
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(6)
x=ui("home2")
if tap(x, ["إضافة","add"], "add-tile"):
    time.sleep(2); x=ui("dialog"); shot("06-dialog")
    f=find(x, ["http","رابط","url","link","اكتب"])
    if f:
        print("TAP-field", f[0], f[1])
        sh("shell","input","tap",str(f[0]),str(f[1])); time.sleep(2)
        sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(6)
        shot("07-dialog-filled"); x=ui("dialog-filled")
        tap(x, ["إضافة","حفظ","موافق","add","save"], "confirm"); time.sleep(6)
        shot("08-grid"); ui("grid")

# tabs
x=ui("home3"); tap(x, ["المزيد","⋮","menu"], "menu"); time.sleep(2)
x=ui("menu"); shot("09-menu")
for i in range(2):
    if tap(x, ["تبويب جديد","new tab"], "new-tab"): time.sleep(4); x=ui("after-newtab")
tap(x, ["تصفح خفي","incognito"], "incognito"); time.sleep(5)
x=ui("after-incognito"); shot("10-after-incognito")
tap(x, ["التبويبات","tabs"], "tabs-screen"); time.sleep(4)
x=ui("tabs"); shot("11-tabs")
sh("shell","input","keyevent","4"); time.sleep(3)

# settings
x=ui("home4"); tap(x, ["المزيد","⋮","menu"], "menu2"); time.sleep(2)
x=ui("menu2"); tap(x, ["الإعدادات","settings"], "settings"); time.sleep(4)
x=ui("settings"); shot("12-settings-dark")
tap(x, ["غامق","داكن","dark","المظهر"], "settings-theme"); time.sleep(3)
shot("13-settings-light"); ui("settings-light")
sh("shell","input","keyevent","3"); time.sleep(3)
sh("shell","am","force-stop",PKG); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(8)
shot("14-after-restart"); ui("restart")

# the new media sheet
openurl(MEDIA); time.sleep(12)
shot("15-media-page"); x=ui("media-page")
for k in ["عناصر قابلة للتنزيل","تنزيل","download","عناصر"]:
    p=find(x,[k])
    if p: print("FOUND", k, p)
sh("shell","input","keyevent","4"); time.sleep(2)
openurl(PAGE); time.sleep(8)
sh("shell","input","tap","540","400"); time.sleep(18)
shot("16-page-link"); tree("page")
print("VERSION", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:8])
