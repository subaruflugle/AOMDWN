package com.aomdwn.browser

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import android.os.Bundle

/**
 * Settings, laid out like the design: appearance first, then browser / privacy / downloads /
 * general / backup as rounded cards with dividers.
 */
class SettingsActivity : BaseActivity() {
    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }
    private val REQ_EXPORT = 101
    private val REQ_IMPORT = 102
    private val REQ_TREE = 103
    private var pendingExport: String = ""
    private val animViews = ArrayList<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AdBlocker.load(this)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Pal.bg(this))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(6), dp(16), dp(32))
        scroll.addView(col)

        col.addView(header())

        // ---------- المظهر ----------
        sectionLabel(col, getString(R.string.appearance))
        val look = card(col)
        switchRow(look, getString(R.string.dark_mode_row), getString(R.string.dark_mode_row_sub),
            Pal.night(this)) { dark ->
            Prefs.setTheme(this, if (dark) "dark" else "light")
            AomdwnApp.applyTheme(Prefs.theme(this))
            recreate()
        }

        // ---------- المتصفح ----------
        sectionLabel(col, getString(R.string.browser))
        val browser = card(col)

        val fontValue = TextView(this)
        fontValue.text = Prefs.font(this).toString() + "%"
        fontValue.setTextColor(Pal.accent(this))
        fontValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        fontValue.setPadding(dp(8), dp(2), dp(8), dp(2))
        fontValue.background = rounded(withAlpha(Pal.accent(this), 0.14f), dp(6).toFloat(), null, 0)
        val fontRow = plainRow(browser, getString(R.string.font_size), fontValue)
        fontRow.first.setOnClickListener { }
        val seek = SeekBar(this)
        seek.max = 150
        seek.progress = (Prefs.font(this) - 50).coerceIn(0, 150)
        seek.progressTintList = android.content.res.ColorStateList.valueOf(Pal.accent(this))
        seek.thumbTintList = android.content.res.ColorStateList.valueOf(Pal.accent(this))
        seek.setPadding(dp(14), 0, dp(14), 0)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                Prefs.setFont(this@SettingsActivity, 50 + p)
                fontValue.text = (50 + p).toString() + "%"
                Zoom.push(50 + p)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        browser.addView(seek, LinearLayout.LayoutParams(-1, dp(34)))

        val engineValue = valueText(engineName(Prefs.engine(this)))
        plainRow(browser, getString(R.string.search_engine), engineValue).first.setOnClickListener {
            val items = arrayOf("Google", "DuckDuckGo", "Brave Search", "Bing")
            val keys = arrayOf("google", "duckduckgo", "brave", "bing")
            Dlg.list(this, getString(R.string.search_engine), items.toList()) { i ->
                Prefs.setEngine(this, keys[i])
                engineValue.text = items[i]
            }
        }

        switchRow(browser, getString(R.string.reader), null, Prefs.reader(this)) { Prefs.setReader(this, it) }
        switchRow(browser, getString(R.string.dark_sites), null, Prefs.darkSites(this)) { Prefs.setDarkSites(this, it) }
        switchRow(browser, getString(R.string.block_images), null, Prefs.blockImages(this)) { Prefs.setBlockImages(this, it) }
        switchRow(browser, getString(R.string.desktop_site), null, Prefs.desktop(this)) { Prefs.setDesktop(this, it) }

        // ---------- الخصوصية ----------
        sectionLabel(col, getString(R.string.privacy))
        val privacy = card(col)
        switchRow(privacy, getString(R.string.adblock), null, Prefs.adblock(this)) { Prefs.setAdblock(this, it) }
        switchRow(privacy, getString(R.string.strip_tracking), null, Prefs.stripTracking(this)) { Prefs.setStripTracking(this, it) }
        switchRow(privacy, getString(R.string.cookies), null, Prefs.cookies(this)) { Prefs.setCookies(this, it) }
        switchRow(privacy, getString(R.string.block_popups), null, Prefs.blockPopups(this)) { Prefs.setBlockPopups(this, it) }
        switchRow(privacy, getString(R.string.block_redirects), null, Prefs.blockRedirects(this)) { Prefs.setBlockRedirects(this, it) }
        switchRow(privacy, getString(R.string.block_site_notifs), null, Prefs.blockSiteNotifs(this)) { Prefs.setBlockSiteNotifs(this, it) }
        switchRow(privacy, getString(R.string.clear_on_exit), null, Prefs.clearOnExit(this)) { Prefs.setClearOnExit(this, it) }
        switchRow(privacy, getString(R.string.biometric), null, Prefs.biometric(this)) { Prefs.setBiometric(this, it) }

        val adValue = valueText(adblockSubtitle())
        plainRow(privacy, getString(R.string.update_adblock), adValue).first.setOnClickListener {
            adValue.text = "…"
            toast(getString(R.string.adblock_updating))
            AdBlocker.update(this) { ok, n, msg ->
                runOnUiThread {
                    if (ok) toast(getString(R.string.adblock_updated, n))
                    else toast(getString(R.string.adblock_failed, when (msg) {
                        "too_small" -> getString(R.string.adblock_too_small)
                        "save_failed" -> getString(R.string.adblock_save_failed)
                        else -> msg ?: getString(R.string.no_net)
                    }))
                    adValue.text = adblockSubtitle()
                }
            }
        }

        // ---------- التنزيلات ----------
        sectionLabel(col, getString(R.string.downloads))
        val dl = card(col)
        val pathValue = valueText(Prefs.downloadPath(this), mono = true)
        plainRow(dl, getString(R.string.download_path), pathValue).first.setOnClickListener {
            val ed = Dlg.field(this, Prefs.downloadPath(this))
            val pick = Dlg.row(this, getString(R.string.pick_folder), accent = true) {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                startActivityForResult(i, REQ_TREE)
            }
            Dlg.custom(this, getString(R.string.download_path), ed, getString(R.string.add), {
                Prefs.setDownloadPath(this, Prefs.sanitizeFolder(ed.text.toString()))
                recreate()
            }, getString(R.string.close), extra = pick)
        }
        switchRow(dl, getString(R.string.dl_notif), null, Prefs.dlNotif(this)) { Prefs.setDlNotif(this, it) }
        navRow(dl, getString(R.string.downloads)) { startActivity(Intent(this, DownloadsActivity::class.java)) }

        // ---------- عام ----------
        sectionLabel(col, getString(R.string.general))
        val general = card(col)
        val langValue = valueText(currentLang())
        plainRow(general, getString(R.string.language), langValue).first.setOnClickListener {
            val names = arrayOf(getString(R.string.lang_arabic), "English", "Français", "Español", "Türkçe")
            val tags = arrayOf("ar", "en", "fr", "es", "tr")
            Dlg.list(this, getString(R.string.language), names.toList()) { i ->
                Prefs.setLang(this, tags[i])
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[i]))
                recreate()
            }
        }
        val verValue = valueText(Update.installed(this), mono = true)
        plainRow(general, getString(R.string.update_app), verValue).first.setOnClickListener {
            Update.checkNow(this, true)
        }
        navRow(general, getString(R.string.stats)) { startActivity(Intent(this, StatsActivity::class.java)) }
        navRow(general, getString(R.string.history)) { startActivity(Intent(this, HistoryActivity::class.java)) }

        // ---------- نسخة احتياطية ----------
        sectionLabel(col, getString(R.string.backup))
        val backup = card(col)
        navRow(backup, getString(R.string.export_settings)) {
            pendingExport = Backup.exportJson(this)
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            i.putExtra(Intent.EXTRA_TITLE, "aomdwn-backup.json")
            startActivityForResult(i, REQ_EXPORT)
        }
        navRow(backup, getString(R.string.import_settings)) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            startActivityForResult(i, REQ_IMPORT)
        }

        setContentView(scroll)

        // Same entrance as the menu and the dialogs: the cards fade and settle in, one after another.
        if (Dlg.animOn(this)) scroll.post {
            animViews.forEachIndexed { i, v ->
                v.alpha = 0f
                v.translationY = dp(14).toFloat()
                v.scaleX = 0.98f
                v.scaleY = 0.98f
                v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(20L + i * 40L).setDuration(220)
                    .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
            }
        }
    }

    // ---------------- view helpers ----------------

    private fun header(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(10), 0, dp(14))

        val bar = View(this)
        bar.setBackgroundColor(Pal.accent(this))
        row.addView(bar, LinearLayout.LayoutParams(dp(4), dp(20)))
        val t = TextView(this)
        t.text = getString(R.string.settings)
        t.setTextColor(Pal.text(this))
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        val tlp = LinearLayout.LayoutParams(0, -2, 1f)
        tlp.setMargins(dp(9), 0, 0, 0)
        row.addView(t, tlp)

        val back = TextView(this)
        back.text = getString(R.string.back)
        back.setTextColor(Pal.text(this))
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        back.setPadding(dp(12), dp(7), dp(12), dp(7))
        back.background = rounded(Pal.surface(this), dp(10).toFloat(), Pal.line(this), dp(1))
        back.setOnClickListener { finish() }
        row.addView(back)
        return row
    }

    private fun sectionLabel(parent: LinearLayout, text: String) {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Pal.muted(this))
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        t.setPadding(dp(4), dp(16), dp(4), dp(7))
        parent.addView(t)
        animViews.add(t)
    }

    /** Rounded card that holds rows separated by thin dividers. */
    private fun card(parent: LinearLayout): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.background = rounded(Pal.surface(this), dp(20).toFloat(), Pal.line(this), dp(1))
        box.elevation = dp(5).toFloat()
        box.clipToOutline = false
        animViews.add(box)
        val lp = LinearLayout.LayoutParams(-1, -2)
        parent.addView(box, lp)
        return box
    }

    private fun divider(parent: LinearLayout) {
        if (parent.childCount == 0) return
        val d = View(this)
        d.setBackgroundColor(Pal.line(this))
        parent.addView(d, LinearLayout.LayoutParams(-1, dp(1)))
    }

    private fun plainRow(parent: LinearLayout, label: String, value: TextView): Pair<LinearLayout, TextView> {
        divider(parent)
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(14), dp(14), dp(14), dp(14))
        val l = TextView(this)
        l.text = label
        l.setTextColor(Pal.text(this))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(value)
        parent.addView(r)
        return Pair(r, value)
    }

    private fun valueText(text: String, mono: Boolean = false): TextView {
        val v = TextView(this)
        v.text = text
        v.setTextColor(Pal.muted(this))
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        if (mono) v.setTypeface(android.graphics.Typeface.MONOSPACE)
        v.layoutDirection = View.LAYOUT_DIRECTION_LTR
        return v
    }

    private fun navRow(parent: LinearLayout, label: String, onClick: () -> Unit) {
        divider(parent)
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(14), dp(15), dp(14), dp(15))
        val l = TextView(this)
        l.text = label
        l.setTextColor(Pal.text(this))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f))
        val chev = TextView(this)
        chev.text = "‹"
        chev.setTextColor(Pal.muted(this))
        chev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        r.addView(chev)
        r.setOnClickListener { onClick() }
        parent.addView(r)
    }

    private fun switchRow(parent: LinearLayout, label: String, sub: String?, checked: Boolean,
                          onChange: (Boolean) -> Unit) {
        divider(parent)
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(14), dp(12), dp(14), dp(12))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val l = TextView(this)
        l.text = label
        l.setTextColor(Pal.text(this))
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        col.addView(l)
        if (!sub.isNullOrBlank()) {
            val s = TextView(this)
            s.text = sub
            s.setTextColor(Pal.muted(this))
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            s.setPadding(0, dp(2), 0, 0)
            col.addView(s)
        }
        r.addView(col, LinearLayout.LayoutParams(0, -2, 1f))

        val sw = Switch(this)
        sw.isChecked = checked
        sw.thumbTintList = android.content.res.ColorStateList.valueOf(
            if (checked) Pal.accent(this) else Pal.muted(this))
        sw.setOnCheckedChangeListener { _, v ->
            sw.thumbTintList = android.content.res.ColorStateList.valueOf(
                if (v) Pal.accent(this) else Pal.muted(this))
            onChange(v)
        }
        r.addView(sw)
        r.setOnClickListener { sw.isChecked = !sw.isChecked }
        parent.addView(r)
    }

    private fun rounded(fill: Int, radius: Float, stroke: Int?, strokeWidth: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = radius
        if (stroke != null && strokeWidth > 0) g.setStroke(strokeWidth, stroke)
        return g
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha * 255).toInt()
        return android.graphics.Color.argb(a, android.graphics.Color.red(color),
            android.graphics.Color.green(color), android.graphics.Color.blue(color))
    }

    // ---------------- actions ----------------

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == Update.REQ_INSTALL) {
            Update.onInstallResult(this)
            return
        }
        if (resultCode != Activity.RESULT_OK) return
        val uri: android.net.Uri = data?.data ?: return
        if (requestCode == REQ_TREE) {
            try {
                contentResolver.takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (e: Exception) { }
            val docId = try {
                android.provider.DocumentsContract.getTreeDocumentId(uri)
            } catch (e: Exception) { null }
            val last = docId?.substringAfterLast(':')?.substringAfterLast('/')?.trim()
            if (!last.isNullOrBlank()) {
                Prefs.setDownloadPath(this, Prefs.sanitizeFolder(last))
                toast(getString(R.string.download_path) + ": " + Prefs.downloadPath(this))
                recreate()
            }
            return
        }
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
        "duckduckgo" -> "DuckDuckGo"
        "brave" -> "Brave Search"
        "bing" -> "Bing"
        "yahoo" -> "Yahoo"
        else -> "Google"
    }

    private fun adblockSubtitle(): String {
        val n = AdBlocker.totalCount(this)
        val last = Prefs.adblockLastUpdate(this)
        if (last <= 0L) return getString(R.string.hosts_count, n)
        val d = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault())
        return getString(R.string.hosts_count_date, n, d.format(java.util.Date(last)))
    }

    private fun currentLang(): String {
        return when (Prefs.lang(this)) {
            "en" -> "English"
            "fr" -> "Français"
            "es" -> "Español"
            "tr" -> "Türkçe"
            else -> getString(R.string.lang_arabic)
        }
    }
}
