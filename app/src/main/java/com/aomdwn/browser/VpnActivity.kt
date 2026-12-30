package com.aomdwn.browser

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** The country picker: only the countries that have nodes in the saved list are shown. */
class VpnActivity : BaseActivity() {

    private val dp = { v: Int -> Dlg.dp(this, v) }
    private lateinit var statusBox: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var note: TextView
    private var pending = ""
    private val tick = object : Runnable {
        override fun run() {
            paint()
            Handler(Looper.getMainLooper()).postDelayed(this, 800)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Pal.bg(this))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(14), dp(16), dp(28))
        scroll.addView(col)
        col.addView(Ui.header(this, getString(R.string.vpn), getString(R.string.back)) { finish() })

        statusBox = Ui.card(this)
        statusBox.setPadding(dp(16), dp(16), dp(16), dp(16))
        statusBox.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.setMargins(0, 0, 0, dp(10)) }
        col.addView(statusBox)

        val warn = Ui.card(this)
        warn.setPadding(dp(14), dp(12), dp(14), dp(12))
        warn.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.setMargins(0, 0, 0, dp(10)) }
        val wt = Ui.text(this, getString(R.string.vpn_warning), 11f, Pal.muted(this))
        wt.lineSpacingExtra = dp(3).toFloat()
        warn.addView(wt)
        col.addView(warn)

        val tools = Ui.card(this)
        tools.orientation = LinearLayout.HORIZONTAL
        tools.gravity = Gravity.CENTER_VERTICAL
        tools.setPadding(dp(14), dp(12), dp(14), dp(12))
        tools.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.setMargins(0, 0, 0, dp(10)) }
        note = Ui.text(this, "", 11f, Pal.muted(this))
        tools.addView(note, LinearLayout.LayoutParams(0, -2, 1f))
        val refresh = Ui.text(this, getString(R.string.vpn_refresh), 12f, Pal.accent(this), true)
        refresh.setPadding(dp(10), dp(6), dp(10), dp(6))
        refresh.setOnClickListener { doRefresh() }
        tools.addView(refresh)
        col.addView(tools)

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        col.addView(list)

        setContentView(scroll)
        if (Vpn.nodes(this).isEmpty()) doRefresh() else paint()
    }

    override fun onResume() {
        super.onResume()
        Handler(Looper.getMainLooper()).post(tick)
    }

    override fun onPause() {
        super.onPause()
        Handler(Looper.getMainLooper()).removeCallbacks(tick)
    }

    private fun doRefresh() {
        note.text = getString(R.string.vpn_loading)
        Thread {
            val (count, err) = Vpn.refresh(this)
            runOnUiThread {
                if (count == 0) {
                    note.text = getString(R.string.vpn_load_failed, err)
                } else {
                    note.text = getString(R.string.vpn_loaded, Vpn.countries(this).size, count)
                    paint()
                }
            }
        }.start()
    }

    private fun flag(cc: String): String {
        if (cc.length != 2) return "🌐"
        return String(Character.toChars(0x1F1E6 + (cc[0] - 'A'))) +
            String(Character.toChars(0x1F1E6 + (cc[1] - 'A')))
    }

    private fun paint() {
        statusBox.removeAllViews()
        val st = when (Vpn.state) {
            Vpn.CONNECTED -> getString(R.string.vpn_connected)
            Vpn.CONNECTING -> getString(R.string.vpn_connecting)
            Vpn.FAILED -> getString(R.string.vpn_failed)
            else -> getString(R.string.vpn_off)
        }
        val head = Ui.text(this, st, 16f, if (Vpn.state == Vpn.CONNECTED) Pal.accent(this) else Pal.text(this), true)
        statusBox.addView(head)
        val sub = Ui.text(this, Vpn.status, 11.5f, Pal.muted(this))
        sub.setPadding(0, dp(4), 0, 0)
        statusBox.addView(sub)
        if (Vpn.exitIp.isNotBlank()) {
            val line = Ui.text(this, getString(R.string.vpn_exit, Vpn.exitIp, Vpn.name(Vpn.exitLoc)), 12f, Pal.text(this))
            line.setPadding(0, dp(8), 0, 0)
            statusBox.addView(line)
        }
        if (Vpn.state == Vpn.CONNECTED) {
            val off = Ui.text(this, getString(R.string.vpn_disconnect), 12.5f, Pal.accent(this), true)
            off.setPadding(0, dp(12), 0, 0)
            off.setOnClickListener {
                Vpn.stop(this)
                Handler(Looper.getMainLooper()).postDelayed({ paint() }, 400)
            }
            statusBox.addView(off)
        }

        if (list.childCount > 0) return
        val rows = Vpn.countries(this)
        if (rows.isEmpty()) return
        rows.forEach { (cc, n) ->
            val r = Ui.card(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(dp(14), dp(13), dp(14), dp(13))
            r.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.setMargins(0, 0, 0, dp(6)) }
            val f = Ui.text(this, flag(cc), 17f, Pal.text(this))
            r.addView(f)
            val nm = Ui.text(this, Vpn.name(cc) + "  ·  " + cc, 13f, Pal.text(this), cc == Vpn.code)
            nm.setPadding(dp(10), 0, 0, 0)
            r.addView(nm, LinearLayout.LayoutParams(0, -2, 1f))
            val cnt = Ui.text(this, "$n", 11f, Pal.muted(this))
            r.addView(cnt)
            r.setOnClickListener { pick(cc) }
            list.addView(r)
        }
        Ui.enter(this, (0 until list.childCount).map { list.getChildAt(it) })
    }

    private fun pick(cc: String) {
        pending = cc
        val consent = VpnService.prepare(this)
        if (consent != null) startActivityForResult(consent, 7) else go(cc)
    }

    private fun go(cc: String) {
        Vpn.start(this, cc)
        Toast.makeText(this, getString(R.string.vpn_connecting) + " · " + Vpn.name(cc), Toast.LENGTH_SHORT).show()
        Handler(Looper.getMainLooper()).postDelayed({ paint() }, 500)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7) {
            if (resultCode == RESULT_OK && pending.isNotBlank()) go(pending)
            else Toast.makeText(this, getString(R.string.vpn_denied), Toast.LENGTH_SHORT).show()
        }
    }
}
