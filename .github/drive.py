import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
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
    print("TREE-"+tag, sh("shell","ls","-laR","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:500])
    print("DL-"+tag, sh("shell","ls","-la","/sdcard/Download").stdout.replace("\n"," | ")[:300])

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:150].replace("\n"," "))

def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    keep=[l.strip()[:100] for l in out.splitlines() if "aomdwn" in l.lower() and ("id=" in l or "android.title" in l)]
    print("NOTIF-"+tag, keep[:10])

def ime():
    return "mInputShown=true" in sh("shell","dumpsys","input_method").stdout

def front():
    sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(4)

def addr(url):
    front()
    sh("shell","input","tap","540","135"); time.sleep(2)
    if not ime():
        sh("shell","input","tap","540","700"); time.sleep(2)
    print("IME-"+url[-14:], ime())
    sh("shell","for i in $(seq 1 90); do input keyevent 67; done"); time.sleep(1)
    sh("shell","input","text",url); time.sleep(1)
    sh("shell","input","keyevent","66"); time.sleep(2)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(8)
shot("00-home")

# 1. mp4 typed in the address bar
addr(RAW+"clip.mp4"); time.sleep(20)
shot("01-addr-mp4"); tree("mp4-addr"); notif("mp4-addr")

# 2. a different mp4 tapped inside a page
addr(RAW+"page.html"); time.sleep(10)
shot("02-page")
sh("shell","input","tap","540","300"); time.sleep(20)
shot("02-page-mp4"); tree("mp4-page"); notif("mp4-page"); where("mp4-page")

# 3. apk typed in the address bar, shade grabbed while it runs
addr("https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.6/AOMDWN-1.3.6.apk"); time.sleep(1)
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(2)
shot("03-shade-during")
sh("shell","input","keyevent","4"); time.sleep(20)
tree("apk"); notif("apk"); where("apk")

# 4. pdf typed in the address bar
addr(RAW+"dummy.pdf"); time.sleep(20)
shot("04-pdf"); tree("pdf"); notif("pdf"); where("pdf")

# 5. tap the finished notification
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("05-shade-done")
sh("shell","input","tap","540","920"); time.sleep(5)
shot("06-after-tap"); where("after-tap")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("TAP1-missed")
    sh("shell","input","keyevent","4"); time.sleep(2)
    sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
    sh("shell","input","tap","540","860"); time.sleep(5)
    shot("06b-after-tap"); where("after-tap-2")

# 6. our own downloads screen
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(5)
shot("07-downloads"); where("downloads-screen"); tree("final")

# 7. a plain page
addr("https://example.com"); time.sleep(10)
shot("08-plain"); where("plain")
