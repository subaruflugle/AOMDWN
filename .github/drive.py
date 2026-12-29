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
def logs():
    return sh("logcat","-d","-s","AOMDL:I","*:S",t=60).stdout
def sizes(tag):
    lines=[l.split("AOMDL",1)[-1].strip(": ") for l in logs().splitlines() if "AOMDL" in l]
    s=[l for l in lines if "size-" in l]
    print("LOG-"+tag, " || ".join(s[:12]), flush=True)

print("BEFORE", sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:300], flush=True)
sh("shell","rm","-rf","/sdcard/Download/AOMDWN")
sh("shell","am","start","-n",PKG+"/.MainActivity"); time.sleep(9)
print("VER", sh("shell","dumpsys","package",PKG).stdout.split("versionName=")[1][:16].replace("\n"," "), flush=True)
sh("root"); time.sleep(4); sh("wait-for-device", t=90); time.sleep(3)
sh("logcat","-c")

# (2) a video from a host that is not Wikimedia
openurl("https://test-videos.co.uk/bigbuckbunny/mp4-h264", 16); shot("01-tv")
tap(64,1962,"fab-tv"); time.sleep(6); shot("02-tv-sheet")
time.sleep(8); shot("03-tv-sizes"); sizes("tv")
tap(93,200,"close-sheet"); time.sleep(2)

# (3) filter images then the big button
openurl("https://en.wikipedia.org/wiki/Big_Buck_Bunny", 14); shot("04-wiki")
tap(64,1962,"fab-wiki"); time.sleep(6)
tap(685,987,"filter-images"); time.sleep(4); shot("05-filter-images")
tap(625,2167,"download-1"); time.sleep(5)
sh("shell","am","start","-n",PKG+"/.DownloadsActivity"); time.sleep(6); shot("06-downloads-one")
print("TREE", sh("shell","ls","-la","/sdcard/Download/AOMDWN").stdout.replace("\n"," | ")[:400], flush=True)
