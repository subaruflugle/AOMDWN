import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
def sh(*a, t=60):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t)
    except Exception as e:
        class R: stdout=""; stderr=str(e)
        return R()
def shot(n):
    p=subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,timeout=60).stdout
    open(os.path.join(OUT,n+".png"),"wb").write(p); print("shot",n)
def tree(tag):
    print("TREE-"+tag, sh("shell","find","/sdcard/Download","-maxdepth","2","-printf","%p %s\\n").stdout.replace("\n"," | ")[:600])
def where(tag):
    print("ACT-"+tag, sh("shell","dumpsys","activity","activities").stdout.split("mResumedActivity")[-1][:200].replace("\n"," "))
def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    print("NOTIF-"+tag,[l.strip()[:120] for l in out.splitlines() if "aomdwn" in l.lower()][:8])

sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(7)
sh("shell","input","tap","540","1300"); time.sleep(2)
URL="https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.3/AOMDWN-1.3.3.apk"
sh("shell","am","start","-a","android.intent.action.VIEW","-d",URL,"-n","com.aomdwn.browser/.MainActivity")
time.sleep(22)
shot("01-after-download")
tree("after-download"); notif("after-download")
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("02-shade")
sh("shell","input","tap","540","736")
time.sleep(5)
shot("03-opened")
sh("shell","input","tap","540","700")
time.sleep(4)
shot("03b-opened-again")
tree("after-tap"); where("after-tap")
sh("shell","input","keyevent","4"); time.sleep(2)
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(4)
sh("shell","input","tap","116","2258"); time.sleep(3)
shot("04-menu")
