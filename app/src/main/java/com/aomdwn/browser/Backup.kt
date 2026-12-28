package com.aomdwn.browser

import android.content.Context
import org.json.JSONObject

/** Exports/imports settings as a small JSON file the user picks with the system file picker. */
object Backup {
    private val keys = listOf(
        "adblock", "cookies", "font", "engine", "dl_path", "clear_exit",
        "reader", "dark_sites", "block_images", "block_popups", "block_redirects", "block_site_notifs",
        "biometric", "strip_tracking"
    )

    fun exportJson(c: Context): String {
        val prefs = c.getSharedPreferences("aomdwn_prefs", Context.MODE_PRIVATE)
        val o = JSONObject()
        o.put("app", "AOMDWN")
        o.put("version", 1)
        keys.forEach { k ->
            val v = prefs.all[k]
            if (v != null) o.put(k, v)
        }
        return o.toString(2)
    }

    fun importJson(c: Context, json: String): Int {
        val o = JSONObject(json)
        val prefs = c.getSharedPreferences("aomdwn_prefs", Context.MODE_PRIVATE)
        val e = prefs.edit()
        var n = 0
        keys.forEach { k ->
            if (o.has(k)) {
                when (val v = o.get(k)) {
                    is Boolean -> e.putBoolean(k, v)
                    is Int -> e.putInt(k, v)
                    is String -> e.putString(k, v)
                }
                n++
            }
        }
        e.apply()
        return n
    }
}
