import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.8/AOMDWN-1.4.8.apk"
PKG="com.aomdwn.browser"

def sh(*a, t=90):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t)
    except Exception as e:
        class R: stdout=""; stderr=str(e)
        return R()

def shot(n):
    p=subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,timeout=60).stdout
    open(os.path.join(OUT,n+".png"),"wb").write(p); print("shot",n,flush=True)

def tap(x,y,what):
    print("TAP-"+what,x,y,flush=True); sh("shell","input","tap",str(x),str(y))

def logs(tag="AOMDL"):
    return sh("logcat","-d","-s",tag+":I","*:S",t=60).stdout

def openurl(u, wait=4):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity"); time.sleep(wait)

def act(name, wait=6):
    sh("shell","am","start","-n",PKG+"/."+name); time.sleep(wait)

def tree(tag):
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:600], flush=True)

def dumplog(tag):
    out=logs()
    lines=[l for l in out.splitlines() if "AOMDL" in l]
    def clean(l):
        return l.split("AOMDL",1)[-1].strip(": ")
    size=[clean(l) for l in lines if "size-" in l]
    adds=[clean(l) for l in lines if ("add kind=" in l or "enqueue" in l)]
    poll=[clean(l) for l in lines if "poll" in l]
    print("LOG-"+tag+"-TOTAL", len(lines), "size", len(size), "add", len(adds), "poll", len(poll), flush=True)
    print("LOG-"+tag+"-SIZE", " || ".join(size[:12]), flush=True)
    print("LOG-"+tag+"-ADD", " || ".join(adds[:6]), flush=True)
    print("LOG-"+tag+"-POLLFIRST", " || ".join(poll[:5]), flush=True)
    print("LOG-"+tag+"-POLLLAST", " || ".join(poll[-5:]), flush=True)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:20].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)
print("GMSOFF", sh("shell","pm","disable-user","--user","0","com.google.android.gms").stdout.replace("\n"," ")[:200], flush=True)
sh("logcat","-c")

openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny", 16); shot("01-wiki")
tap(64,1962,"fab-wiki"); time.sleep(6); shot("02-sheet")
time.sleep(9); shot("03-sheet-sizes")
dumplog("sizes")

tap(114,1141,"row-circle-jpg"); time.sleep(3); shot("04-dl-a")
print("CIRCLE-ADDS", len([l for l in logs().splitlines() if "add kind=" in l]), flush=True)
tap(625,2167,"sheet-download-all"); time.sleep(3); shot("04c-dl-c")
print("BIGBTN-ADDS", len([l for l in logs().splitlines() if "add kind=" in l]), flush=True)
for i in range(1,7):
    time.sleep(1.5); shot("05-progress-%02d"%i)
adds=[l for l in logs().splitlines() if "add kind=" in l]
if not adds:
    print("RETRY-TAP: no add() after first tap", flush=True)
    tap(150,1150,"row-download-jpg2"); time.sleep(3); shot("04b-dl-b")
    for i in range(1,5):
        time.sleep(1.5); shot("05b-progress-%02d"%i)
    adds=[l for l in logs().splitlines() if "add kind=" in l]
print("ADDLINES", " || ".join(adds[:3]), flush=True)
tree("after-dl")
act("DownloadsActivity", 5); shot("07-downloads"); tree("dl-screen")
dumplog("after-dl")
print("PREFS", sh("shell","cat","/data/data/com.aomdwn.browser/shared_prefs/aomdwn_dl.xml").stdout.replace("\n"," ")[:1800], flush=True)
print("DMDUMPS", sh("shell","dumpsys","download").stdout.replace("\n"," ")[:1200], flush=True)
