import os, re, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.0/AOMDWN-1.4.0.apk"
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
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:600])

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:120].replace("\n"," "))

def ui(tag):
    sh("shell","uiautomator","dump","/sdcard/ui.xml", t=45)
    x=sh("shell","cat","/sdcard/ui.xml").stdout
    open(os.path.join(OUT,"ui-"+tag+".xml"),"w").write(x)
    print("UI-"+tag, len(x))
    return x

def find(xml, keys):
    for m in re.finditer(r'<node[^>]*>', xml):
        tag=m.group(0)
        t=re.search(r'text="([^"]*)"', tag); d=re.search(r'content-desc="([^"]*)"', tag)
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if not b: continue
        s=((t.group(1) if t else "")+" "+(d.group(1) if d else "")).strip()
        for k in keys:
            if k.lower() in s.lower():
                x1,y1,x2,y2=map(int,b.groups())
                return ((x1+x2)//2,(y1+y2)//2)
    return None

def tapnode(xml, keys, what):
    p=find(xml, keys)
    if p:
        print("TAP-"+what, p)
        sh("shell","input","tap",str(p[0]),str(p[1])); time.sleep(3)
        return True
    print("NOTFOUND-"+what)
    return False

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity")
    time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(8)
x=ui("home-light"); shot("01-home-light")
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:8])

# theme
if tapnode(x, ["غامق","داكن","dark","الوضع"], "theme"):
    time.sleep(2); x=ui("home-dark"); shot("02-home-dark")
    tapnode(x, ["فاتح","light"], "theme-back")
    time.sleep(2); shot("03-home-light-again")

# downloads: apk, pdf, image
openurl(APK); time.sleep(22)
openurl(RAW+"dummy.pdf"); time.sleep(18)
openurl(RAW+"pic.png"); time.sleep(18)
tree("three")

# the open button
r=sh("root"); print("ROOT", r.stdout.strip()[:40]); time.sleep(3); sh("wait-for-device")
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(7)
shot("04-downloads"); x=ui("downloads")
opens=[m.start() for m in re.finditer(r'text="فتح"', x)]
print("OPEN-BUTTONS", len(opens))
if opens:
    m=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x[opens[0]:opens[0]+300])
    if m:
        x1,y1,x2,y2=map(int,m.groups())
        print("TAP-open", (x1+x2)//2, (y1+y2)//2)
        sh("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2)); time.sleep(6)
        shot("05-open-pdf"); where("open-pdf")
        sh("shell","input","keyevent","3"); time.sleep(2)
        sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(5)
        x=ui("downloads2")
        o2=[m.start() for m in re.finditer(r'text="فتح"', x)]
        if len(o2)>1:
            m=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x[o2[1]:o2[1]+300])
            if m:
                x1,y1,x2,y2=map(int,m.groups())
                print("TAP-open2", (x1+x2)//2, (y1+y2)//2)
                sh("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2)); time.sleep(6)
                shot("06-open-image"); where("open-image")

# the add-shortcut dialog
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(6)
x=ui("home2")
tapnode(x, ["إضافة","add"], "add-tile")
time.sleep(2); x=ui("dialog"); shot("07-dialog")
p=find(x, ["http","رابط","url","link"])
if p:
    print("TAP-field", p); sh("shell","input","tap",str(p[0]),str(p[1])); time.sleep(2)
    sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(4)
    shot("08-dialog-filled"); x=ui("dialog-filled")
    tapnode(x, ["إضافة","حفظ","موافق","add","save","ok"], "confirm")
    time.sleep(4); shot("09-grid")

# the theme must survive a restart
x=ui("home3")
tapnode(x, ["غامق","داكن","dark"], "theme-to-dark")
time.sleep(3)
sh("shell","am","force-stop",PKG); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(7)
shot("10-after-restart"); ui("restart")
print("VERSION", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:8])
