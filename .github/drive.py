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
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(6)

# a. our own downloads screen, straight after the folder already has files
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(6)
shot("01-downloads"); where("downloads"); tree("downloads")

# b. the pdf again
addr(RAW+"dummy.pdf"); time.sleep(22)
shot("02-pdf"); tree("pdf"); notif("pdf"); where("pdf")

# c. back to our downloads screen and the notification tap
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(5)
shot("03-downloads-after"); where("downloads2")
sh("shell","input","keyevent","3"); time.sleep(3)
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("04-shade")
sh("shell","input","tap","540","920"); time.sleep(6)
shot("05-after-tap"); where("after-tap")
