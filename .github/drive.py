import os, subprocess, time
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

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:110].replace("\n"," "))

def tap(x,y,what):
    print("TAP-"+what, x, y)
    sh("shell","input","tap",str(x),str(y)); time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:8])
shot("01-home")

# theme button top-left, twice
tap(99,222,"theme"); time.sleep(3); shot("02-home-dark")
tap(99,222,"theme-back"); time.sleep(3); shot("03-home-light")

# the menu
tap(108,2200,"menu"); time.sleep(3); shot("04-menu")

# downloads and the open buttons by fixed coordinates
sh("shell","am","start","-a","android.intent.action.VIEW","-d",RAW+"dummy.pdf","-n",PKG+"/.MainActivity"); time.sleep(18)
sh("shell","am","start","-a","android.intent.action.VIEW","-d",RAW+"pic.png","-n",PKG+"/.MainActivity"); time.sleep(18)
print("TREE", sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:400])
r=sh("root"); print("ROOT", r.stdout.strip()[:26]); time.sleep(3); sh("wait-for-device")
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(6)
shot("05-downloads")
tap(98,520,"open-pdf"); time.sleep(7); shot("06-open-pdf"); where("open-pdf")
sh("shell","input","keyevent","3"); time.sleep(2)
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(5)
tap(98,665,"open-image"); time.sleep(7); shot("07-open-image"); where("open-image")
sh("shell","input","keyevent","3"); time.sleep(2)

# the media page, and whatever sheet or button it shows
sh("shell","am","start","-a","android.intent.action.VIEW","-d",MEDIA,"-n",PKG+"/.MainActivity"); time.sleep(14)
shot("08-media")
tap(960,2050,"fab"); time.sleep(5); shot("09-media-fab")
tap(540,1900,"fab2"); time.sleep(5); shot("10-media-fab2")
