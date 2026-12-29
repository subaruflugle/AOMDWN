package com.aomdwn.browser

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Local counters for the statistics screen. Everything stays on the device. */
object Stats {
    private const val FILE = "aomdwn_stats"
    private const val AVG_BLOCKED_BYTES = 42_000L

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun roll(c: Context) {
        val p = sp(c)
        if (p.getString("day", "") != today()) {
            p.edit().putString("day", today()).putLong("blocked_today", 0).putLong("bytes_today", 0).apply()
        }
    }

    fun blocked(c: Context, n: Int) {
        if (n <= 0) return
        roll(c)
        val p = sp(c)
        p.edit()
            .putLong("blocked_total", p.getLong("blocked_total", 0) + n)
            .putLong("blocked_today", p.getLong("blocked_today", 0) + n)
            .apply()
    }

    fun savedBytes(c: Context): Long = sp(c).getLong("blocked_total", 0) * AVG_BLOCKED_BYTES

    fun downloaded(c: Context, bytes: Long) {
        if (bytes <= 0) return
        roll(c)
        val p = sp(c)
        p.edit()
            .putLong("bytes_total", p.getLong("bytes_total", 0) + bytes)
            .putLong("bytes_today", p.getLong("bytes_today", 0) + bytes)
            .apply()
    }

    fun blockedTotal(c: Context) = sp(c).getLong("blocked_total", 0)
    fun blockedToday(c: Context): Long { roll(c); return sp(c).getLong("blocked_today", 0) }
    fun bytesToday(c: Context): Long { roll(c); return sp(c).getLong("bytes_today", 0) }

    /** Arabic units ("398 بايت", "2 ميجا"), so sizes never read as "B 398" in RTL text. */
    fun humanAr(c: Context, bytes: Long): String {
        if (bytes <= 0) return "0 بايت"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        fun n(v: Double): String =
            if (v >= 10 || v == v.toLong().toDouble()) v.toLong().toString()
            else String.format(Locale.US, "%.1f", v)
        return when {
            gb >= 1 -> n(gb) + " جيجا"
            mb >= 1 -> n(mb) + " ميجا"
            kb >= 1 -> n(kb) + " كيلو"
            else -> "$bytes بايت"
        }
    }

    fun human(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.0f MB", bytes / 1048576.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
