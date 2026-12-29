import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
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

def openurl(u, wait=4):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity"); time.sleep(wait)

def act(name, wait=6):
    sh("shell","am","start","-n",PKG+"/."+name); time.sleep(wait)

def tree(tag):
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:600], flush=True)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:20].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)

openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny", 16); shot("01-wiki")
tap(64,1962,"fab-wiki"); time.sleep(5); shot("02-sheet")
time.sleep(6); shot("03-sheet-sizes")
tap(114,1141,"row-download-jpg"); time.sleep(2); shot("04-dl-a")
for i in range(1,11):
    time.sleep(1.2); shot("05-progress-%02d"%i)
time.sleep(10); shot("06-sheet-done")
tree("after-dl")
act("DownloadsActivity", 7); shot("07-downloads"); tree("dl-screen")
sh("shell","input","keyevent","4"); time.sleep(3)

act("SettingsActivity", 8); shot("08-settings")
tap(360,891,"search-engine"); time.sleep(4); shot("09-engines")
sh("shell","input","keyevent","4"); time.sleep(2)
act("SettingsActivity", 6)
tap(105,340,"theme-switch"); time.sleep(4); shot("10-settings-dark")
sh("shell","am","force-stop",PKG); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER2", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:20].replace("\n"," "), flush=True)
shot("11-after-restart")
