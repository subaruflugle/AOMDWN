import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
PAGE="https://htmlpreview.github.io/?https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/page.html"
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
    print("TREE-"+tag, sh("shell","ls","-laR","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:600])

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:130].replace("\n"," "))

def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    print("NOTIF-"+tag, [l.strip()[:80] for l in out.splitlines() if "id=100" in l][:6])

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity")
    time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")

openurl(PAGE); time.sleep(10)
shot("01-page")
sh("shell","input","tap","540","400"); time.sleep(18)
shot("02-page-mp4"); tree("mp4-page"); where("mp4-page")
if "clip2" not in sh("shell","ls","/sdcard/Download/AOMDWN").stdout:
    print("TAP-MISSED-1")
    sh("shell","input","tap","540","200"); time.sleep(15)
    shot("02b-page-mp4"); tree("mp4-page-2")

openurl(APK); time.sleep(22)
shot("03-apk1"); tree("apk1")
openurl(APK); time.sleep(22)
shot("04-apk2"); tree("apk2"); notif("apk2")

sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("05-shade"); notif("shade")
sh("shell","input","keyevent","4"); time.sleep(2)

openurl(RAW+"dummy.pdf"); time.sleep(22)
shot("06-pdf"); tree("pdf"); where("pdf")

openurl("https://example.com"); time.sleep(10)
shot("07-plain"); where("plain")
sh("shell","input","keyevent","4"); time.sleep(3)
shot("07b-back"); where("back")

sh("shell","input","keyevent","3"); time.sleep(2)
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(6)
shot("08-downloads"); where("downloads"); tree("final")
sh("shell","input","keyevent","3"); time.sleep(3)

sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("09-shade-tap")
sh("shell","input","tap","540","780"); time.sleep(6)
shot("10-after-tap"); where("after-tap")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("TAP1-missed")
    sh("shell","input","keyevent","3"); time.sleep(2)
    sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
    sh("shell","input","tap","540","920"); time.sleep(6)
    shot("10b-after-tap"); where("after-tap-2")
