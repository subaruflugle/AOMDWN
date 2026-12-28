package com.aomdwn.browser

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/**
 * Monochrome palette: white on dark, black on light. No colour accents anywhere.
 */
object Pal {
    fun night(c: Context): Boolean =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun bg(c: Context): Int = if (night(c)) Color.parseColor("#0B0B0C") else Color.parseColor("#FFFFFF")
    fun surface(c: Context): Int = if (night(c)) Color.parseColor("#171718") else Color.parseColor("#F1F1F1")
    fun text(c: Context): Int = if (night(c)) Color.parseColor("#FFFFFF") else Color.parseColor("#0A0A0A")
    fun muted(c: Context): Int = if (night(c)) Color.parseColor("#9A9A9A") else Color.parseColor("#6B6B6B")
    fun line(c: Context): Int = if (night(c)) Color.parseColor("#2C2C2E") else Color.parseColor("#D8D8D8")
    /** Accent follows the mode: red on dark, blue on light (from res/values{,-night}). */
    fun accent(c: Context): Int = androidx.core.content.ContextCompat.getColor(c, R.color.accent)
    fun onAccent(c: Context): Int = Color.parseColor("#FFFFFF")
}
