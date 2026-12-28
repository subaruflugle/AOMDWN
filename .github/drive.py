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
    print("TREE-"+tag, sh("shell","ls","-laR","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:400])
    print("DL-"+tag, sh("shell","ls","-la","/sdcard/Download").stdout.replace("\n"," | ")[:400])
def where(tag):
    print("ACT-"+tag, sh("shell","dumpsys","activity","activities").stdout.split("mResumedActivity")[-1][:150].replace("\n"," "))
def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notif-"+tag+".txt"),"w").write(out)
    print("NOTIF-"+tag,[l.strip()[:120] for l in out.splitlines() if "aomdwn" in l.lower() or "AOMDWN" in l][:10])

sh("shell","rm","-rf","/sdcard/Download/.AOMDWN","/sdcard/Download/_.AOMDWN","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(7)
sh("shell","input","tap","540","1300"); time.sleep(2)
shot("01-home-ar")
URLS=[("apk","https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.3/AOMDWN-1.3.3.apk"),
      ("mp4","https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"),
      ("pdf","https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf"),
      ("plain","https://example.com")]
for tag,url in URLS:
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",url,"-n","com.aomdwn.browser/.MainActivity")
    time.sleep(20)
    shot("02-"+tag); tree(tag); notif(tag)
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("03-shade")
sh("shell","input","tap","540","736"); time.sleep(5)
shot("04-after-tap"); where("after-tap"); tree("after-tap")
sh("shell","input","keyevent","4"); time.sleep(2)
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(4)
sh("shell","input","tap","116","2258"); time.sleep(3)
shot("05-menu")
