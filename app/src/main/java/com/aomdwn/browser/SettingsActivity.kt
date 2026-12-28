package com.aomdwn.browser

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class SettingsActivity : BaseActivity() {
    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }
    private val REQ_EXPORT = 101
    private val REQ_IMPORT = 102
    private var pendingExport: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AdBlocker.load(this)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Pal.bg(this))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(10), dp(14), dp(28))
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

        row(col, getString(R.string.search_engine), engineName(Prefs.engine(this))).first.setOnClickListener {
            val items = arrayOf("Google", "Yahoo", "DuckDuckGo", "Bing")
            val keys = arrayOf("google", "yahoo", "duckduckgo", "bing")
            AlertDialog.Builder(this).setTitle(getString(R.string.search_engine))
                .setItems(items) { _, i -> Prefs.setEngine(this, keys[i]); recreate() }.show()
        }
        switchRow(col, getString(R.string.reader), Prefs.reader(this)) { Prefs.setReader(this, it) }
        switchRow(col, getString(R.string.dark_sites), Prefs.darkSites(this)) { Prefs.setDarkSites(this, it) }
        switchRow(col, getString(R.string.block_images), Prefs.blockImages(this)) { Prefs.setBlockImages(this, it) }
        switchRow(col, getString(R.string.strip_tracking), Prefs.stripTracking(this)) { Prefs.setStripTracking(this, it) }

        title(col, getString(R.string.privacy))
        switchRow(col, getString(R.string.adblock), Prefs.adblock(this)) { Prefs.setAdblock(this, it) }
        val adRow = row(col, getString(R.string.update_adblock), adblockSubtitle())
        adRow.first.setOnClickListener {
            adRow.second.text = "…"
            toast(getString(R.string.adblock_updating))
            AdBlocker.update(this) { ok, n, msg ->
                runOnUiThread {
                    if (ok) {
                        toast(getString(R.string.adblock_updated, n))
                    } else {
                        toast(getString(R.string.adblock_failed, when (msg) {
                            "too_small" -> getString(R.string.adblock_too_small)
                            "save_failed" -> getString(R.string.adblock_save_failed)
                            else -> msg ?: getString(R.string.no_net)
                        }))
                    }
                    adRow.second.text = adblockSubtitle()
                }
            }
        }
        switchRow(col, getString(R.string.cookies), Prefs.cookies(this)) { Prefs.setCookies(this, it) }
        switchRow(col, getString(R.string.clear_on_exit), Prefs.clearOnExit(this)) { Prefs.setClearOnExit(this, it) }
        switchRow(col, getString(R.string.biometric), Prefs.biometric(this)) { Prefs.setBiometric(this, it) }
        switchRow(col, getString(R.string.dl_notif), Prefs.dlNotif(this)) { Prefs.setDlNotif(this, it) }
        switchRow(col, getString(R.string.block_popups), Prefs.blockPopups(this)) { Prefs.setBlockPopups(this, it) }
        switchRow(col, getString(R.string.block_redirects), Prefs.blockRedirects(this)) { Prefs.setBlockRedirects(this, it) }
        switchRow(col, getString(R.string.block_site_notifs), Prefs.blockSiteNotifs(this)) { Prefs.setBlockSiteNotifs(this, it) }

        title(col, getString(R.string.downloads))
        row(col, getString(R.string.download_path), Prefs.downloadPath(this)).first.setOnClickListener {
            val ed = EditText(this)
            ed.setText(Prefs.downloadPath(this))
            AlertDialog.Builder(this).setTitle(getString(R.string.download_path)).setView(ed)
                .setPositiveButton("OK") { _, _ -> Prefs.setDownloadPath(this, ed.text.toString()); recreate() }
                .setNegativeButton(getString(R.string.close), null).show()
        }
        row(col, getString(R.string.downloads), "").first.setOnClickListener {
            startActivity(Intent(this, DownloadsActivity::class.java))
        }

        title(col, getString(R.string.general))
        row(col, getString(R.string.language), currentLang()).first.setOnClickListener {
            val names = arrayOf(getString(R.string.lang_arabic), "English", "Français", "Español", "Türkçe")
            val tags = arrayOf("ar", "en", "fr", "es", "tr")
            AlertDialog.Builder(this).setTitle(getString(R.string.language))
                .setItems(names) { _, i ->
                    Prefs.setLang(this, tags[i])
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[i]))
                    recreate()
                }.show()
        }
        row(col, getString(R.string.stats), "").first.setOnClickListener {
            startActivity(Intent(this, StatsActivity::class.java))
        }
        row(col, getString(R.string.history), "").first.setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }

        title(col, getString(R.string.backup))
        row(col, getString(R.string.export_settings), "").first.setOnClickListener {
            pendingExport = Backup.exportJson(this)
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            i.putExtra(Intent.EXTRA_TITLE, "aomdwn-backup.json")
            startActivityForResult(i, REQ_EXPORT)
        }
        row(col, getString(R.string.import_settings), "").first.setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            startActivityForResult(i, REQ_IMPORT)
        }

        setContentView(scroll)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            if (requestCode == REQ_EXPORT) {
                contentResolver.openOutputStream(uri)?.use { it.write(pendingExport.toByteArray()) }
                toast(getString(R.string.exported))
            } else if (requestCode == REQ_IMPORT) {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                val n = Backup.importJson(this, text)
                toast(getString(R.string.imported, n))
                recreate()
            }
        } catch (e: Exception) {
            toast(getString(R.string.error_prefix, e.message ?: ""))
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun engineName(k: String) = when (k) {
        "yahoo" -> "Yahoo"; "duckduckgo" -> "DuckDuckGo"; "bing" -> "Bing"; else -> "Google"
    }

    private fun adblockSubtitle(): String {
        val n = AdBlocker.totalCount(this)
        val last = Prefs.adblockLastUpdate(this)
        if (last <= 0L) return getString(R.string.hosts_count, n)
        val d = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault())
        return getString(R.string.hosts_count_date, n, d.format(java.util.Date(last)))
    }

    private fun currentLang(): String {
        val l = Prefs.lang(this)
        return when {
            l.startsWith("en") -> "English"
            l.startsWith("fr") -> "Français"
            l.startsWith("es") -> "Español"
            l.startsWith("tr") -> "Türkçe"
            else -> getString(R.string.lang_arabic)
        }
    }

    private fun title(parent: LinearLayout, text: String) {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Pal.muted(this))
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        t.setPadding(dp(6), dp(16), dp(6), dp(6))
        parent.addView(t)
    }

    private fun row(parent: LinearLayout, label: String, value: String): Pair<LinearLayout, TextView> {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setBackgroundColor(Pal.surface(this))
        r.setPadding(dp(14), dp(14), dp(14), dp(14))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, dp(2), 0, dp(2))
        r.layoutParams = lp
        val l = TextView(this)
        l.text = label
        l.setTextColor(Pal.text(this))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        val v = TextView(this)
        v.text = value
        v.setTextColor(Pal.muted(this))
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        r.addView(v)
        parent.addView(r)
        return Pair(r, v)
    }

    private fun switchRow(parent: LinearLayout, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setBackgroundColor(Pal.surface(this))
        r.setPadding(dp(14), dp(8), dp(14), dp(8))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, dp(2), 0, dp(2))
        r.layoutParams = lp
        val l = TextView(this)
        l.text = label
        l.setTextColor(Pal.text(this))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        val sw = Switch(this)
        sw.isChecked = checked
        sw.setOnCheckedChangeListener { _, b -> onChange(b) }
        r.addView(sw)
        parent.addView(r)
    }
}
