package com.aomdwn.browser

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class SettingsActivity : AppCompatActivity() {
    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#0A0C10"))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(10), dp(14), dp(24))
        scroll.addView(col)

        title(col, getString(R.string.settings))

        title(col, getString(R.string.browser))
        val fontRow = row(col, getString(R.string.font_size), Prefs.font(this).toString() + "%")
        val seek = SeekBar(this)
        seek.max = 60
        seek.progress = Prefs.font(this) - 80
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                Prefs.setFont(this@SettingsActivity, 80 + p)
                fontRow.second.text = (80 + p).toString() + "%"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        col.addView(seek, LinearLayout.LayoutParams(-1, dp(38)))

        switchRow(col, getString(R.string.adblock), Prefs.adblock(this)) { Prefs.setAdblock(this, it) }
        row(col, getString(R.string.search_engine), engineName(Prefs.engine(this))).first.setOnClickListener {
            val items = arrayOf("Google", "Yahoo", "DuckDuckGo", "Bing")
            val keys = arrayOf("google", "yahoo", "duckduckgo", "bing")
            AlertDialog.Builder(this).setTitle(getString(R.string.search_engine))
                .setItems(items) { _, i -> Prefs.setEngine(this, keys[i]); recreate() }.show()
        }

        title(col, getString(R.string.privacy))
        switchRow(col, getString(R.string.cookies), Prefs.cookies(this)) { Prefs.setCookies(this, it) }
        switchRow(col, getString(R.string.clear_on_exit), Prefs.clearOnExit(this)) { Prefs.setClearOnExit(this, it) }

        title(col, getString(R.string.downloads))
        row(col, getString(R.string.download_path), Prefs.downloadPath(this)).first.setOnClickListener {
            val ed = EditText(this)
            ed.setText(Prefs.downloadPath(this))
            AlertDialog.Builder(this).setTitle(getString(R.string.download_path)).setView(ed)
                .setPositiveButton("OK") { _, _ -> Prefs.setDownloadPath(this, ed.text.toString()); recreate() }
                .setNegativeButton(getString(R.string.close), null).show()
        }

        title(col, getString(R.string.general))
        row(col, getString(R.string.language), currentLang()).first.setOnClickListener {
            val names = arrayOf("العربية", "English")
            AlertDialog.Builder(this).setTitle(getString(R.string.language))
                .setItems(names) { _, i ->
                    val tag = if (i == 0) "ar" else "en"
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                }.show()
        }
        row(col, getString(R.string.history), "").first.setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }

        setContentView(scroll)
    }

    private fun engineName(k: String) = when (k) {
        "yahoo" -> "Yahoo"; "duckduckgo" -> "DuckDuckGo"; "bing" -> "Bing"; else -> "Google"
    }

    private fun currentLang(): String {
        val l = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        return when {
            l.startsWith("en") -> "English"
            l.startsWith("ar") -> "العربية"
            else -> "العربية"
        }
    }

    private fun title(parent: LinearLayout, text: String) {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Color.parseColor("#8B95A1"))
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        t.setPadding(dp(6), dp(16), dp(6), dp(6))
        parent.addView(t)
    }

    private fun row(parent: LinearLayout, label: String, value: String): Pair<LinearLayout, TextView> {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setBackgroundColor(Color.parseColor("#161B22"))
        r.setPadding(dp(14), dp(14), dp(14), dp(14))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, dp(2), 0, dp(2))
        r.layoutParams = lp
        val l = TextView(this)
        l.text = label
        l.setTextColor(Color.parseColor("#EDF1F6"))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        val v = TextView(this)
        v.text = value
        v.setTextColor(Color.parseColor("#8B95A1"))
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        r.addView(v)
        parent.addView(r)
        return Pair(r, v)
    }

    private fun switchRow(parent: LinearLayout, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setBackgroundColor(Color.parseColor("#161B22"))
        r.setPadding(dp(14), dp(8), dp(14), dp(8))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, dp(2), 0, dp(2))
        r.layoutParams = lp
        val l = TextView(this)
        l.text = label
        l.setTextColor(Color.parseColor("#EDF1F6"))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        val sw = Switch(this)
        sw.isChecked = checked
        sw.setOnCheckedChangeListener { _, b -> onChange(b) }
        r.addView(sw)
        parent.addView(r)
    }
}
