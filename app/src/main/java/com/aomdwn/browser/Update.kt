package com.aomdwn.browser

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The in-app updater. It asks the AOMDWN site for the newest build, compares it with the version
 * that is installed, and when there is something newer it offers to open the site, where the
 * download and the install happen. Nothing is downloaded inside the app.
 */
object Update {
    /** The site asks GitHub for the newest release on its side; the app only ever talks to the site. */
    private const val API = "https://aomdwn.pages.dev/api/latest"
    private const val SITE = "https://aomdwn.pages.dev/"
    private val main = Handler(Looper.getMainLooper())

    data class Info(val version: String, val url: String, val notes: String)

    fun installed(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "1.0.0"
    } catch (e: Exception) {
        "1.0.0"
    }

    /** true when [a] is a newer version than [b], both written like "1.4.12". */
    fun newer(a: String, b: String): Boolean {
        val x = a.trim().removePrefix("v").split(".", "-")
        val y = b.trim().removePrefix("v").split(".", "-")
        for (i in 0 until maxOf(x.size, y.size)) {
            val l = x.getOrNull(i)?.toIntOrNull() ?: 0
            val r = y.getOrNull(i)?.toIntOrNull() ?: 0
            if (l != r) return l > r
        }
        return false
    }

    fun check(cb: (Info?) -> Unit) {
        Thread {
            var info: Info? = null
            try {
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.connectTimeout = 12000
                conn.readTimeout = 12000
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("User-Agent", "AOMDWN")
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val o = JSONObject(text)
                val version = o.optString("version", "").removePrefix("v")
                val url = o.optString("url", "")
                if (o.optBoolean("ok", false) && version.isNotBlank() && url.isNotBlank()) {
                    info = Info(version, url, o.optString("notes", ""))
                }
            } catch (e: Exception) {
                info = null
            }
            val found = info
            main.post { cb(found) }
        }.start()
    }

    // ------------------------------------------------------------------ the screens

    /** Checks quietly on launch (at most every six hours) or on demand from Settings. */
    fun checkNow(a: Activity, manual: Boolean) {
        if (!manual && System.currentTimeMillis() - Prefs.updateCheckAt(a) < 6L * 3600 * 1000) return
        if (manual) android.widget.Toast.makeText(a, a.getString(R.string.checking), android.widget.Toast.LENGTH_SHORT).show()
        check { info ->
            if (a.isFinishing || a.isDestroyed) return@check
            Prefs.setUpdateCheckAt(a, System.currentTimeMillis())
            val now = installed(a)
            when {
                info == null -> if (manual) toast(a, a.getString(R.string.no_net))
                !newer(info.version, now) -> if (manual) toast(a, a.getString(R.string.up_to_date, now))
                else -> offer(a, info)
            }
        }
    }

    fun offer(a: Activity, info: Info) {
        Dlg.message(a, a.getString(R.string.update_available),
            a.getString(R.string.update_body, info.version),
            a.getString(R.string.open_site), a.getString(R.string.later)) { openSite(a) }
    }

    /** The whole update happens on the site: it shows the newest version and serves the APK. */
    private fun openSite(a: Activity) {
        try {
            a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITE)))
        } catch (e: Exception) {
            toast(a, a.getString(R.string.no_net))
        }
    }

    private fun toast(a: Activity, s: String) =
        android.widget.Toast.makeText(a, s, android.widget.Toast.LENGTH_SHORT).show()
}
