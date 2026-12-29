import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
JSD="https://cdn.jsdelivr.net/gh/subaruflugle/AOMDWN@screens/test/"
APK="https://github.com/subaruflugle/AOMDWN/releases/download/v1.4.4/AOMDWN-1.4.4.apk"
MEDIA="https://htmlpreview.github.io/?"+JSD+"media.html"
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

# a small file first, so the downloads screen has rows to open
openurl(JSD+"pic.png", 10)
# then the real APK over a throttled link, watched from the downloads screen
sh("emu","network","speed","edge"); time.sleep(2)
sh("shell","am","start","-a","android.intent.action.VIEW","-d",APK,"-n",PKG+"/.MainActivity"); time.sleep(2)
act("DownloadsActivity", 3); shot("01-dl-a")
for i in range(1,13):
    time.sleep(1.4); shot("02-progress-%02d"%i)
sh("emu","network","speed","full")
time.sleep(10); act("DownloadsActivity", 6); shot("03-downloads"); tree("dl")
tap(105,509,"open-pdf"); time.sleep(6); shot("04-open-pdf")
sh("shell","input","keyevent","4"); time.sleep(3)
act("DownloadsActivity", 5); tap(105,658,"open-image"); time.sleep(6); shot("05-open-image")
sh("shell","input","keyevent","4"); time.sleep(3)

# the media sheet on a rendered test page (htmlpreview over jsDelivr) and on a plain site page
openurl(MEDIA, 14); shot("06-media")
tap(64,1962,"fab-media"); time.sleep(5); shot("07-sheet-media")
sh("shell","input","keyevent","4"); time.sleep(2)
openurl("https://en.wikipedia.org/wiki/Cat", 13); shot("08-wiki")
tap(64,1962,"fab-wiki"); time.sleep(5); shot("09-sheet-wiki")
sh("shell","input","keyevent","4"); time.sleep(2)

# the shortcut dialog, from the home screen
tap(539,2167,"home-icon"); time.sleep(5); shot("10-home")
tap(144,1231,"add-tile"); time.sleep(4); shot("11-dialog")
sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(4); shot("12-dialog-filled")
sh("shell","input","keyevent","66"); time.sleep(5); shot("13-after-add")

# tabs: a few pages, then the tabs icon in the bottom bar
openurl(JSD+"page.html", 8)
openurl("https://en.wikipedia.org/wiki/Dog", 9)
tap(324,2167,"tabs-icon"); time.sleep(5); shot("14-tabs")
sh("shell","input","keyevent","4"); time.sleep(3)

# settings, straight to the activity
act("SettingsActivity", 8); shot("15-settings-1")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("16-settings-2")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("17-settings-3")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("18-settings-4")
sh("shell","input","swipe","540","1800","540","600","250"); time.sleep(3); shot("19-settings-5")
