package com.aomdwn.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.InputType
import android.util.Rational
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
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
import org.json.JSONObject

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
    private var lastBlockedSeen = 0
    private var lastLoadHost: String = ""
    private var lastLoadAt: Long = 0L
    private var isFullscreen = false

    inner class Tab(var url: String = "about:blank", var incognito: Boolean = false) {
        lateinit var web: WebView
        var title: String = ""
    }

    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = HistoryDb(this)
        Downloads.init(this)
        AdBlocker.load(this)
        window.statusBarColor = Pal.bg(this)
        window.navigationBarColor = Pal.bg(this)
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = !Pal.night(this)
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
        shield.setOnClickListener { startActivity(Intent(this, StatsActivity::class.java)) }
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
        s.blockNetworkImage = Prefs.blockImages(this)
        s.textZoom = Prefs.font(this)
        s.userAgentString = s.userAgentString + " AOMDWN/1.0"
        s.setSupportMultipleWindows(false)
        s.javaScriptCanOpenWindowsAutomatically = false
        web.setBackgroundColor(if (incognito) Pal.surface(this) else Pal.bg(this))
        web.addJavascriptInterface(Bridge(), "AOMDWN")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (Prefs.adblock(this@MainActivity) && AdBlocker.shouldBlock(request.url.toString())) {
                    runOnUiThread {
                        val now = AdBlocker.count()
                        if (now != lastBlockedSeen) {
                            Stats.blocked(this@MainActivity, now - lastBlockedSeen)
                            lastBlockedSeen = now
                            shield.text = now.toString()
                        }
                    }
                    return WebResourceResponse("text/plain", "utf-8", null)
                }
                return null
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                lastLoadHost = hostOf(url)
                lastLoadAt = System.currentTimeMillis()
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (!tab.incognito) db.add(view.title ?: url, url)
                if (Prefs.darkSites(this@MainActivity)) view.evaluateJavascript(DarkMode.JS, null)
                view.evaluateJavascript(MediaSniffer.JS, null)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url.toString()
                if (!u.startsWith("http")) {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                    return true
                }
                if (Prefs.blockRedirects(this@MainActivity)) {
                    val newHost = hostOf(u)
                    val quick = System.currentTimeMillis() - lastLoadAt < 1800
                    val crossHost = newHost.isNotEmpty() && lastLoadHost.isNotEmpty() && newHost != lastLoadHost
                    if (!request.hasGesture() && quick && crossHost) {
                        toast("اتمنع تحويل: " + newHost)
                        return true
                    }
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
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                if (Prefs.blockPopups(this@MainActivity)) {
                    toast("اتمنع نافذة منبثقة")
                    return false
                }
                return false
            }
            override fun onPermissionRequest(request: PermissionRequest) {
                if (Prefs.blockSiteNotifs(this@MainActivity)) {
                    request.deny()
                    toast("اتمنع طلب إذن من الموقع")
                } else {
                    request.grant(request.resources)
                }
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

    private fun hostOf(url: String): String = try { Uri.parse(url).host ?: "" } catch (e: Exception) { "" }

    private fun refreshChrome() {
        tabBadge.text = tabs.size.toString()
        incognitoBar.visibility = if (tab().incognito) View.VISIBLE else View.GONE
        val u = tab().web.url ?: ""
        address.setText(if (u == "about:blank") "" else u)
    }

    private fun showTabs() {
        val names = tabs.map { t ->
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
        popup.menu.add(0, 1, 0, getString(R.string.new_tab))
        popup.menu.add(0, 2, 1, getString(R.string.incognito))
        popup.menu.add(0, 3, 2, getString(R.string.reader))
        popup.menu.add(0, 4, 3, getString(R.string.dark_sites))
        popup.menu.add(0, 5, 4, getString(R.string.block_images))
        popup.menu.add(0, 6, 5, getString(R.string.save_pdf))
        popup.menu.add(0, 7, 6, getString(R.string.pip))
        popup.menu.add(0, 8, 7, getString(R.string.fullscreen))
        popup.menu.add(0, 9, 8, getString(R.string.install_site))
        popup.menu.add(0, 10, 9, getString(R.string.downloads))
        popup.menu.add(0, 11, 10, getString(R.string.history))
        popup.menu.add(0, 12, 11, getString(R.string.desktop_site))
        popup.menu.add(0, 13, 12, getString(R.string.settings))
        popup.menu.add(0, 14, 13, getString(R.string.close))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> newTab(null, false)
                2 -> newTab(null, true)
                3 -> toggleReader()
                4 -> { Prefs.setDarkSites(this, !Prefs.darkSites(this)); tab().web.reload() }
                5 -> { Prefs.setBlockImages(this, !Prefs.blockImages(this)); tab().web.settings.blockNetworkImage = Prefs.blockImages(this); tab().web.reload() }
                6 -> savePdf()
                7 -> enterPip()
                8 -> toggleFullscreen()
                9 -> installSite()
                10 -> startActivity(Intent(this, DownloadsActivity::class.java))
                11 -> startActivity(Intent(this, HistoryActivity::class.java))
                12 -> toggleDesktop()
                13 -> startActivity(Intent(this, SettingsActivity::class.java))
                else -> closeTab(current)
            }
            true
        }
        popup.show()
    }

    private fun toggleDesktop() {
        val s = tab().web.settings
        s.userAgentString = if (s.userAgentString.contains("Mobile")) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        } else {
            s.userAgentString.replace(" AOMDWN/1.0", "") + " AOMDWN/1.0"
        }
        tab().web.reload()
    }

    private fun toggleReader() {
        tab().web.evaluateJavascript(Reader.JS, null)
    }

    private fun savePdf() {
        try {
            val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
            val adapter = tab().web.createPrintDocumentAdapter("AOMDWN")
            pm.print("AOMDWN", adapter, PrintAttributes.Builder().build())
            toast("اختار «حفظ كـ PDF» من شاشة الطباعة")
        } catch (e: Exception) {
            toast("مش قادر أفتح الطباعة: " + e.message)
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
            } catch (e: Exception) {
                toast("صورة في صورة مش مدعومة هنا")
            }
        } else toast("محتاج أندرويد 8 أو أحدث")
    }

    private fun toggleFullscreen() {
        val ctrl = if (Build.VERSION.SDK_INT >= 30) window.insetsController else null
        if (!isFullscreen) {
            if (Build.VERSION.SDK_INT >= 30 && ctrl != null) {
                ctrl.hide(WindowInsets.Type.systemBars())
                ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
            }
            isFullscreen = true
        } else {
            if (Build.VERSION.SDK_INT >= 30 && ctrl != null) ctrl.show(WindowInsets.Type.systemBars())
            else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
            isFullscreen = false
        }
    }

    private fun installSite() {
        val url = tab().web.url ?: return
        val host = hostOf(url).ifEmpty { "AOMDWN" }
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                val sm = getSystemService(ShortcutManager::class.java)
                val bmp = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
                val icon = Icon.createWithBitmap(bmp)
                val shortcut = ShortcutInfo.Builder(this, "site_" + host.hashCode())
                    .setShortLabel(host)
                    .setLongLabel(host)
                    .setIcon(icon)
                    .setIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url), this, MainActivity::class.java))
                    .build()
                sm.requestPinShortcut(shortcut, null)
                toast("اطلب تثبيت «" + host + "» على الشاشة")
            } catch (e: Exception) {
                toast("مش قادر أضيف الاختصار")
            }
        } else toast("محتاج أندرويد 8 أو أحدث")
    }

    // ---------------- media ----------------
    inner class Bridge {
        @JavascriptInterface
        fun onMedia(json: String) {
            val list = MediaSniffer.parse(json)
            runOnUiThread {
                media = list
                fab.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
            }
        }

        @JavascriptInterface
        fun onReader(json: String) {
            runCatching {
                val o = JSONObject(json)
                val title = o.optString("title", "")
                val html = o.optString("html", "")
                runOnUiThread {
                    val page = Reader.page(title, html, Pal.night(this@MainActivity), Prefs.font(this@MainActivity))
                    tab().web.loadDataWithBaseURL(tab().web.url, page, "text/html", "utf-8", null)
                }
            }
        }
    }

    private fun showMediaSheet() {
        if (media.isEmpty()) { toast(getString(R.string.no_media)); return }
        val labels = media.map { m ->
            val kind = when (m.kind) {
                "video" -> "فيديو"; "audio" -> "صوت"; "image" -> "صورة"; else -> "ملف"
            }
            val tail = Uri.parse(m.url).lastPathSegment ?: m.url
            "$kind · " + (if (m.label.isBlank()) tail else m.label)
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.media_found) + " (" + media.size + ")")
            .setItems(labels) { _, which -> chooseQuality(media[which]) }
            .setPositiveButton(getString(R.string.download_all)) { _, _ -> media.forEach { downloadDirect(it) } }
            .setNegativeButton(getString(R.string.close)) { _, _ -> }
            .show()
    }

    private fun chooseQuality(item: MediaItem) {
        val isHls = item.url.contains(".m3u8")
        if (!isHls) {
            val opts = arrayOf("الجودة الأصلية", "صوت فقط (M4A)")
            AlertDialog.Builder(this).setTitle(getString(R.string.pick_quality))
                .setItems(opts) { _, i ->
                    if (i == 0) downloadDirect(item) else downloadAudio(item)
                }.show()
            return
        }
        toast("بقرا جودات الفيديو…")
        Thread {
            val variants = runCatching { Downloads.parseMaster(item.url) }.getOrDefault(emptyList())
            runOnUiThread {
                if (variants.isEmpty()) {
                    AlertDialog.Builder(this).setTitle(getString(R.string.pick_quality))
                        .setItems(arrayOf("أفضل جودة متاحة", "صوت فقط")) { _, i ->
                            val kind = if (i == 0) DlKind.HLS else DlKind.AUDIO
                            Downloads.add(item.url, kind, nameFor(item, kind), "auto")
                            toast(getString(R.string.downloads_started))
                        }.show()
                } else {
                    val labels = variants.map { it.second }.toTypedArray()
                    AlertDialog.Builder(this).setTitle(getString(R.string.pick_quality))
                        .setItems(labels) { _, i ->
                            Downloads.add(item.url, DlKind.HLS, nameFor(item, DlKind.HLS), variants[i].second)
                            toast(getString(R.string.downloads_started))
                        }
                        .setNegativeButton("صوت فقط") { _, _ ->
                            Downloads.add(item.url, DlKind.AUDIO, nameFor(item, DlKind.AUDIO), "auto")
                            toast(getString(R.string.downloads_started))
                        }
                        .show()
                }
            }
        }.start()
    }

    private fun nameFor(item: MediaItem, kind: DlKind): String {
        val base = Uri.parse(item.url).lastPathSegment?.substringBefore("?") ?: "media"
        val clean = base.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)
        return when (kind) {
            DlKind.AUDIO -> clean.substringBeforeLast(".") + ".m4a"
            DlKind.HLS -> clean.substringBeforeLast(".") + ".ts"
            else -> clean
        }
    }

    private fun downloadDirect(item: MediaItem) {
        val name = nameFor(item, DlKind.DIRECT)
        Downloads.add(item.url, DlKind.DIRECT, name, "auto")
        toast(getString(R.string.downloads_started))
    }

    private fun downloadAudio(item: MediaItem) {
        val name = nameFor(item, DlKind.AUDIO)
        Downloads.add(item.url, if (item.url.contains(".m3u8")) DlKind.AUDIO else DlKind.AUDIO, name, "auto")
        toast(getString(R.string.downloads_started))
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
