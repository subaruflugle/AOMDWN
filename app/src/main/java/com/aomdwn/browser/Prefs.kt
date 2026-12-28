package com.aomdwn.browser

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val FILE = "aomdwn_prefs"
    private fun sp(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    val Context.p: SharedPreferences get() = sp(this)

    fun adblock(c: Context) = sp(c).getBoolean("adblock", true)
    fun setAdblock(c: Context, v: Boolean) = sp(c).edit().putBoolean("adblock", v).apply()

    fun cookies(c: Context) = sp(c).getBoolean("cookies", true)
    fun setCookies(c: Context, v: Boolean) = sp(c).edit().putBoolean("cookies", v).apply()

    fun font(c: Context) = sp(c).getInt("font", 100)
    fun setFont(c: Context, v: Int) = sp(c).edit().putInt("font", v).apply()

    fun engine(c: Context) = sp(c).getString("engine", "google") ?: "google"
    fun setEngine(c: Context, v: String) = sp(c).edit().putString("engine", v).apply()

    fun downloadPath(c: Context) = sp(c).getString("dl_path", "/.AOMDOWN") ?: "/.AOMDOWN"
    fun setDownloadPath(c: Context, v: String) = sp(c).edit().putString("dl_path", v).apply()

    fun clearOnExit(c: Context) = sp(c).getBoolean("clear_exit", false)
    fun setClearOnExit(c: Context, v: Boolean) = sp(c).edit().putBoolean("clear_exit", v).apply()

    fun searchUrl(c: Context, q: String): String = when (engine(c)) {
        "yahoo" -> "https://search.yahoo.com/search?p=" + android.net.Uri.encode(q)
        "duckduckgo" -> "https://duckduckgo.com/?q=" + android.net.Uri.encode(q)
        "bing" -> "https://www.bing.com/search?q=" + android.net.Uri.encode(q)
        else -> "https://www.google.com/search?q=" + android.net.Uri.encode(q)
    }
}
