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

def where(tag):
    out=sh("shell","dumpsys","activity","activities").stdout
    print("ACT-"+tag, out.split("mResumedActivity")[-1][:130].replace("\n"," "))

def openurl(u):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity")
    time.sleep(3)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")

openurl(APK); time.sleep(20)
openurl(RAW+"dummy.pdf"); time.sleep(18)
openurl(RAW+"clip2.mp4"); time.sleep(14)
print("TREE", sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:600])

r=sh("root"); print("ROOT", r.stdout.strip()[:80], r.stderr.strip()[:80]); time.sleep(3)
sh("wait-for-device")
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(7)
shot("01-downloads"); where("downloads")
sh("shell","input","keyevent","3"); time.sleep(2)
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("02-shade")
