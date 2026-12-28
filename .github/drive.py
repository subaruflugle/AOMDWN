import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.7/AOMDWN-1.3.7.apk"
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
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:130].replace("\n"," "))

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity")
    time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")

openurl(APK); time.sleep(22)
openurl(RAW+"dummy.pdf"); time.sleep(20)
openurl(RAW+"clip2.mp4"); time.sleep(15)
tree("three")

# the downloads screen through the app menu, on a loaded page
openurl("https://example.com"); time.sleep(10)
sh("shell","input","tap","108","2200"); time.sleep(4)
shot("01-menu")
sh("shell","input","tap","135","1711"); time.sleep(6)
shot("02-downloads"); where("downloads")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("MENU-MISSED-1")
    sh("shell","input","tap","135","1690"); time.sleep(5)
    shot("02b-downloads"); where("downloads-2")

# and through the finished notification: expand the group first
sh("shell","input","keyevent","3"); time.sleep(2)
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("03-shade")
sh("shell","input","tap","540","775"); time.sleep(3)
shot("04-shade-expanded")
sh("shell","input","tap","540","860"); time.sleep(6)
shot("05-after-tap"); where("after-tap")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("TAP1-missed")
