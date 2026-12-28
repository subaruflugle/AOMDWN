import os, re, subprocess, time
OUT="shots"; os.makedirs(OUT, exist_ok=True)
def sh(*a, t=60): 
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t)
    except Exception as e: 
        class R: stdout=""; stderr=str(e)
        return R()
def shot(n):
    p=subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,timeout=60).stdout
    open(os.path.join(OUT,n+".png"),"wb").write(p); print("shot",n,len(p))
def files(tag):
    print("FILES-"+tag, sh("shell","ls","-la","/sdcard/Download/.AOMDWN").stdout.replace("\n"," | "))
    print("DLDIR-"+tag, sh("shell","ls","-la","/sdcard/Download").stdout.replace("\n"," | ")[:400])
def notif(tag):
    out=sh("shell","dumpsys","notification","--noredact").stdout
    open(os.path.join(OUT,"notifications-"+tag+".txt"),"w").write(out)
    print("NOTIF-"+tag,[l.strip()[:130] for l in out.splitlines() if "aomdwn" in l.lower()][:12])

sh("shell","settings","put","global","window_animation_scale","0")
sh("shell","am","start","-n","com.aomdwn.browser/.MainActivity"); time.sleep(7)
sh("shell","input","tap","540","1300")   # dismiss the notification prompt if it is there
time.sleep(2)
shot("01-home")

URLS=[("apk","https://github.com/subaruflugle/AOMDWN/releases/download/v1.3.3/AOMDWN-1.3.3.apk"),
      ("mp4","https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"),
      ("pdf","https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf")]
for tag,url in URLS:
    sh("shell","am","start","-a","android.intent.action.VIEW","-d",url,"-n","com.aomdwn.browser/.MainActivity")
    time.sleep(20)
    shot("02-"+tag)
    files(tag)
    notif(tag)
sh("shell","cmd","statusbar","expand-notifications"); time.sleep(3)
shot("03-shade")
sh("shell","input","tap","540","700")     # tap the first notification
time.sleep(4)
shot("04-after-tap")
files("final")
