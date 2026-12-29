import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
RAW="https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.4/AOMDWN-1.4.4.apk"
MEDIA="https://htmlpreview.github.io/?https://raw.githubusercontent.com/subaruflugle/AOMDWN/screens/test/media.html"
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
    print("TAP-"+what,x,y,flush=True)
    sh("shell","input","tap",str(x),str(y))

def openurl(u, wait=4):
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",u,"-n",PKG+"/.MainActivity")
    time.sleep(wait)

def act(name, wait=6):
    sh("shell","am","start","-n",PKG+"/."+name); time.sleep(wait)

def tree(tag):
    print("TREE-"+tag, sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:500], flush=True)

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","rm","-rf","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:30].replace("\n"," "), flush=True)
shot("01-home-light")

# theme: switch, wait 3s, look for a stuck scrim
tap(55,147,"theme-dark"); time.sleep(4); shot("02-home-dark")
tap(57,148,"theme-light"); time.sleep(4); shot("03-home-light-again")

# download progress: the real 2.1 MB APK over a throttled link so the row can be caught mid-way
sh("emu","network","speed","edge"); time.sleep(2)
openurl(APK, 2)
for i in range(1,13):
    time.sleep(2.2); shot("04-progress-%02d"%i)
sh("emu","network","speed","full")
time.sleep(6)
act("DownloadsActivity", 7); shot("05-downloads"); tree("dl")
tap(105,658,"open-image"); time.sleep(6); shot("06-open-image")
sh("shell","input","keyevent","4"); time.sleep(3)

# the media sheet, on four pages, always through the floating media button
openurl(MEDIA, 13); shot("07-media-1")
tap(64,1962,"fab-media-1"); time.sleep(4); shot("08-sheet-1")
openurl(MEDIA, 14); shot("09-media-2")
tap(64,1962,"fab-media-2"); time.sleep(4); shot("10-sheet-2")
openurl(RAW+"page.html", 10); shot("11-plain")
tap(64,1962,"fab-plain"); time.sleep(4); shot("12-sheet-3")
openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny", 13); shot("13-wiki")
tap(64,1962,"fab-wiki"); time.sleep(4); shot("14-sheet-4")
sh("shell","input","keyevent","4"); time.sleep(2)

# the shortcut dialog
act("MainActivity", 7); shot("15-home2")
tap(144,1230,"add-tile"); time.sleep(3); shot("16-dialog")
sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(4); shot("17-dialog-filled")
sh("shell","input","keyevent","66"); time.sleep(4); shot("18-dialog-enter")

# tabs: three pages, then the tabs overlay from the bottom bar
openurl(RAW+"page.html", 6)
openurl("https://en.wikipedia.org/wiki/Cat", 8)
openurl("https://en.wikipedia.org/wiki/Dog", 8)
tap(216,2167,"tabs-icon"); time.sleep(4); shot("19-tabs"); 
sh("shell","input","keyevent","4"); time.sleep(2)

# incognito, then the tabs overlay again
act("MainActivity", 5)
tap(111,2167,"menu"); time.sleep(3); shot("20-menu")
sh("shell","input","keyevent","4"); time.sleep(1)

# settings, straight to the activity
act("SettingsActivity", 7); shot("21-settings-light")
sh("shell","input","swipe","540","1900","540","700","300"); time.sleep(2); shot("22-settings-mid")
sh("shell","input","swipe","540","1900","540","700","300"); time.sleep(2); shot("23-settings-low")
sh("shell","input","swipe","540","1900","540","700","300"); time.sleep(2); shot("24-settings-end")
sh("shell","am","force-stop",PKG); time.sleep(2)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(8)
print("VER2", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:30].replace("\n"," "), flush=True)
shot("25-after-restart")
