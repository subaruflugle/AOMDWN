package com.aomdwn.browser

import android.app.Service
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import libv2ray.Libv2ray
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The tunnel: Xray core listens on a local SOCKS port, hev-socks5-tunnel moves the tun
 * traffic into it. The app itself is kept out of the tun (addDisallowedApplication) so the
 * core's own connection to the node cannot loop back into the tunnel; the browser reaches
 * the same SOCKS port through a WebView proxy override.
 */
class AomVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var controller: Libv2ray.CoreController? = null
    private var worker: Thread? = null
    private val stopFlag = AtomicBoolean(false)
    private var hevStarted = false
    private var activeCode = ""

    private val handler = object : Libv2ray.CoreCallbackHandler {
        override fun onEmitStatus(code: Long, message: String?): Long = 0L
        override fun shutdown(): Long = 0L
        override fun startup(): Long = 0L
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Vpn.ACTION_STOP -> {
                shutdown()
                stopSelf()
            }
            Vpn.ACTION_START -> {
                val cc = intent.getStringExtra(Vpn.EXTRA_CODE) ?: ""
                if (cc.isNotBlank()) connect(cc)
            }
        }
        return Service.START_NOT_STICKY
    }

    private fun connect(cc: String) {
        if (activeCode == cc && Vpn.state == Vpn.CONNECTED) return
        shutdown()
        activeCode = cc
        stopFlag.set(false)
        Vpn.code = cc
        Vpn.state = Vpn.CONNECTING
        Vpn.exitIp = ""
        Vpn.exitLoc = ""
        Vpn.lastTried = 0
        Vpn.status = "بنجرب السيرفرات…"

        worker = Thread {
            try {
                Libv2ray.initCoreEnv(filesDir.absolutePath, "")
            } catch (_: Throwable) {
            }
            val list = Vpn.nodes(this).filter { it.code == cc }.take(8)
            if (list.isEmpty()) {
                fail("مفيش سيرفرات محفوظة للدولة دي — اعمل تحديث للقائمة")
                return@Thread
            }
            var ok = false
            for ((i, node) in list.withIndex()) {
                if (stopFlag.get()) return@Thread
                Vpn.lastTried = i + 1
                Vpn.status = "بنجرب سيرفر " + (i + 1) + " من " + list.size
                try {
                    val c = Libv2ray.newCoreController(handler)
                    controller = c
                    c.startLoop(Vpn.config(node), -1)
                } catch (_: Throwable) {
                    controller = null
                }
                Thread.sleep(1400)
                val t = Vpn.trace()
                if (t != null) {
                    Vpn.exitIp = t.first
                    Vpn.exitLoc = t.second
                    ok = true
                    break
                }
                try {
                    controller?.stopLoop()
                } catch (_: Throwable) {
                }
                controller = null
            }
            if (stopFlag.get()) return@Thread
            if (!ok) {
                fail("السيرفرات اللي في الدولة دي مش شغالة دلوقتي — جرّب دولة تانية أو حدّث القائمة")
                return@Thread
            }
            val builder = VpnService.Builder()
                .setSession("AOMDWN")
                .setMtu(1500)
                .addAddress("198.18.0.1", 30)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("8.8.8.8")
            try {
                builder.addDisallowedApplication(packageName)
            } catch (_: Throwable) {
            }
            val fd = try {
                builder.establish()
            } catch (_: Throwable) {
                null
            }
            if (fd == null) {
                fail("أندرويد رفض يفتح الـVPN — اتأكد إن مفيش تطبيق VPN تاني شغال")
                return@Thread
            }
            tun = fd
            startHev(fd)
            setWebViewProxy(true)
            Vpn.state = Vpn.CONNECTED
            Vpn.status = "متصل"
            val t2 = Vpn.trace()
            if (t2 != null) {
                Vpn.exitIp = t2.first
                Vpn.exitLoc = t2.second
            }
        }.also { it.start() }
    }

    private fun startHev(fd: ParcelFileDescriptor) {
        val cfg = buildString {
            appendLine("tunnel:")
            appendLine("  mtu: 1500")
            appendLine("  ipv4: 198.18.0.1")
            appendLine("socks5:")
            appendLine("  port: " + Vpn.SOCKS_PORT)
            appendLine("  address: 127.0.0.1")
            appendLine("  udp: 'udp'")
            appendLine("misc:")
            appendLine("  log-level: warn")
        }
        val f = File(filesDir, "hev.yaml")
        f.writeText(cfg)
        hevStarted = try {
            hev.htproxy.TProxyService.TProxyStartService(f.absolutePath, fd.fd)
        } catch (_: Throwable) {
            false
        }
    }

    private fun setWebViewProxy(on: Boolean) {
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
            val exec = java.util.concurrent.Executor { r -> r.run() }
            if (on) {
                val cfg = ProxyConfig.Builder()
                    .addProxyRule("socks5://127.0.0.1:" + Vpn.SOCKS_PORT)
                    .build()
                ProxyController.getInstance().setProxyOverride(cfg, exec) {}
            } else {
                ProxyController.getInstance().clearProxyOverride(exec) {}
            }
        } catch (_: Throwable) {
        }
    }

    private fun fail(msg: String) {
        Vpn.state = Vpn.FAILED
        Vpn.status = msg
        shutdown()
        stopSelf()
    }

    private fun shutdown() {
        stopFlag.set(true)
        try {
            setWebViewProxy(false)
        } catch (_: Throwable) {
        }
        if (hevStarted) {
            try {
                hev.htproxy.TProxyService.TProxyStopService()
            } catch (_: Throwable) {
            }
            hevStarted = false
        }
        try {
            controller?.stopLoop()
        } catch (_: Throwable) {
        }
        controller = null
        try {
            tun?.close()
        } catch (_: Throwable) {
        }
        tun = null
        activeCode = ""
        if (Vpn.state != Vpn.FAILED) {
            Vpn.state = Vpn.IDLE
            Vpn.status = ""
            Vpn.exitIp = ""
            Vpn.exitLoc = ""
        }
    }

    override fun onRevoke() {
        shutdown()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }
}
