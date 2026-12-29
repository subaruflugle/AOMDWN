package com.aomdwn.browser

import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class StatsActivity : BaseActivity() {
    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Pal.bg(this))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(14), dp(16), dp(24))
        scroll.addView(col)

        val head = TextView(this)
        head.text = getString(R.string.stats)
        head.setTextColor(Pal.text(this))
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        head.setPadding(dp(4), dp(4), dp(4), dp(14))
        col.addView(head)

        big(col, Stats.blockedTotal(this).toString(), getString(R.string.stats_all))
        big(col, Stats.blockedToday(this).toString(), getString(R.string.stats_today))

        row(col, getString(R.string.stats_saved), size(Stats.savedBytes(this)))
        row(col, getString(R.string.stats_data), size(Stats.bytesToday(this)))
        row(col, getString(R.string.stats_queue), Downloads.all().count { it.status == DlStatus.RUNNING || it.status == DlStatus.QUEUED }.toString())

        val note = TextView(this)
        note.text = getString(R.string.stats_note)
        note.setTextColor(Pal.muted(this))
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        note.setPadding(dp(4), dp(18), dp(4), 0)
        col.addView(note)

        setContentView(scroll)
    }

    private fun size(b: Long): String =
        if (Prefs.lang(this) == "ar") Stats.humanAr(this, b) else Stats.human(b)

    private fun big(parent: LinearLayout, value: String, label: String) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setBackgroundColor(Pal.surface(this))
        box.setPadding(dp(16), dp(18), dp(16), dp(18))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, 0, 0, dp(10))
        box.layoutParams = lp
        val v = TextView(this)
        v.text = value
        v.setTextColor(Pal.accent(this))
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        v.gravity = Gravity.START
        val l = TextView(this)
        l.text = label
        l.setTextColor(Pal.muted(this))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        box.addView(v); box.addView(l)
        parent.addView(box)
    }

    private fun row(parent: LinearLayout, label: String, value: String) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setBackgroundColor(Pal.surface(this))
        r.setPadding(dp(14), dp(14), dp(14), dp(14))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, 0, 0, dp(6))
        r.layoutParams = lp
        val l = TextView(this)
        l.text = label
        l.setTextColor(Pal.text(this))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        val v = TextView(this)
        v.text = value
        v.setTextColor(Pal.accent(this))
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        r.addView(v)
        parent.addView(r)
    }
}
