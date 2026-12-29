import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.9/AOMDWN-1.4.9.apk"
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

def logs():
    return sh("logcat","-d","-s","AOMDL:I","*:S",t=60).stdout

def openurl(u, wait=4):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity"); time.sleep(wait)

def act(name, wait=6):
    sh("shell","am","start","-n",PKG+"/."+name); time.sleep(wait)

def tree(tag):
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:500], flush=True)

def dumplog(tag):
    lines=[l.split("AOMDL",1)[-1].strip(": ") for l in logs().splitlines() if "AOMDL" in l]
    size=[l for l in lines if "size-" in l]
    poll=[l for l in lines if "poll" in l]
    print("LOG-"+tag+"-N", len(lines), "size", len(size), "poll", len(poll), flush=True)
    print("LOG-"+tag+"-SIZE", " || ".join(size[:10]), flush=True)
    print("LOG-"+tag+"-POLLFIRST", " || ".join(poll[:5]), flush=True)
    print("LOG-"+tag+"-POLLLAST", " || ".join(poll[-5:]), flush=True)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:20].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)
sh("logcat","-c")

openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny", 14); shot("01-wiki")
tap(64,1962,"fab-wiki"); time.sleep(5); shot("02-sheet")
time.sleep(7); shot("03-sheet-sizes")
dumplog("sizes")
tap(108,1205,"row-circle-jpg"); time.sleep(2); shot("04-dl-a")
for i in range(1,9):
    time.sleep(1.2); shot("05-progress-%02d"%i)
tree("after-dl")
act("DownloadsActivity", 5); shot("06-downloads"); tree("dl-screen")
dumplog("after-dl")
print("PREFS", sh("shell","cat","/data/data/com.aomdwn.browser/shared_prefs/aomdwn_dl.xml").stdout.replace("\n"," ")[:1500], flush=True)
sh("shell","input","keyevent","4"); time.sleep(2)

act("SettingsActivity", 7); shot("07-settings")
tap(158,511,"theme-switch"); time.sleep(4); shot("08-settings-dark")
sh("shell","am","force-stop",PKG); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9); shot("09-after-restart")

openurl("https://en.wikipedia.org/wiki/Cat", 12)
tap(324,1376,"tabs"); time.sleep(3); shot("10-tabs")
sh("shell","input","keyevent","4"); time.sleep(2)

sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(6)
tap(144,1231,"add-tile"); time.sleep(4)
tap(541,751,"name-field"); time.sleep(1); sh("shell","input","text","Wikipedia"); time.sleep(2)
tap(541,943,"url-field"); time.sleep(1); sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(6)
shot("11-dialog")
tap(731,1099,"dialog-add"); time.sleep(6); shot("12-grid")
