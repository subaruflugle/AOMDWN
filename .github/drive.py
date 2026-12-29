import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
JSD="https://cdn.jsdelivr.net/gh/subaruflugle/AOMDWN@screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.5/AOMDWN-1.4.5.apk"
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
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:500], flush=True)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:20].replace("\n"," "), flush=True)
shot("01-home")
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)

openurl(JSD+"pic.png", 10)
sh("emu","network","speed","edge"); time.sleep(2)
sh("shell","am","start","-a","android.intent.action.VIEW","-d",APK,"-n",PKG+"/.MainActivity"); time.sleep(2)
act("DownloadsActivity", 2); shot("02-dl-a")
for i in range(1,13):
    time.sleep(1.3); shot("03-progress-%02d"%i)
sh("emu","network","speed","full")
time.sleep(12); act("DownloadsActivity", 6); shot("04-downloads"); tree("dl")
tap(105,512,"open-image"); time.sleep(6); shot("05-open-image")
sh("shell","input","keyevent","4"); time.sleep(3)

act("SettingsActivity", 8); shot("06-settings-1")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("07-settings-2")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("08-settings-3")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("09-settings-4")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("10-settings-5")

openurl(JSD+"page.html", 8)
tap(324,2167,"tabs-icon"); time.sleep(2); shot("11-tabs")
time.sleep(3); shot("12-tabs-later")
tap(111,2167,"menu"); time.sleep(3); shot("13-menu")
sh("shell","input","keyevent","4"); time.sleep(2)
tap(539,2167,"home-icon"); time.sleep(4); shot("14-home")
tap(144,1231,"add-tile"); time.sleep(4); shot("15-dialog")
sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(5); shot("16-dialog-filled")
