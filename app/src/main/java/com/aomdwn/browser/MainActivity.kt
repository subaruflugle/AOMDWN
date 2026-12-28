package com.aomdwn.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var container: FrameLayout
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var tabBadge: TextView
    private lateinit var shield: TextView
    private lateinit var fab: ImageView
    private lateinit var incognitoBar: TextView

    private val tabs = ArrayList<Tab>()
    private var current = 0
    private lateinit var db: HistoryDb
    private var media: List<MediaItem> = emptyList()

    inner class Tab(var url: String = "about:blank", var incognito: Boolean = false) {
        lateinit var web: WebView
        var title: String = ""
    }

    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = HistoryDb(this)
        window.statusBarColor = Pal.bg(this)
        window.navigationBarColor = Pal.bg(this)
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = !Pal.night(this)
        AdBlocker.load(this)
        CookieManager.getInstance().setAcceptCookie(Prefs.cookies(this))
        buildUi()
        newTab(null, false)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val data = i?.data?.toString()
        val text = i?.getStringExtra(Intent.EXTRA_TEXT)
        when {
            data != null -> open(data)
            text != null -> open(text)
        }
    }

    // ---------------- UI ----------------
    private fun buildUi() {
        root = FrameLayout(this)
        root.setBackgroundColor(Pal.bg(this))

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        root.addView(column, FrameLayout.LayoutParams(-1, -1))

        // top bar
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(6), dp(6), dp(6), dp(4))
        bar.setBackgroundColor(Pal.bg(this))

        bar.addView(iconButton(R.drawable.ic_back) { goBack() })
        bar.addView(iconButton(R.drawable.ic_forward) { goForward() })

        val urlWrap = LinearLayout(this)
        urlWrap.orientation = LinearLayout.HORIZONTAL
        urlWrap.gravity = Gravity.CENTER_VERTICAL
        urlWrap.setBackgroundColor(Pal.surface(this))
        val lp = LinearLayout.LayoutParams(0, dp(40), 1f)
        lp.setMargins(dp(6), 0, dp(6), 0)
        urlWrap.layoutParams = lp

        shield = TextView(this)
        shield.text = "0"
        shield.setTextColor(Pal.accent(this))
        shield.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        shield.setPadding(dp(10), 0, dp(4), 0)
        urlWrap.addView(shield)

        address = EditText(this)
        address.hint = getString(R.string.search_hint)
        address.setTextColor(Pal.text(this))
        address.setHintTextColor(Pal.muted(this))
        address.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        address.background = null
        address.isSingleLine = true
        address.inputType = InputType.TYPE_TEXT_VARIATION_URI
        address.imeOptions = EditorInfo.IME_ACTION_GO
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { open(address.text.toString()); true } else false
        }
        urlWrap.addView(address, LinearLayout.LayoutParams(0, -1, 1f))
        bar.addView(urlWrap)

        tabBadge = TextView(this)
        tabBadge.text = "1"
        tabBadge.setTextColor(Pal.text(this))
        tabBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        tabBadge.setPadding(dp(8), dp(4), dp(8), dp(4))
        tabBadge.setOnClickListener { showTabs() }
        bar.addView(tabBadge)

        bar.addView(iconButton(R.drawable.ic_menu) { showMenu(it) })
        column.addView(bar)

        incognitoBar = TextView(this)
        incognitoBar.text = getString(R.string.incognito_on)
        val incBg = GradientDrawable()
        incBg.setColor(Pal.surface(this))
        incBg.setStroke(dp(1), Pal.text(this), dp(6).toFloat(), dp(4).toFloat())
        incBg.cornerRadius = dp(8).toFloat()
        incognitoBar.background = incBg
        incognitoBar.setTextColor(Pal.text(this))
        incognitoBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        incognitoBar.setPadding(dp(14), dp(6), dp(14), dp(6))
        incognitoBar.visibility = View.GONE
        val incLp = LinearLayout.LayoutParams(-1, -2)
        incLp.setMargins(dp(10), dp(2), dp(10), dp(4))
        column.addView(incognitoBar, incLp)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.progressTintList = android.content.res.ColorStateList.valueOf(Pal.accent(this))
        progress.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Pal.line(this))
        progress.max = 100
        progress.visibility = View.GONE
        column.addView(progress, LinearLayout.LayoutParams(-1, dp(2)))

        container = FrameLayout(this)
        column.addView(container, LinearLayout.LayoutParams(-1, 0, 1f))

        fab = ImageView(this)
        fab.setImageResource(R.drawable.ic_download)
        val fabBg = GradientDrawable()
        fabBg.shape = GradientDrawable.OVAL
        fabBg.setColor(Color.parseColor("#000000"))
        fabBg.setStroke(dp(2), Pal.accent(this))
        fab.background = fabBg
        fab.setColorFilter(Color.parseColor("#FFFFFF"))
        fab.setPadding(dp(15), dp(15), dp(15), dp(15))
        fab.visibility = View.GONE
        fab.setOnClickListener { showMediaSheet() }
        val fabLp = FrameLayout.LayoutParams(dp(58), dp(58))
        fabLp.gravity = Gravity.BOTTOM or Gravity.END
        fabLp.setMargins(0, 0, dp(16), dp(24))
        root.addView(fab, fabLp)

        setContentView(root)
    }

    private fun iconButton(res: Int, onClick: (View) -> Unit): ImageButton {
        val b = ImageButton(this)
        b.setImageResource(res)
        b.background = null
        b.setColorFilter(Pal.text(this))
        b.setPadding(dp(8), dp(8), dp(8), dp(8))
        b.layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
        b.setOnClickListener { onClick(it) }
        return b
    }

    // ---------------- tabs ----------------
    @SuppressLint("SetJavaScriptEnabled")
    private fun newTab(url: String?, incognito: Boolean) {
        val tab = Tab(url ?: "about:blank", incognito)
        val web = WebView(this)
        tab.web = web
        val s: WebSettings = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.textZoom = Prefs.font(this)
        s.userAgentString = s.userAgentString + " AOMDWN/1.0"
        web.setBackgroundColor(if (incognito) Pal.surface(this) else Pal.bg(this))
        web.addJavascriptInterface(Bridge(), "AOMDWN")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (Prefs.adblock(this@MainActivity) && AdBlocker.shouldBlock(request.url.toString())) {
                    runOnUiThread { shield.text = AdBlocker.count().toString() }
                    return WebResourceResponse("text/plain", "utf-8", null)
                }
                return null
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (!tab.incognito) db.add(view.title ?: url, url)
                view.evaluateJavascript(MediaSniffer.JS, null)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url.toString()
                if (!u.startsWith("http")) {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                    return true
                }
                return false
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                if (newProgress == 100) view.evaluateJavascript(MediaSniffer.JS, null)
            }
            override fun onReceivedTitle(view: WebView, title: String?) {
                tab.title = title ?: ""
                if (tabs.getOrNull(current) === tab) address.setText(view.url ?: "")
            }
        }
        tabs.add(tab)
        current = tabs.size - 1
        container.removeAllViews()
        container.addView(web, FrameLayout.LayoutParams(-1, -1))
        if (url != null && url != "about:blank") open(url) else {
            web.loadUrl("about:blank")
            address.setText("")
        }
        refreshChrome()
    }

    private fun tab(): Tab = tabs[current]

    private fun refreshChrome() {
        tabBadge.text = tabs.size.toString()
        incognitoBar.visibility = if (tab().incognito) View.VISIBLE else View.GONE
        val u = tab().web.url ?: ""
        address.setText(if (u == "about:blank") "" else u)
    }

    private fun showTabs() {
        val names = tabs.mapIndexed { i, t ->
            val title = if (t.title.isBlank()) (t.web.url ?: getString(R.string.new_tab)) else t.title
            (if (t.incognito) "◌ " else "") + title
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.tabs) + " (" + tabs.size + ")")
            .setItems(names) { _, which -> switchTab(which) }
            .setPositiveButton(getString(R.string.new_tab)) { _, _ -> newTab(null, false) }
            .setNeutralButton(getString(R.string.incognito)) { _, _ -> newTab(null, true) }
            .setNegativeButton(getString(R.string.close)) { _, _ -> }
            .show()
    }

    private fun switchTab(index: Int) {
        if (index !in tabs.indices) return
        current = index
        container.removeAllViews()
        container.addView(tab().web, FrameLayout.LayoutParams(-1, -1))
        refreshChrome()
        tab().web.evaluateJavascript(MediaSniffer.JS, null)
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val t = tabs.removeAt(index)
        t.web.destroy()
        if (tabs.isEmpty()) newTab(null, false) else {
            current = current.coerceAtMost(tabs.size - 1)
            switchTab(current)
        }
    }

    // ---------------- navigation ----------------
    private fun open(input: String) {
        val q = input.trim()
        if (q.isEmpty()) return
        val url = when {
            q.startsWith("http://") || q.startsWith("https://") -> q
            q.contains(".") && !q.contains(" ") -> "https://$q"
            else -> Prefs.searchUrl(this, q)
        }
        tab().web.loadUrl(url)
        address.setText(url)
        address.clearFocus()
    }

    private fun goBack() { if (tab().web.canGoBack()) tab().web.goBack() }
    private fun goForward() { if (tab().web.canGoForward()) tab().web.goForward() }

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(getString(R.string.new_tab))
        popup.menu.add(getString(R.string.incognito))
        popup.menu.add(getString(R.string.history))
        popup.menu.add(getString(R.string.downloads))
        popup.menu.add(getString(R.string.desktop_site))
        popup.menu.add(getString(R.string.settings))
        popup.menu.add(getString(R.string.close) + " " + getString(R.string.tabs))
        popup.setOnMenuItemClickListener { item ->
            when (item.title.toString()) {
                getString(R.string.new_tab) -> newTab(null, false)
                getString(R.string.incognito) -> newTab(null, true)
                getString(R.string.history) -> startActivity(Intent(this, HistoryActivity::class.java))
                getString(R.string.downloads) -> openDownloads()
                getString(R.string.desktop_site) -> {
                    val s = tab().web.settings
                    s.userAgentString = if (s.userAgentString.contains("Mobile")) {
                        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
                    } else {
                        s.userAgentString.replace(" AOMDWN/1.0", "") + " AOMDWN/1.0"
                    }
                    tab().web.reload()
                }
                getString(R.string.settings) -> startActivity(Intent(this, SettingsActivity::class.java))
                else -> closeTab(current)
            }
            true
        }
        popup.show()
    }

    private fun openDownloads() {
        runCatching { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
            .onFailure { toast(getString(R.string.saved_in)) }
    }

    // ---------------- media ----------------
    inner class Bridge {
        @JavascriptInterface
        fun onMedia(json: String) {
            val list = MediaSniffer.parse(json)
            runOnUiThread {
                media = list
                if (list.isEmpty()) {
                    fab.visibility = View.GONE
                } else {
                    fab.visibility = View.VISIBLE
                    fab.alpha = 1f
                }
            }
        }
    }

    private fun showMediaSheet() {
        if (media.isEmpty()) { toast(getString(R.string.no_media)); return }
        val labels = media.map { m ->
            val kind = when (m.kind) {
                "video" -> "فيديو"
                "audio" -> "صوت"
                "image" -> "صورة"
                else -> "ملف"
            }
            "$kind · " + (m.label.ifBlank { Uri.parse(m.url).lastPathSegment ?: m.url })
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.media_found) + " (" + media.size + ")")
            .setItems(labels) { _, which -> download(media[which]) }
            .setPositiveButton(getString(R.string.download_all)) { _, _ -> media.forEach { download(it) } }
            .setNegativeButton(getString(R.string.close)) { _, _ -> }
            .show()
    }

    private fun download(item: MediaItem) {
        val name = URLUtil.guessFileName(item.url, null, null)
        val sub = Prefs.downloadPath(this).trimStart('/').ifBlank { ".AOMDOWN" }
        val req = DownloadManager.Request(Uri.parse(item.url))
            .setTitle(name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$sub/$name")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        val cookies = CookieManager.getInstance().getCookie(item.url)
        if (!cookies.isNullOrBlank()) req.addRequestHeader("Cookie", cookies)
        val ua = tab().web.settings.userAgentString
        req.addRequestHeader("User-Agent", ua)
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(req)
        toast(getString(R.string.downloads_started) + " → /$sub")
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onBackPressed() {
        if (tab().web.canGoBack()) tab().web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (Prefs.clearOnExit(this)) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            db.clear()
        }
        super.onDestroy()
    }
}
