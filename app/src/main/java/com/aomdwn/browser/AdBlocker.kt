package com.aomdwn.browser

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

/**
 * Request-level ad blocker: hosts from assets/adhosts.txt plus an updatable list
 * downloaded from public hosts files (stored in filesDir/adhosts_remote.txt).
 */
object AdBlocker {
    private val hosts = HashSet<String>()
    private val remote = HashSet<String>()
    private val pathWords = listOf("/ads/", "/adserver", "/banner", "doubleclick", "googlesyndication",
        "adservice", "/pagead/", "analytics.js", "gtag/js", "/adsense", "advertisement")
    val blocked = AtomicInteger(0)
    @Volatile private var loaded = false
    @Volatile var remoteCount = 0
        private set

    private val sources = arrayOf(
        "https://adaway.org/hosts.txt",
        "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    )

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
            loadRemote(context)
            loaded = true
        }
    }

    private fun remoteFile(context: Context) = File(context.filesDir, "adhosts_remote.txt")

    fun loadRemote(context: Context) {
        remote.clear()
        runCatching {
            val f = remoteFile(context)
            if (!f.exists()) return
            f.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val h = parseLine(line)
                    if (h != null) remote.add(h)
                }
            }
        }
        remoteCount = remote.size
    }

    private fun parseLine(line: String): String? {
        val l = line.trim()
        if (l.isEmpty() || l.startsWith("#") || l.startsWith("!")) return null
        val parts = l.split('\t', ' ').filter { it.isNotEmpty() }
        val cand = when {
            parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1") -> parts[1]
            parts.size == 1 -> parts[0]
            else -> null
        } ?: return null
        val h = cand.lowercase()
        if (h == "localhost" || h == "localhost.localdomain" || h == "broadcasthost") return null
        if (!h.contains('.') || h.contains('/') || h.contains(' ')) return null
        return h
    }

    fun totalCount(context: Context): Int = hosts.size + remote.size

    /** Downloads a fresh list on a background thread. [done] runs on a background thread. */
    fun update(context: Context, done: (Boolean, Int, String?) -> Unit) {
        val app = context.applicationContext
        Thread {
            var ok = false
            var msg: String? = null
            var count = 0
            for (src in sources) {
                val tmp = File(app.filesDir, "adhosts_remote.tmp")
                try {
                    val conn = URL(src).openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 30000
                    conn.setRequestProperty("User-Agent", "AOMDWN/1.2")
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                    }
                    // keep only valid host lines so a bad response can't wreck the list
                    val clean = File(app.filesDir, "adhosts_remote_clean.txt")
                    var n = 0
                    tmp.bufferedReader().useLines { lines ->
                        clean.outputStream().bufferedWriter().use { w ->
                            lines.forEach { line ->
                                val h = parseLine(line)
                                if (h != null) { w.write(h); w.newLine(); n++ }
                            }
                        }
                    }
                    tmp.delete()
                    if (n < 500) {
                        clean.delete()
                        msg = "الملف اللي وصل صغير جدًا ($n سطر) — محتفظت بالقايمة القديمة"
                        continue
                    }
                    runCatching { remoteFile(app).delete() }
                    if (!clean.renameTo(remoteFile(app))) {
                        msg = "مقدرتش أحفظ القايمة"
                        continue
                    }
                    count = n
                    ok = true
                    break
                } catch (e: Exception) {
                    msg = e.message
                    runCatching { tmp.delete() }
                }
            }
            if (ok) {
                loadRemote(app)
                Prefs.setAdblockLastUpdate(app, System.currentTimeMillis())
            }
            done(ok, count, msg)
        }.start()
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
            if (hosts.contains(h) || remote.contains(h)) { blocked.incrementAndGet(); return true }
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
