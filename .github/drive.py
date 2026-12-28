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
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:130].replace("\n"," "))

def ids(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    print("IDS-"+tag, sorted(set(l.split("id=")[1][:4] for l in out.splitlines() if "pkg=com.aomdwn.browser" in l and "id=" in l)))

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")

# one download, then the shade once it is over
sh("shell","am","start","-a","android.intent.action.VIEW","-d",APK,"-n",PKG+"/.MainActivity"); time.sleep(25)
tree("apk"); ids("after-one")
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("01-shade-one"); ids("shade-one")
sh("shell","input","keyevent","4"); time.sleep(2)

# a second file so the downloads screen has more than one row
sh("shell","am","start","-a","android.intent.action.VIEW","-d",RAW+"dummy.pdf","-n",PKG+"/.MainActivity"); time.sleep(22)
tree("pdf"); ids("after-pdf")

# our downloads screen through the app menu
sh("shell","input","keyevent","3"); time.sleep(2)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(6)
shot("02-home")
sh("shell","input","tap","108","2200"); time.sleep(4)
shot("03-menu")
sh("shell","input","tap","135","1712"); time.sleep(5)
shot("04-downloads"); where("downloads")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("MENU-MISSED")

# and the finished notification itself
sh("shell","input","keyevent","3"); time.sleep(2)
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("05-shade")
sh("shell","input","tap","540","855"); time.sleep(6)
shot("06-after-tap"); where("after-tap")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("TAP1-missed")
    sh("shell","input","keyevent","3"); time.sleep(2)
    sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
    sh("shell","input","tap","540","780"); time.sleep(6)
    shot("06b-after-tap"); where("after-tap-2")
