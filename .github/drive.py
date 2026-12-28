import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.8/AOMDWN-1.3.8.apk"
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

def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    live=[]
    for l in out.splitlines():
        if "pkg=com.aomdwn.browser" in l and "id=" in l:
            live.append(l.split(": Notification")[0].split("pkg=")[1][:60])
    print("OURS-"+tag, live[:6])
    sysn=[l.strip()[:70] for l in out.splitlines() if "pkg=com.android.providers.downloads" in l or "channel=downloads" in l]
    print("SYS-"+tag, sysn[:4])

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity")
    time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")

# one download
openurl(APK); time.sleep(24)
tree("one"); notif("one")
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("01-shade-one")
sh("shell","input","tap","540","860"); time.sleep(6)
shot("02-after-tap"); where("after-tap")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("TAP1-missed")
    sh("shell","input","keyevent","3"); time.sleep(2)
    sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
    sh("shell","input","tap","540","800"); time.sleep(6)
    shot("02b-after-tap"); where("after-tap-2")

# the file must still be there after the download manager record is dropped
sh("shell","input","keyevent","3"); time.sleep(2)
tree("after-tap")

# a second download, to see the notification behave again
openurl(RAW+"dummy.pdf"); time.sleep(22)
tree("two"); notif("two")
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("03-shade-two")
sh("shell","input","keyevent","4"); time.sleep(2)

# the downloads screen, opened as root so it can be photographed on its own
r=sh("root"); print("ROOT", r.stdout.strip()[:60]); time.sleep(3)
sh("wait-for-device")
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(7)
shot("04-downloads"); where("downloads"); tree("final")
