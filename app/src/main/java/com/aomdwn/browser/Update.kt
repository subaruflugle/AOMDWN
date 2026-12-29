package com.aomdwn.browser

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The in-app updater. It asks GitHub for the newest release of AOMDWN, compares it with the version
 * that is installed, downloads the APK inside the app with the progress on screen, and hands it to
 * the package installer. Nothing installs silently: the installer screen always appears, and Android
 * asks for "install unknown apps" the first time, which the app requests at that moment.
 */
object Update {
    private const val API = "https://api.github.com/repos/subaruflugle/AOMDWN/releases/latest"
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
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "AOMDWN")
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val o = JSONObject(text)
                val tag = o.optString("tag_name", "")
                var url = ""
                val assets = o.optJSONArray("assets")
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name", "").endsWith(".apk", true)) {
                        url = a.optString("browser_download_url", "")
                        break
                    }
                }
                if (tag.isNotBlank() && url.isNotBlank()) {
                    info = Info(tag.removePrefix("v"), url, o.optString("body", ""))
                }
            } catch (e: Exception) {
                info = null
            }
            val found = info
            main.post { cb(found) }
        }.start()
    }

    /** Downloads the release APK into the app's own folder, reporting 0..100. */
    fun download(c: Context, info: Info, onProgress: (Int) -> Unit, done: (File?) -> Unit) {
        Thread {
            var out: File? = null
            try {
                val dir = c.getExternalFilesDir(null) ?: c.cacheDir
                val f = File(dir, "AOMDWN-" + info.version + ".apk")
                if (f.exists()) f.delete()
                val conn = URL(info.url).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.connectTimeout = 15000
                conn.readTimeout = 20000
                conn.setRequestProperty("User-Agent", "AOMDWN")
                val total = conn.contentLength.toLong()
                conn.inputStream.use { input ->
                    f.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            os.write(buf, 0, n)
                            read += n
                            if (total > 0) {
                                val p = (read * 100 / total).toInt()
                                if (p != last) {
                                    last = p
                                    main.post { onProgress(p) }
                                }
                            }
                        }
                    }
                }
                if (f.length() > 100_000) out = f
            } catch (e: Exception) {
                out = null
            }
            val result = out
            main.post { done(result) }
        }.start()
    }

    fun canInstall(c: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 26) c.packageManager.canRequestPackageInstalls() else true

    /** Android's own "allow this app to install apps" screen, opened at the moment it is needed. */
    fun askInstallPermission(a: Activity, req: Int) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            a.startActivityForResult(
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.packageName)), req)
        } catch (e: Exception) {
        }
    }

    // ------------------------------------------------------------------ the screens

    private var pending: File? = null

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
            a.getString(R.string.download), a.getString(R.string.later)) { start(a, info) }
    }

    /** Downloads with the progress on screen, then hands the file to the installer. */
    fun start(a: Activity, info: Info) {
        val col = android.widget.LinearLayout(a)
        col.orientation = android.widget.LinearLayout.VERTICAL
        val label = android.widget.TextView(a)
        label.text = a.getString(R.string.downloading, 0)
        label.setTextColor(Pal.muted(a))
        label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
        val bar = android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 100
        bar.progressTintList = android.content.res.ColorStateList.valueOf(Pal.accent(a))
        col.addView(label)
        col.addView(bar, android.widget.LinearLayout.LayoutParams(-1, Dlg.dp(a, 10)).also { it.topMargin = Dlg.dp(a, 10) })
        val d = Dlg.custom(a, a.getString(R.string.update_available), col, null, null, null)
        download(a, info, { p ->
            label.text = a.getString(R.string.downloading, p)
            bar.progress = p
        }) { f ->
            d.dismiss()
            if (f == null) {
                toast(a, a.getString(R.string.update_failed))
                return@download
            }
            pending = f
            if (canInstall(a)) install(a, f) else Dlg.message(a, a.getString(R.string.update_available),
                a.getString(R.string.install_permission), a.getString(R.string.allow), a.getString(R.string.later)) {
                askInstallPermission(a, REQ_INSTALL)
            }
        }
    }

    const val REQ_INSTALL = 104

    /** After Android's "install unknown apps" screen: carry on if it was granted. */
    fun onInstallResult(a: Activity) {
        val f = pending ?: return
        if (canInstall(a)) install(a, f) else toast(a, a.getString(R.string.install_permission))
    }

    private fun toast(a: Activity, s: String) =
        android.widget.Toast.makeText(a, s, android.widget.Toast.LENGTH_SHORT).show()

    fun install(c: Context, f: File) {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".fileprovider", f)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }
}
