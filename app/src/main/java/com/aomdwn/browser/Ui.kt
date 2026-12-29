package com.aomdwn.browser

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The shared look for every screen: the same header, the same floating card, the same entrance.
 * Settings, History, Downloads and Stats all build their sections from these, so the app reads as
 * one design instead of four screens that each grew their own.
 */
object Ui {

    fun dp(c: Context, v: Int): Int = Dlg.dp(c, v)

    fun card(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(c, 20).toFloat()
            setColor(Pal.surface(c))
            setStroke(dp(c, 1), Pal.line(c))
        }
        elevation = dp(c, 5).toFloat()
        clipToOutline = false
    }

    fun header(c: Context, title: String, back: String, onBack: () -> Unit): View {
        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(c, 10), 0, dp(c, 14))

        val bar = View(c)
        bar.setBackgroundColor(Pal.accent(c))
        row.addView(bar, LinearLayout.LayoutParams(dp(c, 4), dp(c, 20)))

        val t = TextView(c)
        t.text = title
        t.setTextColor(Pal.text(c))
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        t.setTypeface(null, Typeface.BOLD)
        val lp = LinearLayout.LayoutParams(0, -2, 1f)
        lp.marginStart = dp(c, 9)
        row.addView(t, lp)

        val b = TextView(c)
        b.text = back
        b.setTextColor(Pal.text(c))
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        b.setPadding(dp(c, 12), dp(c, 7), dp(c, 12), dp(c, 7))
        b.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(c, 10).toFloat()
            setColor(Pal.surface(c))
            setStroke(dp(c, 1), Pal.line(c))
        }
        b.setOnClickListener { onBack() }
        row.addView(b)
        return row
    }

    /** Cards settle in one after another, the same motion the menu and the dialogs use. */
    fun enter(c: Context, views: List<View>, staggerMs: Long = 40L) {
        if (!Dlg.animOn(c)) return
        views.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = dp(c, 14).toFloat()
            v.scaleX = 0.98f
            v.scaleY = 0.98f
            v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(20L + i * staggerMs).setDuration(220)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
        }
    }

    /** One row inside a card, with a hairline above it (skipped for the first row). */
    fun divider(c: Context, parent: LinearLayout) {
        if (parent.childCount == 0) return
        val d = View(c)
        d.setBackgroundColor(Pal.line(c))
        val lp = LinearLayout.LayoutParams(-1, dp(c, 1))
        lp.marginStart = dp(c, 14)
        lp.marginEnd = dp(c, 14)
        parent.addView(d, lp)
    }

    fun text(c: Context, label: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(c).apply {
            text = label
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            if (bold) setTypeface(null, Typeface.BOLD)
        }
}
