import os, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
JSD="https://cdn.jsdelivr.net/gh/subaruflugle/AOMDWN@screens/test/"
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

sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:20].replace("\n"," "), flush=True)
shot("01-home")

openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny", 15); shot("02-wiki")
tap(64,1962,"fab-wiki"); time.sleep(6); shot("03-sheet-wiki")
time.sleep(6); shot("04-sheet-wiki-later")
sh("shell","input","keyevent","4"); time.sleep(2)

openurl(MEDIA, 15); shot("05-media")
tap(64,1962,"fab-media"); time.sleep(6); shot("06-sheet-media")
time.sleep(6); shot("07-sheet-media-later")
print("LOGSIZE", flush=True)
