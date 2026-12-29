import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.11/AOMDWN-1.4.11.apk"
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

# (a) filter "images 1" then the big button -> one item only
tap(685,987,"filter-images"); time.sleep(3); shot("04-filter-images")
tap(625,2167,"download-1"); time.sleep(4); shot("05-dl-one")
act("DownloadsActivity", 5); shot("06-downloads-one"); tree("one")
sh("shell","input","keyevent","4"); time.sleep(2)

# (b) back to all, download both, watch the video row move
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(5)
tap(64,1962,"fab-again"); time.sleep(5)
tap(963,987,"filter-all"); time.sleep(3); shot("07-filter-all")
sh("emu","network","speed","edge"); time.sleep(2)
tap(625,2167,"download-2"); time.sleep(3); shot("08-dl-two-a")
act("DownloadsActivity", 2); shot("09-dl-two-b")
for i in range(1,11):
    time.sleep(1.2); shot("10-progress-%02d"%i)
dumplog("multi")
tree("multi")
sh("emu","network","speed","full")
sh("shell","input","keyevent","4"); time.sleep(2)
sh("shell","am","force-stop",PKG); time.sleep(2)

# (c) tabs
openurl("https://en.wikipedia.org/wiki/Cat", 12); shot("11-tabs-before")
tap(324,2167,"tabs"); time.sleep(3); shot("12-tabs")
sh("shell","input","keyevent","4"); time.sleep(2)

# (d) shortcut dialog from home
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(5)
tap(541,2167,"home"); time.sleep(4); shot("13-home")
tap(161,1235,"add-tile"); time.sleep(4); shot("14-dialog")
tap(541,751,"name-field"); time.sleep(1); sh("shell","input","text","Wikipedia"); time.sleep(2)
tap(541,943,"url-field"); time.sleep(1); sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(7)
shot("15-dialog-typed")
tap(731,1099,"dialog-add"); time.sleep(6); shot("16-grid")
