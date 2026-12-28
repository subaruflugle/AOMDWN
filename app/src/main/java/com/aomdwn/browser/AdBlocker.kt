package com.aomdwn.browser

import android.content.Context
import java.util.concurrent.atomic.AtomicInteger

/** Real request-level ad blocker: blocks hosts from assets/adhosts.txt plus common ad paths. */
object AdBlocker {
    private val hosts = HashSet<String>()
    private val pathWords = listOf("/ads/", "/adserver", "/banner", "doubleclick", "googlesyndication",
        "adservice", "/pagead/", "analytics.js", "gtag/js", "/adsense", "advertisement")
    val blocked = AtomicInteger(0)
    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runCatching {
                context.assets.open("adhosts.txt").bufferedReader().forEachLine { line ->
                    val h = line.trim().lowercase()
                    if (h.isNotEmpty() && !h.startsWith("#")) hosts.add(h)
                }
            }
            loaded = true
        }
    }

    fun shouldBlock(url: String): Boolean {
        if (!loaded) return false
        val u = url.lowercase()
        val host = try {
            java.net.URI(u).host ?: return false
        } catch (e: Exception) { return false }
        if (host.isEmpty()) return false
        var h = host
        while (true) {
            if (hosts.contains(h)) { blocked.incrementAndGet(); return true }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        for (w in pathWords) if (u.contains(w)) { blocked.incrementAndGet(); return true }
        return false
    }

    fun count() = blocked.get()
    fun resetCount() = blocked.set(0)
}
