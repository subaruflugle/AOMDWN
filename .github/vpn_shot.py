import os, subprocess, time

OUT = "shots"
os.makedirs(OUT, exist_ok=True)
PKG = "com.aomdwn.browser"

def sh(*a, t=120):
    try:
        return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t)
    except Exception as e:
        class R:
            stdout = ""
            stderr = str(e)
        return R()

def shot(n):
    p = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=90).stdout
    open(os.path.join(OUT, n + ".png"), "wb").write(p)
    print("shot", n, len(p), flush=True)

def save(name, text):
    open(os.path.join(OUT, name), "w").write(text or "")
    print("saved", name, len(text or ""), flush=True)

def tun_up():
    r = sh("shell", "ip", "-o", "addr", "show", "tun0")
    return "tun0" in (r.stdout or "")

def vpn_state():
    return (sh("shell", "dumpsys", "connectivity").stdout or "")

# The VPN consent dialog steals the tap. Granting the appop first means prepare() returns null
# and the country tap goes straight to connecting.
sh("shell", "appops", "set", PKG, "ACTIVATE_VPN", "allow")

sh("shell", "settings", "put", "global", "window_animation_scale", "0")
sh("shell", "am", "start", "-n", PKG + "/.VpnActivity")
time.sleep(9)
shot("vpn1_opening")
print("top:", (sh("shell", "dumpsys", "activity", "activities").stdout or "").split("mResumedActivity")[-1][:120].strip(), flush=True)

# Make sure the list is at the top before tapping rows by position. The country rows are drawn
# in order of server count, so the order can change between runs: try the ones we care about.
for _ in range(4):
    sh("shell", "input", "swipe", "540", "800", "540", "2000", "200")
    time.sleep(0.5)
time.sleep(1)
shot("vpn2_countries")
save("vpn2_countries.xml", sh("shell", "uiautomator", "dump", "/sdcard/ui.xml").stdout or "")

# Row centres on a 1080x2400 screen, measured from the layout of this screen.
rows = [("DE", 1697), ("NL", 1843), ("GB", 1553), ("US", 972), ("FR", 1930)]
connected = False
for name, y in rows:
    print("tap", name, y, flush=True)
    sh("shell", "input", "tap", "540", str(y))
    time.sleep(4)
    shot("vpn3_try_" + name)
    for i in range(7):
        time.sleep(5)
        if tun_up():
            connected = True
            break
        st = vpn_state()
        if "VPN" in st and "CONNECTED" in st.upper():
            connected = True
            break
    shot("vpn4_after_" + name)
    if connected:
        print("connected on", name, flush=True)
        break

time.sleep(3)
shot("vpn5_final")
save("vpn_ip.txt", sh("shell", "ip", "-o", "addr").stdout or "")
save("vpn_state.txt", vpn_state())
print("connected:", connected, flush=True)
