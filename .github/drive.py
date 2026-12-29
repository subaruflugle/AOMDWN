import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.3/AOMDWN-1.4.3.apk"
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
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:400])

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:100].replace("\n"," "))

def tap(x,y,what):
    print("TAP-"+what, x, y)
    sh("shell","input","tap",str(x),str(y)); time.sleep(2)

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity"); time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:8])
shot("01-home-light")
tap(99,222,"theme"); time.sleep(3); shot("02-home-dark")
tap(99,222,"theme-back"); time.sleep(3); shot("03-home-light")

# the image download, watched from the first seconds
openurl(RAW+"pic.png"); time.sleep(3)
shot("04-pic-3s"); tree("pic-3s")
time.sleep(9); shot("05-pic-12s"); tree("pic-12s")
openurl(RAW+"dummy.pdf"); time.sleep(14)
openurl(APK); time.sleep(18)
tree("all")

# the open buttons
r=sh("root"); print("ROOT", r.stdout.strip()[:26]); time.sleep(3); sh("wait-for-device")
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(6)
shot("06-downloads")
tap(98,520,"open-pdf"); time.sleep(7); shot("07-open-pdf"); where("open-pdf")
sh("shell","input","keyevent","3"); time.sleep(2)
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(5)
tap(98,665,"open-image"); time.sleep(7); shot("08-open-image"); where("open-image")
sh("shell","input","keyevent","3"); time.sleep(2)

# the media sheet, three ways
openurl(MEDIA); time.sleep(12); shot("09-media-1")
tap(960,2050,"fab-1"); time.sleep(4); shot("10-media-1-fab")
openurl(MEDIA); time.sleep(12); shot("11-media-2")
tap(960,2050,"fab-2"); time.sleep(4); shot("12-media-2-fab")
openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny"); time.sleep(12); shot("13-wiki")
tap(960,2050,"fab-3"); time.sleep(4); shot("14-wiki-fab")
tap(960,1900,"fab-3b"); time.sleep(4); shot("15-wiki-fab-b")

# the shortcut dialog
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(6)
tap(144,1230,"add-tile"); time.sleep(4); shot("16-dialog")
