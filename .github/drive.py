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
    print("TREE-"+tag, sh("shell","ls","-laR","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:600])

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:150].replace("\n"," "))

def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    print("NOTIF-"+tag, [l.strip()[:90] for l in out.splitlines() if "id=100" in l][:6])

def addr(url):
    sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(4)
    sh("shell","input","tap","540","135"); time.sleep(2)
    if "mInputShown=true" not in sh("shell","dumpsys","input_method").stdout:
        sh("shell","input","tap","540","700"); time.sleep(2)
    sh("shell","for i in $(seq 1 90); do input keyevent 67; done"); time.sleep(1)
    sh("shell","input","text",url); time.sleep(1)
    sh("shell","input","keyevent","66"); time.sleep(2)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(8)
shot("00-home")

# 1. a file link tapped inside a page
addr(RAW+"page.html"); time.sleep(10)
shot("01-page")
sh("shell","input","tap","540","300"); time.sleep(22)
shot("02-page-mp4"); tree("mp4-page"); where("mp4-page")

# 2. the same apk twice
addr(APK); time.sleep(22)
shot("03-apk1"); tree("apk1")
addr(APK); time.sleep(22)
shot("04-apk2"); tree("apk2"); notif("apk2")

# 3. the shade after both downloads
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("05-shade"); notif("shade")
sh("shell","input","keyevent","4"); time.sleep(2)

# 4. a direct pdf
addr(RAW+"dummy.pdf"); time.sleep(22)
shot("06-pdf"); tree("pdf"); notif("pdf"); where("pdf")

# 5. a plain page
addr("https://example.com"); time.sleep(10)
shot("07-plain"); where("plain")

# 6. our downloads screen on its own
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(6)
shot("08-downloads"); where("downloads"); tree("final")
sh("shell","input","keyevent","3"); time.sleep(3)

# 7. tapping our finished notification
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
