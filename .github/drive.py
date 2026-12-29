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
sh("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
sh("shell","am","force-stop",PKG); time.sleep(3)
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(10)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:16].replace("\n"," "), flush=True)
shot("01-start")
tap(161,1235,"add-tile"); time.sleep(4); shot("02-dialog")
tap(541,1229,"name-field"); time.sleep(1); sh("shell","input","text","Wikipedia"); time.sleep(2); shot("03-name")
tap(541,1414,"url-field"); time.sleep(1); sh("shell","input","text","https://ar.wikipedia.org"); time.sleep(8); shot("04-typed")
tap(736,1573,"dialog-add"); time.sleep(8); shot("05-grid")
