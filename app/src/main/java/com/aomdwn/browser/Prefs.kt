package com.aomdwn.browser

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val FILE = "aomdwn_prefs"
    private fun sp(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun adblock(c: Context) = sp(c).getBoolean("adblock", true)
    fun setAdblock(c: Context, v: Boolean) = sp(c).edit().putBoolean("adblock", v).apply()

    fun cookies(c: Context) = sp(c).getBoolean("cookies", true)
    fun setCookies(c: Context, v: Boolean) = sp(c).edit().putBoolean("cookies", v).apply()

    fun updateCheckAt(c: Context) = sp(c).getLong("update_check", 0L)
    fun setUpdateCheckAt(c: Context, v: Long) = sp(c).edit().putLong("update_check", v).apply()

    fun font(c: Context) = sp(c).getInt("font", 100)
    fun setFont(c: Context, v: Int) = sp(c).edit().putInt("font", v).apply()

    fun engine(c: Context) = sp(c).getString("engine", "google") ?: "google"
    fun setEngine(c: Context, v: String) = sp(c).edit().putString("engine", v).apply()

    /** Folder name under Download/. DownloadManager mangles a leading dot (".AOMDWN" -> "_.AOMDWN"),
        so the folder is a plain name and any old stored value is cleaned to match. */
    fun downloadPath(c: Context): String = sanitizeFolder(sp(c).getString("dl_path", FOLDER))

    fun sanitizeFolder(raw: String?): String {
        val last = (raw ?: FOLDER).replace("\\", "/").split("/").lastOrNull { it.isNotBlank() } ?: FOLDER
        val clean = last.trim().trimStart('.', '_').trim()
        return clean.ifBlank { FOLDER }
    }

    const val FOLDER = "AOMDWN"
    fun setDownloadPath(c: Context, v: String) = sp(c).edit().putString("dl_path", v).apply()

    fun clearOnExit(c: Context) = sp(c).getBoolean("clear_exit", false)
    fun setClearOnExit(c: Context, v: Boolean) = sp(c).edit().putBoolean("clear_exit", v).apply()

    fun reader(c: Context) = sp(c).getBoolean("reader", false)
    fun setReader(c: Context, v: Boolean) = sp(c).edit().putBoolean("reader", v).apply()

    fun darkSites(c: Context) = sp(c).getBoolean("dark_sites", false)
    fun setDarkSites(c: Context, v: Boolean) = sp(c).edit().putBoolean("dark_sites", v).apply()

    fun blockImages(c: Context) = sp(c).getBoolean("block_images", false)
    fun setBlockImages(c: Context, v: Boolean) = sp(c).edit().putBoolean("block_images", v).apply()

    fun blockPopups(c: Context) = sp(c).getBoolean("block_popups", true)
    fun setBlockPopups(c: Context, v: Boolean) = sp(c).edit().putBoolean("block_popups", v).apply()

    fun blockRedirects(c: Context) = sp(c).getBoolean("block_redirects", true)
    fun setBlockRedirects(c: Context, v: Boolean) = sp(c).edit().putBoolean("block_redirects", v).apply()

    fun blockSiteNotifs(c: Context) = sp(c).getBoolean("block_site_notifs", true)
    fun setBlockSiteNotifs(c: Context, v: Boolean) = sp(c).edit().putBoolean("block_site_notifs", v).apply()

    fun biometric(c: Context) = sp(c).getBoolean("biometric", false)
    fun setBiometric(c: Context, v: Boolean) = sp(c).edit().putBoolean("biometric", v).apply()

    fun desktop(c: Context) = sp(c).getBoolean("desktop", false)
    fun setDesktop(c: Context, v: Boolean) = sp(c).edit().putBoolean("desktop", v).apply()

    fun theme(c: Context) = sp(c).getString("theme", "system") ?: "system"
    fun setTheme(c: Context, v: String) = sp(c).edit().putString("theme", v).apply()

    fun lang(c: Context) = sp(c).getString("lang", "ar") ?: "ar"
    fun setLang(c: Context, v: String) = sp(c).edit().putString("lang", v).apply()

    fun dlNotif(c: Context) = sp(c).getBoolean("dl_notif", true)
    fun setDlNotif(c: Context, v: Boolean) = sp(c).edit().putBoolean("dl_notif", v).apply()

    fun adblockLastUpdate(c: Context) = sp(c).getLong("adblock_last", 0L)
    fun setAdblockLastUpdate(c: Context, v: Long) = sp(c).edit().putLong("adblock_last", v).apply()

    fun stripTracking(c: Context) = sp(c).getBoolean("strip_tracking", true)
    fun setStripTracking(c: Context, v: Boolean) = sp(c).edit().putBoolean("strip_tracking", v).apply()

    fun searchUrl(c: Context, q: String): String = when (engine(c)) {
        "yahoo" -> "https://search.yahoo.com/search?p=" + android.net.Uri.encode(q)
        "duckduckgo" -> "https://duckduckgo.com/?q=" + android.net.Uri.encode(q)
        "bing" -> "https://www.bing.com/search?q=" + android.net.Uri.encode(q)
        "brave" -> "https://search.brave.com/search?q=" + android.net.Uri.encode(q)
        else -> "https://www.google.com/search?q=" + android.net.Uri.encode(q)
    }
}

/** Live font-size changes. Settings pushes every slider move here, so a tab that is already
    open resizes straight away instead of waiting to be closed and opened again. */
object Zoom {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(Int) -> Unit>()
    fun add(l: (Int) -> Unit) { if (!listeners.contains(l)) listeners.add(l) }
    fun remove(l: (Int) -> Unit) { listeners.remove(l) }
    fun push(v: Int) { listeners.forEach { runCatching { it(v) } } }
}
