import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.9/AOMDWN-1.3.9.apk"
PAGE="https://htmlpreview.github.io/?https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/page.html"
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
    ours=[l.split("pkg=")[1][:58] for l in out.splitlines() if "pkg=com.aomdwn.browser" in l and "id=" in l]
    sysn=[l.strip()[:60] for l in out.splitlines() if "pkg=com.android.providers.downloads" in l or "channel=downloads" in l]
    print("OURS-"+tag, ours[:4]); print("SYS-"+tag, sysn[:3])

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity")
    time.sleep(3)

print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:12] if "versionName=" in sh("shell","dumpsys","package",PKG).stdout else "?")
sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")

# 1 + 2: two downloads, then the folder and the notification
openurl(APK); time.sleep(22)
openurl(RAW+"dummy.pdf"); time.sleep(20)
tree("two"); notif("two")
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("01-shade"); notif("shade")
sh("shell","input","tap","540","860"); time.sleep(6)
shot("02-after-tap"); where("after-tap")

# 4: the open link on the first row of our downloads screen
sh("shell","input","tap","98","375"); time.sleep(7)
shot("03-open-tap"); where("open-tap")
sh("shell","input","keyevent","3"); time.sleep(2)

# 5: a file link inside a page
openurl(PAGE); time.sleep(10)
sh("shell","input","tap","540","400"); time.sleep(20)
shot("04-page-mp4"); tree("page"); where("page")

# 3: the downloads screen on its own
r=sh("root"); print("ROOT", r.stdout.strip()[:40]); time.sleep(3); sh("wait-for-device")
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(7)
shot("05-downloads"); where("downloads"); tree("final")
print("VERSION", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:10])
