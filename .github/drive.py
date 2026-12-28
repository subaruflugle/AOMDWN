import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"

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
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:160].replace("\n"," "))

def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    keep=[l.strip()[:110] for l in out.splitlines() if "aomdwn" in l.lower()]
    print("NOTIF-"+tag, keep[:14])

def addr(url, y):
    sh("shell","input","tap","540",str(y)); time.sleep(1)
    sh("shell","for i in $(seq 1 90); do input keyevent 67; done"); time.sleep(1)
    sh("shell","input","text",url); time.sleep(1)
    sh("shell","input","keyevent","66"); time.sleep(2)

TOP=135      # address bar on a loaded page
MID=700      # address bar on the start page

sh("shell","pm","grant","com.aomdwn.browser","android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(8)
shot("00-home")

# 1. mp4 typed in the address bar
addr(RAW+"clip.mp4", MID); time.sleep(25)
shot("01-addr-mp4"); tree("mp4-addr"); notif("mp4-addr")

# 2. mp4 tapped inside a page
addr(RAW+"page.html", TOP); time.sleep(10)
shot("02-page")
sh("shell","input","tap","540","300"); time.sleep(25)
shot("02-page-mp4"); tree("mp4-page"); notif("mp4-page")

# 3. apk direct, and grab the shade while it is still downloading
addr("https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.6/AOMDWN-1.3.6.apk", TOP); time.sleep(1)
notif("apk-during")
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(2)
shot("03-shade-during")
sh("shell","input","keyevent","4"); time.sleep(20)
tree("apk"); notif("apk")

# 4. pdf direct
addr(RAW+"dummy.pdf", TOP); time.sleep(25)
shot("04-pdf"); tree("pdf"); notif("pdf")

# 5. tap the finished notification
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("05-shade-done")
sh("shell","input","tap","540","810"); time.sleep(5)
shot("06-after-tap"); where("after-tap")
if "DownloadsActivity" not in sh("shell","dumpsys","activity","activities").stdout:
    print("TAP1-missed")
    sh("shell","input","keyevent","4"); time.sleep(2)
    sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
    sh("shell","input","tap","540","950"); time.sleep(5)
    shot("06b-after-tap"); where("after-tap-2")

# 6. our own downloads screen, started directly, to show the files
sh("shell","am","start","-n","com.aomdwn.browser/.DownloadsActivity"); time.sleep(5)
shot("07-downloads"); tree("final"); where("downloads-screen")

# 7. a plain page still opens
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(5)
addr("https://example.com", TOP); time.sleep(10)
shot("08-plain")
