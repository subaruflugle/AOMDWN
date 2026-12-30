package com.aomdwn.browser

import android.annotation.SuppressLint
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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : BaseActivity() {

    private lateinit var root: FrameLayout
    private lateinit var container: FrameLayout
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var tabBadge: TextView
    private lateinit var bottomBadge: TextView
    private val shieldLabels = ArrayList<TextView>()
    private lateinit var shieldChip: LinearLayout
    private lateinit var fab: ImageView
    private lateinit var incognitoBar: TextView
    private lateinit var barHome: LinearLayout
    private lateinit var barBrowse: LinearLayout

    private val tabs = ArrayList<Tab>()
    private var current = 0
    private lateinit var db: HistoryDb
    private var media: List<MediaItem> = emptyList()
    private var lastBlockedSeen = 0
    private var lastLoadHost: String = ""
    private var lastLoadAt: Long = 0L
    private var isFullscreen = false

    inner class Tab(var url: String = START, var incognito: Boolean = false) {
        lateinit var web: WebView
        var title: String = ""
    }

    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    /** Applies a new font size to every tab that is already open, without a reload. */
    private val onZoom: (Int) -> Unit = { v ->
        runOnUiThread { tabs.forEach { t -> runCatching { t.web.settings.textZoom = v } } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedLang = Prefs.lang(this)
        migrateShortcuts()
        prefetchIcons()
        db = HistoryDb(this)
        Downloads.init(this)
        AdBlocker.load(this)
        maybeAutoUpdateAdblock()
        maybeCheckUpdate()
        DownloadNotifier.clearProgress(this)
        Zoom.add(onZoom)
        window.statusBarColor = Pal.bg(this)
        window.navigationBarColor = Pal.bg(this)
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = !Pal.night(this)
        CookieManager.getInstance().setAcceptCookie(Prefs.cookies(this))
        buildUi()
        newTab(null, false)
        handleIntent(intent)
        if (Prefs.biometric(this)) requireUnlock()
    }

    override fun onPause() {
        // A sheet left open would keep its scrim over the page after the activity comes back.
        closeMediaSheet()
        closeTabsOverlay()
        closeShortcutDialog()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        val zoom = Prefs.font(this)
        tabs.forEach { t -> runCatching { t.web.settings.textZoom = zoom } }
        if (appliedLang != Prefs.lang(this)) recreate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val data = i?.data?.toString()
        val text = i?.getStringExtra(Intent.EXTRA_TEXT)
        when {
            data != null && !data.contains("start.html") -> open(data)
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

        column.addView(buildTopBars())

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
        column.addView(buildBottomBar())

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
        fab.contentDescription = "fab-download"
        fab.setOnClickListener { showMediaSheet() }
        fab.animate().alpha(0f).setDuration(0).start()
        val fabLp = FrameLayout.LayoutParams(dp(58), dp(58))
        fabLp.gravity = Gravity.BOTTOM or Gravity.END
        fabLp.setMargins(0, 0, dp(16), dp(104))
        root.addView(fab, fabLp)

        setContentView(root)
    }

    private fun buildTopBars(): View {
        val host = FrameLayout(this)
        val h = dp(52)

        // home header: app name + blocked chip
        barHome = LinearLayout(this)
        barHome.orientation = LinearLayout.HORIZONTAL
        barHome.gravity = Gravity.CENTER_VERTICAL
        barHome.layoutDirection = View.LAYOUT_DIRECTION_LTR
        barHome.setPadding(dp(14), dp(8), dp(14), dp(8))
        val logo = ImageView(this)
        logo.setImageResource(R.mipmap.ic_launcher)
        barHome.addView(logo, LinearLayout.LayoutParams(dp(26), dp(26)))
        val name = TextView(this)
        name.text = "AOMDWN"
        name.setTextColor(Pal.text(this))
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        name.letterSpacing = 0.2f
        name.setTypeface(null, android.graphics.Typeface.BOLD)
        val nameLp = LinearLayout.LayoutParams(-2, -2)
        nameLp.setMargins(dp(9), 0, 0, 0)
        barHome.addView(name, nameLp)
        val spacer = View(this)
        barHome.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        barHome.addView(shieldChipView())
        host.addView(barHome, FrameLayout.LayoutParams(-1, h))

        // browsing bar: url field + tabs + menu
        barBrowse = LinearLayout(this)
        barBrowse.orientation = LinearLayout.HORIZONTAL
        barBrowse.gravity = Gravity.CENTER_VERTICAL
        barBrowse.layoutDirection = View.LAYOUT_DIRECTION_LTR
        barBrowse.setPadding(dp(10), dp(8), dp(6), dp(8))

        barBrowse.addView(shieldChipView())
        val chipLp = LinearLayout.LayoutParams(-2, -2)
        chipLp.setMargins(0, 0, dp(8), 0)
        barBrowse.getChildAt(barBrowse.childCount - 1).layoutParams = chipLp

        val field = LinearLayout(this)
        field.orientation = LinearLayout.HORIZONTAL
        field.gravity = Gravity.CENTER_VERTICAL
        val fbg = GradientDrawable()
        fbg.cornerRadius = dp(20).toFloat()
        fbg.setColor(Pal.surface(this))
        fbg.setStroke(dp(1), Pal.line(this))
        field.background = fbg
        field.setPadding(dp(10), 0, dp(6), 0)
        field.layoutDirection = View.LAYOUT_DIRECTION_LTR

        val lock = ImageView(this)
        lock.setImageResource(R.drawable.ic_lock)
        lock.setColorFilter(Pal.muted(this))
        field.addView(lock, LinearLayout.LayoutParams(dp(13), dp(13)))

        address = EditText(this)
        address.hint = getString(R.string.search_hint)
        address.setTextColor(Pal.text(this))
        address.setHintTextColor(Pal.muted(this))
        address.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        address.background = null
        address.isSingleLine = true
        address.textDirection = View.TEXT_DIRECTION_LTR
        address.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        address.inputType = InputType.TYPE_TEXT_VARIATION_URI
        address.imeOptions = EditorInfo.IME_ACTION_GO
        address.setPadding(dp(8), 0, dp(8), 0)
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { open(address.text.toString()); true } else false
        }
        field.addView(address, LinearLayout.LayoutParams(0, -1, 1f))
        barBrowse.addView(field, LinearLayout.LayoutParams(0, dp(40), 1f))

        tabBadge = TextView(this)
        tabBadge.setTextColor(Pal.text(this))
        tabBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        tabBadge.setPadding(dp(8), 0, dp(2), 0)
        val tabsIcon = ImageView(this)
        tabsIcon.setImageResource(R.drawable.ic_tabs)
        tabsIcon.setColorFilter(Pal.text(this))
        val tabsBox = LinearLayout(this)
        tabsBox.orientation = LinearLayout.HORIZONTAL
        tabsBox.gravity = Gravity.CENTER_VERTICAL
        tabsBox.addView(tabsIcon, LinearLayout.LayoutParams(dp(19), dp(19)))
        tabsBox.addView(tabBadge)
        tabsBox.setOnClickListener { showTabs() }
        tabsBox.contentDescription = "tabs"
        barBrowse.addView(tabsBox)

        barBrowse.addView(iconButton(R.drawable.ic_refresh) { reloadPage() }.apply { contentDescription = "reload" })
        barBrowse.addView(iconButton(R.drawable.ic_menu) { showMenu(it) }.apply { contentDescription = "menu" })
        host.addView(barBrowse, FrameLayout.LayoutParams(-1, h))
        return host
    }

    private fun shieldChipView(): View {
        shieldChip = LinearLayout(this)
        shieldChip.orientation = LinearLayout.HORIZONTAL
        shieldChip.gravity = Gravity.CENTER_VERTICAL
        val bg = GradientDrawable()
        bg.cornerRadius = dp(14).toFloat()
        bg.setColor(withAlpha(Pal.accent(this), 0.14f))
        bg.setStroke(dp(1), withAlpha(Pal.accent(this), 0.45f))
        shieldChip.background = bg
        shieldChip.setPadding(dp(10), dp(5), dp(10), dp(5))
        val label = TextView(this)
        label.text = getString(R.string.blocked_chip)
        label.setTextColor(Pal.accent(this))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        val count = TextView(this)
        count.text = "0"
        count.setTextColor(Pal.accent(this))
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        count.setPadding(dp(4), 0, dp(4), 0)
        shieldLabels.add(count)
        val sh = ImageView(this)
        sh.setImageResource(R.drawable.ic_shield)
        sh.setColorFilter(Pal.accent(this))
        shieldChip.addView(label)
        shieldChip.addView(count)
        shieldChip.addView(sh, LinearLayout.LayoutParams(dp(13), dp(13)))
        shieldChip.setOnClickListener { startActivity(Intent(this, StatsActivity::class.java)) }
        return shieldChip
    }

    private fun buildBottomBar(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(Pal.bg(this))
        bar.setPadding(dp(4), dp(6), dp(4), dp(8))
        // Order is set explicitly from the chosen language, so it never depends on how the
        // platform mirrors a ViewGroup. Bar itself stays LTR: what you add is what you see.
        val rtl = Prefs.lang(this) == "ar"
        bar.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val backBtn = navButton(R.drawable.ic_back) { goBack() }
        val fwdBtn = navButton(R.drawable.ic_forward) { goForward() }
        // ic_back points left and ic_forward points right: flip both in Arabic so
        // back points right (→) and forward points left (←), like Chrome Arabic.
        if (rtl) { backBtn.scaleX = -1f; fwdBtn.scaleX = -1f }
        val homeBtn = navButton(R.drawable.ic_home) { goHome() }

        val tabsBox = FrameLayout(this)
        val tabsIcon = ImageView(this)
        tabsIcon.setImageResource(R.drawable.ic_tabs)
        tabsIcon.setColorFilter(Pal.text(this))
        tabsBox.addView(tabsIcon, FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER))
        bottomBadge = TextView(this)
        bottomBadge.setTextColor(Pal.text(this))
        bottomBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
        bottomBadge.gravity = Gravity.CENTER
        val bbg = GradientDrawable()
        bbg.shape = GradientDrawable.OVAL
        bbg.setColor(Pal.bg(this))
        bottomBadge.background = bbg
        val badgeLp = FrameLayout.LayoutParams(dp(15), dp(15))
        badgeLp.gravity = Gravity.TOP or Gravity.END
        tabsBox.addView(bottomBadge, badgeLp)
        tabsBox.setOnClickListener { showTabs() }
        tabsBox.contentDescription = "tabs"
        val menuBtn = navButton(R.drawable.ic_menu) { showMenu(it) }
        menuBtn.contentDescription = "menu"

        val order: List<View> = if (rtl) listOf(menuBtn, tabsBox, homeBtn, fwdBtn, backBtn)
                    else listOf(backBtn, fwdBtn, homeBtn, tabsBox, menuBtn)
        order.forEach { bar.addView(it, LinearLayout.LayoutParams(0, dp(44), 1f)) }
        return bar
    }

    private fun navButton(res: Int, onClick: (View) -> Unit): ImageButton {
        val b = ImageButton(this)
        b.setImageResource(res)
        b.background = null
        b.setColorFilter(Pal.text(this))
        b.setPadding(dp(10), dp(10), dp(10), dp(10))
        b.setOnClickListener { onClick(it) }
        return b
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

    private fun maybeCheckUpdate() {
        Update.checkNow(this, false)
    }

    private fun maybeAutoUpdateAdblock() {
        val age = System.currentTimeMillis() - Prefs.adblockLastUpdate(this)
        if (age < 7L * 24 * 3600 * 1000) return
        AdBlocker.update(this) { _, _, _ -> }
    }

    /** Asked the first time a download starts, never on launch. */
    private fun maybeAskNotif() {
        if (notifAsked) return
        notifAsked = true
        if (android.os.Build.VERSION.SDK_INT < 33) return
        runCatching {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 71)
            }
        }
    }

    private fun requireUnlock() {
        try {
            val prompt = androidx.biometric.BiometricPrompt(
                this,
                androidx.core.content.ContextCompat.getMainExecutor(this),
                object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode == androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == androidx.biometric.BiometricPrompt.ERROR_CANCELED) {
                            finish()
                        }
                    }
                }
            )
            val info = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                .setTitle("AOMDWN")
                .setSubtitle(getString(R.string.unlock_sub))
                .setNegativeButtonText(getString(R.string.close))
                .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
            prompt.authenticate(info)
        } catch (e: Exception) {
            // no biometric hardware: let the user in
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha * 255).toInt()
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    // ---------------- tabs ----------------
    private fun isHome(t: Tab): Boolean = (t.web.url ?: "").contains("start.html") || t.url == START

    @SuppressLint("SetJavaScriptEnabled")
    private fun newTab(url: String?, incognito: Boolean) {
        val tab = Tab(url ?: START, incognito)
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
        web.setBackgroundColor(Pal.bg(this))
        Downloads.defaultUa = s.userAgentString
        web.setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            if (url.startsWith("http")) {
                maybeAskNotif()
                val name = fileNameFor(url, contentDisposition, mimeType)
                Downloads.add(url, DlKind.DIRECT, name, "auto", tab.url)
                toast(getString(R.string.downloads_started) + " · " + name)
            }
        }
        web.addJavascriptInterface(Bridge(web), "AOMDWN")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (Prefs.adblock(this@MainActivity) && AdBlocker.shouldBlock(request.url.toString())) {
                    runOnUiThread {
                        val now = AdBlocker.count()
                        if (now != lastBlockedSeen) {
                            Stats.blocked(this@MainActivity, now - lastBlockedSeen)
                            lastBlockedSeen = now
                            updateBlocked()
                        }
                    }
                    return WebResourceResponse("text/plain", "utf-8", null)
                }
                return null
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                // The previous page's finds belong to the previous page: start clean, so the
                // floating button is gone until this page proves it has something to download.
                if (view === tab().web) {
                    media = emptyList()
                    fabWanted = false
                    fab.alpha = 0f
                    syncFab()
                }
                lastLoadHost = hostOf(url)
                lastLoadAt = System.currentTimeMillis()
                maybeHeadDownload(view, url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                // A page that finishes loading takes the size set right now, so a tab opened after
                // the slider moved is never left at the old size.
                runCatching { view.settings.textZoom = Prefs.font(this@MainActivity) }
                tab.url = url
                if (!tab.incognito && !url.contains("start.html")) db.add(view.title ?: url, url)
                if (Prefs.darkSites(this@MainActivity) && !url.contains("start.html")) {
                    view.evaluateJavascript(DarkMode.JS, null)
                }
                view.evaluateJavascript(MediaSniffer.JS, null)
                rescanMedia(view)
                sniffDirectFile(url)
                refreshChrome()
            }

            override fun onLoadResource(view: WebView, url: String) {
                super.onLoadResource(view, url)
                scheduleRescan(view)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url.toString()
                if (!u.startsWith("http")) {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                    return true
                }
                if (looksLikeFile(u) && !u.contains("start.html")) {
                    startFileDownload(u, null, null)
                    return true
                }
                val cleaned = cleanUrl(u)
                if (cleaned != u) {
                    view.loadUrl(cleaned)
                    return true
                }
                if (Prefs.blockRedirects(this@MainActivity)) {
                    val newHost = hostOf(u)
                    val quick = System.currentTimeMillis() - lastLoadAt < 1800
                    val crossHost = newHost.isNotEmpty() && lastLoadHost.isNotEmpty() && newHost != lastLoadHost
                    if (!request.hasGesture() && quick && crossHost) {
                        toast(getString(R.string.redirect_blocked, newHost))
                        return true
                    }
                }
                // Never hand a page navigation to another app (that is how a _blank link ended up
                // in Chrome). POST stays with the WebView so forms keep working.
                if (request.method != null && request.method != "GET") return false
                view.loadUrl(cleaned)
                return true
            }
        }
        web.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            if (!fabWanted) return@setOnScrollChangeListener
            val dy = scrollY - oldScrollY
            if (dy > 6 && fab.alpha > 0.5f) fab.animate().alpha(0f).setDuration(140).start()
            else if (dy < -6 && fab.alpha < 0.5f) fab.animate().alpha(1f).setDuration(140).start()
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
            override fun onReceivedTitle(view: WebView, title: String?) {
                tab.title = title ?: ""
                if (tabs.getOrNull(current) === tab) refreshChrome()
            }
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                if (Prefs.blockPopups(this@MainActivity)) toast(getString(R.string.popup_blocked))
                return false
            }
            override fun onPermissionRequest(request: PermissionRequest) {
                if (Prefs.blockSiteNotifs(this@MainActivity)) {
                    request.deny()
                    toast(getString(R.string.site_perm_blocked))
                } else {
                    request.grant(request.resources)
                }
            }
        }
        tabs.add(tab)
        current = tabs.size - 1
        container.removeAllViews()
        container.addView(web, FrameLayout.LayoutParams(-1, -1))
        if (url != null && url != START) web.loadUrl(url) else web.loadUrl(START)
        refreshChrome()
    }

    private fun tab(): Tab = tabs[current]

    private fun cleanUrl(url: String): String {
        if (!Prefs.stripTracking(this)) return url
        return runCatching {
            val u = Uri.parse(url)
            val junk = listOf("utm_source","utm_medium","utm_campaign","utm_term","utm_content",
                "fbclid","gclid","yclid","msclkid","mc_eid","igshid","si","ref_src","ref_url")
            val keep = u.queryParameterNames.filter { it !in junk }
            if (keep.size == u.queryParameterNames.size) url
            else {
                val q = keep.joinToString("&") { k -> k + "=" + (u.getQueryParameter(k) ?: "") }
                u.buildUpon().encodedQuery(q.ifEmpty { null }).build().toString()
            }
        }.getOrDefault(url)
    }

    private fun hostOf(url: String): String = try { Uri.parse(url).host ?: "" } catch (e: Exception) { "" }

    private fun refreshChrome() {
        val t = tab()
        tabBadge.text = tabs.size.toString()
        bottomBadge.text = tabs.size.toString()
        incognitoBar.visibility = if (t.incognito) View.VISIBLE else View.GONE
        val home = isHome(t)
        // The start page carries its own header (brand, shield, theme), so the native home bar
        // stays hidden and the page matches the design exactly.
        barHome.visibility = View.GONE
        barBrowse.visibility = if (home) View.GONE else View.VISIBLE
        val u = t.web.url ?: ""
        if (!home) address.setText(if (u == "about:blank") "" else u)
        updateBlocked()
    }

    private fun updateBlocked() {
        val n = AdBlocker.count().toString()
        shieldLabels.forEach { it.text = n }
    }

    // ---------------- tabs screen (design: 2-column card grid) ----------------
    private var tabsOverlay: View? = null
    private var tabFilter = 0 // 0 = normal, 1 = incognito

    private fun showTabs() {
        closeTabsOverlay()
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(Pal.bg(this))
        overlay.isClickable = true

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(8), dp(16), dp(12))
        overlay.addView(col, FrameLayout.LayoutParams(-1, -1))

        col.addView(tabsHeader())
        val scroll = ScrollView(this)
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        grid.setPadding(0, dp(4), 0, dp(8))
        scroll.addView(grid)
        col.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        fillTabGrid(grid)
        col.addView(tabsActions())

        tabsOverlay = overlay
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        if (Dlg.animOn(this)) {
            overlay.alpha = 0f
            col.scaleX = 0.98f
            col.scaleY = 0.98f
            overlay.animate().alpha(1f).setDuration(160).start()
            col.animate().scaleX(1f).scaleY(1f).setDuration(200)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
        }
    }

    private fun closeTabsOverlay() {
        (tabsOverlay?.parent as? android.view.ViewGroup)?.removeView(tabsOverlay)
        tabsOverlay = null
    }

    private fun tabsHeader(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(6), 0, dp(12))

        val filters = LinearLayout(this)
        filters.orientation = LinearLayout.HORIZONTAL
        filters.gravity = Gravity.CENTER_VERTICAL
        val normalCount = tabs.count { !it.incognito }
        val incogCount = tabs.count { it.incognito }

        filters.addView(filterPill(getString(R.string.tabs) + " " + normalCount, tabFilter == 0) { tabFilter = 0; showTabs() })
        val gap = View(this)
        filters.addView(gap, LinearLayout.LayoutParams(dp(8), 1))
        filters.addView(filterPill(getString(R.string.incognito_short) + " " + incogCount, tabFilter == 1) { tabFilter = 1; showTabs() })
        row.addView(filters, LinearLayout.LayoutParams(0, -2, 1f))

        val closeAll = TextView(this)
        closeAll.text = getString(R.string.close_all)
        closeAll.setTextColor(Pal.accent(this))
        closeAll.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        closeAll.setTypeface(null, android.graphics.Typeface.BOLD)
        closeAll.setPadding(dp(8), dp(8), dp(8), dp(8))
        closeAll.setOnClickListener { closeAllTabs() }
        row.addView(closeAll)

        val x = TextView(this)
        x.text = "✕"
        x.gravity = Gravity.CENTER
        x.setTextColor(Pal.text(this))
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        x.background = roundedBg(Pal.surface(this), dp(12).toFloat(), Pal.line(this), dp(1))
        x.setOnClickListener { closeTabsOverlay() }
        val xlp = LinearLayout.LayoutParams(dp(30), dp(30))
        xlp.setMargins(dp(6), 0, 0, 0)
        row.addView(x, xlp)
        return row
    }

    private fun filterPill(text: String, active: Boolean, onClick: () -> Unit): View {
        val t = TextView(this)
        t.text = text
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        t.setPadding(dp(14), dp(7), dp(14), dp(7))
        if (active) {
            t.setTextColor(android.graphics.Color.WHITE)
            t.background = roundedBg(Pal.accent(this), dp(999).toFloat(), null, 0)
        } else {
            t.setTextColor(Pal.muted(this))
            t.background = roundedBg(Pal.surface(this), dp(999).toFloat(), Pal.line(this), dp(1))
        }
        t.setOnClickListener { onClick() }
        return t
    }

    private fun fillTabGrid(grid: LinearLayout) {
        grid.removeAllViews()
        val filtered = tabs.mapIndexed { i, t -> i to t }
            .filter { (_, t) -> (tabFilter == 1) == t.incognito }
        if (filtered.isEmpty()) {
            val empty = TextView(this)
            empty.text = getString(R.string.no_tabs_here)
            empty.setTextColor(Pal.muted(this))
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            empty.gravity = Gravity.CENTER
            empty.setPadding(0, dp(60), 0, 0)
            grid.addView(empty, LinearLayout.LayoutParams(-1, -2))
            return
        }
        var row: LinearLayout? = null
        filtered.forEachIndexed { n, pair ->
            if (n % 2 == 0) {
                val fresh = LinearLayout(this)
                fresh.orientation = LinearLayout.HORIZONTAL
                row = fresh
                val lp = LinearLayout.LayoutParams(-1, -2)
                lp.setMargins(0, 0, 0, dp(14))
                grid.addView(fresh, lp)
            }
            val card = tabCard(pair.first, pair.second)
            val lp = LinearLayout.LayoutParams(0, dp(176), 1f)
            lp.setMargins(if (n % 2 == 0) 0 else dp(7), 0, if (n % 2 == 0) dp(7) else 0, 0)
            row?.addView(card, lp)
            if (n % 2 == 1) row = null
        }
        if (filtered.size % 2 == 1) {
            val filler = View(this)
            val lp = LinearLayout.LayoutParams(0, 1, 1f)
            lp.setMargins(dp(7), 0, 0, 0)
            row?.addView(filler, lp)
        }
    }

    private fun tabCard(index: Int, t: Tab): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.clipToOutline = false
        card.elevation = dp(3).toFloat()
        if (t.incognito) {
            val g = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(if (Pal.night(this)) Color.parseColor("#151517") else Color.parseColor("#FAFAFA"),
                    if (Pal.night(this)) Color.parseColor("#0E0E10") else Color.parseColor("#F1F1F1")))
            g.cornerRadius = dp(20).toFloat()
            g.setStroke(dp(1), Pal.accent(this))
            card.background = g
        } else {
            card.background = roundedBg(Pal.surface(this), dp(20).toFloat(), Pal.line(this), dp(1))
        }
        card.setOnClickListener {
            switchTab(index)
            closeTabsOverlay()
        }

        // header
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(10), dp(8), dp(10), dp(8))

        val badge = TextView(this)
        badge.text = if (t.incognito) "★" else "A"
        badge.gravity = Gravity.CENTER
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
        badge.setTypeface(null, android.graphics.Typeface.BOLD)
        badge.setTextColor(if (t.incognito) Color.parseColor("#D8C7FF") else Pal.accent(this))
        badge.background = roundedBg(
            if (t.incognito) Color.parseColor("#3A2B57") else withAlpha(Pal.accent(this), 0.16f),
            dp(5).toFloat(), null, 0)
        head.addView(badge, LinearLayout.LayoutParams(dp(16), dp(16)))

        val title = TextView(this)
        val label = if (t.title.isBlank()) (if (isHome(t)) getString(R.string.new_tab) else (t.web.url ?: "")) else t.title
        title.text = label
        title.setTextColor(if (t.incognito) Color.parseColor("#EDE7FF") else Pal.text(this))
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        val tlp = LinearLayout.LayoutParams(0, -2, 1f)
        tlp.setMargins(dp(6), 0, dp(6), 0)
        head.addView(title, tlp)

        val x = TextView(this)
        x.text = "✕"
        x.gravity = Gravity.CENTER
        x.setTextColor(Pal.muted(this))
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        x.setOnClickListener {
            closeTab(index)
            if (tabs.isEmpty()) { newTab(null, false) }
            showTabs()
        }
        head.addView(x, LinearLayout.LayoutParams(dp(22), dp(22)))
        card.addView(head, LinearLayout.LayoutParams(-1, -2))

        // body
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.gravity = Gravity.CENTER
        body.setPadding(dp(10), dp(10), dp(10), dp(10))

        val shield = ImageView(this)
        shield.setImageResource(R.drawable.ic_shield)
        shield.setColorFilter(if (t.incognito) Color.parseColor("#D8C7FF") else Pal.accent(this))
        shield.setPadding(dp(9), dp(9), dp(9), dp(9))
        shield.background = roundedBg(
            if (t.incognito) Color.parseColor("#3A2B57") else withAlpha(Pal.accent(this), 0.16f),
            dp(12).toFloat(), null, 0)
        body.addView(shield, LinearLayout.LayoutParams(dp(40), dp(40)))

        val url = TextView(this)
        url.text = if (isHome(t)) "aomdwn://home" else (t.web.url ?: "")
        url.setTextColor(if (t.incognito) Color.parseColor("#C9B8F5") else Pal.muted(this))
        url.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        url.setTypeface(android.graphics.Typeface.MONOSPACE)
        url.maxLines = 1
        url.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        url.gravity = Gravity.CENTER
        url.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val ulp = LinearLayout.LayoutParams(-1, -2)
        ulp.setMargins(0, dp(8), 0, 0)
        body.addView(url, ulp)

        card.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        return card
    }

    private fun tabsActions(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(6), 0, dp(4))

        val add = TextView(this)
        add.text = getString(R.string.new_tab)
        add.gravity = Gravity.CENTER
        add.setTextColor(Color.WHITE)
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        add.setTypeface(null, android.graphics.Typeface.BOLD)
        add.background = roundedBg(Pal.accent(this), dp(16).toFloat(), null, 0)
        add.setOnClickListener {
            newTab(null, false)
            showTabs()
        }

        val incog = TextView(this)
        incog.text = getString(R.string.incognito_browse)
        incog.gravity = Gravity.CENTER
        incog.setTextColor(Color.parseColor("#D8C7FF"))
        incog.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        incog.setTypeface(null, android.graphics.Typeface.BOLD)
        incog.background = roundedBg(Color.parseColor("#1F192C"), dp(16).toFloat(), Color.parseColor("#7C4DFF"), dp(1))
        incog.setOnClickListener {
            newTab(null, true)
            showTabs()
        }

        val lp1 = LinearLayout.LayoutParams(0, dp(46), 1f)
        lp1.setMargins(0, 0, dp(6), 0)
        row.addView(add, lp1)
        val lp2 = LinearLayout.LayoutParams(0, dp(46), 1f)
        lp2.setMargins(dp(6), 0, 0, 0)
        row.addView(incog, lp2)
        return row
    }

    private fun closeAllTabs() {
        val keep = tabs.firstOrNull { it.incognito == (tabFilter == 1) }
        val remove = tabs.filter { it !== keep }
        remove.forEach { t -> t.web.destroy() }
        tabs.removeAll(remove)
        if (tabs.isEmpty()) newTab(null, false)
        val idx = tabs.indexOfFirst { it === keep }
        current = if (idx >= 0) idx else 0
        refreshChrome()
        showTabs()
    }

    private fun roundedBg(fill: Int, radius: Float, stroke: Int?, width: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = radius
        if (stroke != null && width > 0) g.setStroke(width, stroke)
        return g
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
        val url = cleanUrl(when {
            q.startsWith("http://") || q.startsWith("https://") -> q
            q.contains(".") && !q.contains(" ") -> "https://$q"
            else -> Prefs.searchUrl(this, q)
        })
        if (looksLikeFile(url)) {
            startFileDownload(url, null, null)
            address.setText(url)
            address.clearFocus()
            refreshChrome()
            return
        }
        tab().web.loadUrl(url)
        address.setText(url)
        address.clearFocus()
        refreshChrome()
    }

    private fun goHome() {
        tab().web.loadUrl(START)
        address.setText("")
    }

    private fun reloadPage() {
        val w = tab().web
        if (w.url.isNullOrBlank()) { goHome(); return }
        w.reload()
    }

    private fun goBack() { if (tab().web.canGoBack()) tab().web.goBack() }
    private fun goForward() { if (tab().web.canGoForward()) tab().web.goForward() }

    private fun showMenu(anchor: View) {
        val items = listOf(
            getString(R.string.new_tab) to { newTab(null, false) },
            getString(R.string.incognito) to { newTab(null, true) },
            getString(R.string.reader) to { tab().web.evaluateJavascript(Reader.JS, null) },
            getString(R.string.dark_sites) to { Prefs.setDarkSites(this, !Prefs.darkSites(this)); tab().web.reload() },
            getString(R.string.block_images) to {
                Prefs.setBlockImages(this, !Prefs.blockImages(this))
                tab().web.settings.blockNetworkImage = Prefs.blockImages(this)
                tab().web.reload()
            },
            getString(R.string.save_pdf) to { savePdf() },
            getString(R.string.pip) to { enterPip() },
            getString(R.string.fullscreen) to { toggleFullscreen() },
            getString(R.string.install_site) to { installSite() },
            getString(R.string.downloads) to { startActivity(Intent(this, DownloadsActivity::class.java)) },
            getString(R.string.history) to { startActivity(Intent(this, HistoryActivity::class.java)) },
            getString(R.string.desktop_site) to { toggleDesktop() },
            getString(R.string.vpn) to { startActivity(Intent(this, VpnActivity::class.java)) },
            getString(R.string.settings) to { startActivity(Intent(this, SettingsActivity::class.java)) },
            getString(R.string.close) to { closeTab(current) }
        )
        Dlg.menuOverlay(this, root, anchor, items)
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

    private fun savePdf() {
        try {
            val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
            val adapter = tab().web.createPrintDocumentAdapter("AOMDWN")
            pm.print("AOMDWN", adapter, PrintAttributes.Builder().build())
            toast(getString(R.string.pdf_hint))
        } catch (e: Exception) {
            toast(getString(R.string.pdf_failed, e.message ?: ""))
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
            } catch (e: Exception) {
                toast(getString(R.string.pip_unsupported))
            }
        } else toast(getString(R.string.need_android8))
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
        if (url.contains("start.html")) return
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
                toast(getString(R.string.install_shortcut, host))
            } catch (e: Exception) {
                toast(getString(R.string.shortcut_failed))
            }
        } else toast(getString(R.string.need_android8))
    }

    // ---------------- media ----------------
    private var fabWanted = false
    private var appliedLang: String = ""
    private var notifAsked = false

    private fun syncFab() {
        fab.visibility = if (fabWanted) View.VISIBLE else View.GONE
    }

    // ---------------- media bottom sheet (reference layout) ----------------
    private var mediaSheetView: View? = null
    private var mediaFilterKind = "all"
    private val mediaQuality = HashMap<String, String>()
    /** Media links that answered text/html: web pages that only look like files. */
    private val htmlPages = java.util.Collections.synchronizedSet(HashSet<String>())
    /** How many times a size was asked for, per URL, so a rate-limited server is left alone. */
    private val sizeAttempts = java.util.Collections.synchronizedMap(HashMap<String, Int>())
    private val mediaRowViews = HashMap<String, Array<View>>()
    private val mediaTaskIds = HashMap<String, Long>()
    private var mediaButton: TextView? = null
    private val sheetHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var mediaTicker: Runnable? = null

    /** data:/blob: URIs are page-generated bytes, not files: never offer them for download. */
    private fun cleanMedia(): List<MediaItem> =
        media.filter { !it.url.startsWith("data:") && !it.url.startsWith("blob:") && !htmlPages.contains(it.url) }

    private fun showMediaSheet() {
        val items = cleanMedia()
        if (items.isEmpty()) { toast(getString(R.string.no_downloadable)); return }
        mediaFilterKind = "all"
        items.forEach { if (!mediaQuality.containsKey(it.url)) mediaQuality[it.url] = getString(R.string.best_available) }
        buildMediaSheet(items)
    }

    private fun closeMediaSheet() {
        mediaTicker?.let { sheetHandler.removeCallbacks(it) }
        mediaTicker = null
        (mediaSheetView?.parent as? android.view.ViewGroup)?.removeView(mediaSheetView)
        mediaSheetView = null
        mediaButton = null
    }

    private fun kindColor(kind: String): Int = when (kind) {
        "video" -> Pal.accent(this)
        "audio" -> Color.parseColor("#A855F7")
        "image" -> Color.parseColor("#22C55E")
        else -> Color.parseColor("#3B82F6")
    }

    private fun kindIcon(kind: String): Int = when (kind) {
        "video" -> R.drawable.ic_video
        "audio" -> R.drawable.ic_audio
        "image" -> R.drawable.ic_image
        else -> R.drawable.ic_file
    }

    private fun extOf(url: String): String {
        val seg = runCatching { Uri.parse(url).lastPathSegment }.getOrNull() ?: ""
        val e = seg.substringAfterLast('.', "").substringBefore('?')
        return if (e.length in 1..5) e.uppercase() else ""
    }

    private fun buildMediaSheet(items: List<MediaItem>) {
        closeMediaSheet()
        mediaRowViews.clear()

        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(Color.TRANSPARENT)
        overlay.isClickable = true
        overlay.setOnClickListener { closeMediaSheet() }

        val sheet = LinearLayout(this)
        sheet.orientation = LinearLayout.VERTICAL
        sheet.background = roundedBg(Pal.surface(this), dp(20).toFloat(), Pal.line(this), dp(1))
        sheet.elevation = dp(16).toFloat()
        sheet.isClickable = true
        overlay.addView(sheet, FrameLayout.LayoutParams(-1, -2).also { it.gravity = Gravity.BOTTOM })

        val visible = items.filter { mediaFilterKind == "all" || it.kind == mediaFilterKind }

        // ---- header: round download-all, title + subtitle, close ----
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(14), dp(14), dp(14), dp(8))

        val allBtn = TextView(this)
        allBtn.text = "⤓"
        allBtn.gravity = Gravity.CENTER
        allBtn.setTextColor(Color.WHITE)
        allBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        allBtn.background = roundedBg(Pal.accent(this), dp(999).toFloat(), null, 0)
        allBtn.setOnClickListener { startMany(visible) }
        head.addView(allBtn, LinearLayout.LayoutParams(dp(40), dp(40)))

        val titleCol = LinearLayout(this)
        titleCol.orientation = LinearLayout.VERTICAL
        titleCol.setPadding(dp(12), 0, dp(8), 0)
        val title = TextView(this)
        title.text = getString(R.string.media_found)
        title.setTextColor(Pal.text(this))
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        titleCol.addView(title)
        val sub = TextView(this)
        val host = runCatching { tab().web.url }.getOrNull()?.let { Favicons.hostOf(it) } ?: ""
        sub.text = getString(R.string.media_sheet_sub, items.size, host)
        sub.setTextColor(Pal.muted(this))
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        sub.setPadding(0, dp(2), 0, 0)
        titleCol.addView(sub)
        head.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))

        val close = TextView(this)
        close.text = "✕"
        close.gravity = Gravity.CENTER
        close.setTextColor(Pal.muted(this))
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        close.setOnClickListener { closeMediaSheet() }
        head.addView(close, LinearLayout.LayoutParams(dp(28), dp(28)))
        sheet.addView(head)

        // ---- type filter pills ----
        val kinds = items.map { it.kind }.distinct()
        if (kinds.size > 1) {
            val pills = LinearLayout(this)
            pills.orientation = LinearLayout.HORIZONTAL
            pills.setPadding(dp(14), 0, dp(14), dp(10))
            val defs = listOf(
                "all" to getString(R.string.filter_all) + " " + items.size,
                "video" to getString(R.string.kind_video) + " " + items.count { it.kind == "video" },
                "audio" to getString(R.string.kind_audio) + " " + items.count { it.kind == "audio" },
                "image" to getString(R.string.filter_images) + " " + items.count { it.kind == "image" },
                "file" to getString(R.string.filter_files) + " " + items.count { it.kind == "file" }
            )
            defs.forEach { (key, label) ->
                if (key != "all" && items.none { it.kind == key }) return@forEach
                val pill = TextView(this)
                pill.text = label
                pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                pill.setTypeface(null, android.graphics.Typeface.BOLD)
                pill.setPadding(dp(11), dp(6), dp(11), dp(6))
                if (mediaFilterKind == key) {
                    pill.setTextColor(Color.WHITE)
                    pill.background = roundedBg(Pal.accent(this), dp(999).toFloat(), null, 0)
                } else {
                    pill.setTextColor(Pal.muted(this))
                    pill.background = roundedBg(Pal.bg(this), dp(999).toFloat(), Pal.line(this), dp(1))
                }
                pill.setOnClickListener {
                    mediaFilterKind = key
                    buildMediaSheet(items)
                }
                val plp = LinearLayout.LayoutParams(-2, -2)
                plp.setMargins(0, 0, dp(6), 0)
                pills.addView(pill, plp)
            }
            sheet.addView(pills)
        }

        // ---- rows ----
        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(dp(12), 0, dp(12), dp(4))
        scroll.addView(list)

        if (mediaFilterKind == "all" || mediaFilterKind == "image") {
            val imgs = items.filter { it.kind == "image" }
            if (imgs.size >= 3) list.addView(groupRow(imgs, "image"))
        }
        if (mediaFilterKind == "all" || mediaFilterKind == "file") {
            val files = items.filter { it.kind == "file" }
            if (files.size >= 3) list.addView(groupRow(files, "file"))
        }
        visible.forEach { item -> list.addView(mediaRow(item)) }

        val sh = (resources.displayMetrics.heightPixels * 0.55f).toInt()
        sheet.addView(scroll, LinearLayout.LayoutParams(-1, minOf(sh, dp(400))))

        // ---- recent downloads chips ----
        val recent = Downloads.all().filter { it.status == DlStatus.DONE }.take(3)
        if (recent.isNotEmpty()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(14), dp(6), dp(14), dp(2))
            val lbl = TextView(this)
            lbl.text = getString(R.string.recent_downloads)
            lbl.setTextColor(Pal.muted(this))
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            row.addView(lbl)
            recent.forEach { t ->
                val chip = TextView(this)
                chip.text = t.name + " · " + humanSize(t.total)
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                chip.setTextColor(Pal.muted(this))
                chip.maxLines = 1
                chip.ellipsize = android.text.TextUtils.TruncateAt.END
                chip.setPadding(dp(8), dp(4), dp(8), dp(4))
                chip.background = roundedBg(Pal.bg(this), dp(999).toFloat(), Pal.line(this), dp(1))
                val clp = LinearLayout.LayoutParams(-2, -2)
                clp.setMargins(dp(6), 0, 0, 0)
                row.addView(chip, clp)
            }
            sheet.addView(row)
        }

        // ---- bottom bar: primary download-all + folder chip ----
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        bottom.setPadding(dp(14), dp(8), dp(14), dp(14))

        val btn = TextView(this)
        btn.gravity = Gravity.CENTER
        btn.setTextColor(Color.WHITE)
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        btn.setTypeface(null, android.graphics.Typeface.BOLD)
        btn.background = roundedBg(Pal.accent(this), dp(14).toFloat(), null, 0)
        btn.text = getString(R.string.download_n, visible.size)
        btn.setOnClickListener { startMany(visible) }
        bottom.addView(btn, LinearLayout.LayoutParams(0, dp(46), 1f))

        val folder = TextView(this)
        folder.text = Prefs.downloadPath(this)
        folder.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        folder.setTextColor(Pal.muted(this))
        folder.setTypeface(android.graphics.Typeface.MONOSPACE)
        folder.gravity = Gravity.CENTER
        folder.layoutDirection = View.LAYOUT_DIRECTION_LTR
        folder.setPadding(dp(10), dp(6), dp(10), dp(6))
        folder.background = roundedBg(Pal.bg(this), dp(999).toFloat(), Pal.line(this), dp(1))
        folder.setOnClickListener { startActivity(Intent(this, DownloadsActivity::class.java)) }
        val flp = LinearLayout.LayoutParams(-2, -2)
        flp.setMargins(0, 0, dp(8), 0)
        bottom.addView(folder, flp)
        sheet.addView(bottom)
        mediaButton = btn

        mediaSheetView = overlay
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        if (Dlg.animOn(this)) {
            sheet.translationY = dp(70).toFloat()
            sheet.alpha = 0f
            sheet.animate().translationY(0f).alpha(1f).setDuration(240)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
        }
        tickProgress()
    }

    private fun groupRow(group: List<MediaItem>, kind: String): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(10), dp(10), dp(10), dp(10))
        row.background = roundedBg(Pal.bg(this), dp(14).toFloat(), Pal.line(this), dp(1))
        val rlp = LinearLayout.LayoutParams(-1, -2)
        rlp.setMargins(0, 0, 0, dp(8))
        row.layoutParams = rlp

        row.addView(typeIcon(kind), LinearLayout.LayoutParams(dp(44), dp(44)))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(11), 0, dp(11), 0)
        val t = TextView(this)
        t.text = if (kind == "image") getString(R.string.group_images) else getString(R.string.group_files)
        t.setTextColor(Pal.text(this))
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        col.addView(t)
        val total = group.sumOf { if (it.size > 0) it.size else 0L }
        val m = TextView(this)
        val sizeText = if (total > 0) humanSize(total) else getString(R.string.size_unknown)
        m.text = if (kind == "image") getString(R.string.group_images_sub, group.size, sizeText)
                 else getString(R.string.group_files_sub, group.size, sizeText)
        m.setTextColor(Pal.muted(this))
        m.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        m.setPadding(0, dp(2), 0, 0)
        col.addView(m)
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))

        row.addView(circleButton { startMany(group) }, LinearLayout.LayoutParams(dp(40), dp(40)))
        return row
    }

    private fun typeIcon(kind: String): View {
        val box = ImageView(this)
        box.setImageResource(kindIcon(kind))
        box.setColorFilter(Color.WHITE)
        box.setPadding(dp(11), dp(11), dp(11), dp(11))
        box.background = roundedBg(withAlpha(kindColor(kind), 0.9f), dp(12).toFloat(), null, 0)
        return box
    }

    private fun circleButton(onClick: () -> Unit): View {
        val b = TextView(this)
        b.text = "↓"
        b.gravity = Gravity.CENTER
        b.setTextColor(Pal.accent(this))
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        b.background = roundedBg(withAlpha(Pal.accent(this), 0.12f), dp(999).toFloat(),
            withAlpha(Pal.accent(this), 0.5f), dp(1))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun mediaRow(item: MediaItem): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(10), dp(10), dp(10), dp(10))
        row.background = roundedBg(Pal.bg(this), dp(14).toFloat(), Pal.line(this), dp(1))
        val rlp = LinearLayout.LayoutParams(-1, -2)
        rlp.setMargins(0, 0, 0, dp(8))
        row.layoutParams = rlp

        row.addView(typeIcon(item.kind), LinearLayout.LayoutParams(dp(44), dp(44)))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(11), 0, dp(11), 0)

        val title = TextView(this)
        val ext = extOf(item.url)
        title.text = kindLabel(item.kind) + " • " + (ext.ifEmpty { kindLabel(item.kind) })
        title.setTextColor(Pal.text(this))
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        col.addView(title)

        val meta = TextView(this)
        meta.text = sizeLabel(item)
        meta.setTextColor(Pal.muted(this))
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        meta.setPadding(0, dp(2), 0, 0)
        col.addView(meta)

        val fileName = mediaName(item)
        if (fileName.isNotEmpty()) {
            val nm = TextView(this)
            nm.text = fileName
            nm.setTextColor(Pal.muted(this))
            nm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            nm.setTypeface(android.graphics.Typeface.MONOSPACE)
            nm.maxLines = 1
            nm.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            nm.layoutDirection = View.LAYOUT_DIRECTION_LTR
            nm.setPadding(0, dp(1), 0, 0)
            col.addView(nm)
        }

        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 100
        bar.progressTintList = android.content.res.ColorStateList.valueOf(Pal.accent(this))
        bar.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Pal.line(this))
        bar.visibility = View.GONE
        val barLp = LinearLayout.LayoutParams(-1, dp(3))
        barLp.setMargins(0, dp(6), 0, 0)
        col.addView(bar, barLp)

        val pct = TextView(this)
        pct.setTextColor(Pal.accent(this))
        pct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        pct.visibility = View.GONE
        col.addView(pct)

        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))

        val chip = TextView(this)
        chip.visibility = if (item.kind == "video") View.VISIBLE else View.GONE
        chip.text = mediaQuality[item.url] ?: getString(R.string.best_available)
        chip.setTextColor(Pal.text(this))
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        chip.setTypeface(null, android.graphics.Typeface.BOLD)
        chip.setPadding(dp(9), dp(5), dp(9), dp(5))
        chip.background = roundedBg(Pal.surface(this), dp(999).toFloat(), Pal.line(this), dp(1))
        chip.setOnClickListener { pickQuality(item) }
        val clp = LinearLayout.LayoutParams(-2, -2)
        clp.setMargins(0, 0, dp(8), 0)
        row.addView(chip, clp)

        val btn = circleButton { startOne(item) }
        row.addView(btn, LinearLayout.LayoutParams(dp(40), dp(40)))

        val done = TextView(this)
        done.text = "✔"
        done.setTextColor(Color.parseColor("#22C55E"))
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        done.gravity = Gravity.CENTER
        done.visibility = View.GONE
        row.addView(done, LinearLayout.LayoutParams(dp(40), dp(40)))

        // [0]row [1]title [2]meta [3]chip [4]btn [5]bar [6]pct [7]done
        mediaRowViews[item.url] = arrayOf(row, title, meta, chip, btn, bar, pct, done)
        if (item.size <= 0L) fetchMediaSize(item)
        return row
    }

    private fun pickQuality(item: MediaItem) {
        val opts = arrayOf(getString(R.string.best_available), "1080p", "720p", "480p", "360p")
        Dlg.list(this, getString(R.string.pick_quality), opts.toList()) { i ->
            mediaQuality[item.url] = opts[i]
            buildMediaSheet(cleanMedia())
        }
    }

    private fun kindLabel(kind: String): String = when (kind) {
        "video" -> getString(R.string.kind_video)
        "audio" -> getString(R.string.kind_audio)
        "image" -> getString(R.string.kind_image)
        else -> getString(R.string.kind_file)
    }

    /** Sizes read naturally in Arabic ("142 ميجا", "640 كيلو") and never flip inside RTL text. */
    private fun humanSize(bytes: Long): String {
        if (bytes <= 0) return getString(R.string.size_unknown)
        val ar = Prefs.lang(this) == "ar"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1 -> num(gb) + (if (ar) " جيجا" else " GB")
            mb >= 1 -> num(mb) + (if (ar) " ميجا" else " MB")
            else -> num(kb) + (if (ar) " كيلو" else " KB")
        }
    }

    private fun num(v: Double): String =
        if (v >= 10 || v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(java.util.Locale.US, "%.1f", v)

    /** Arabic avoids the percent sign entirely ("67 من 100"), so it can never render as "%67". */
    private fun pctText(p: Int): String =
        if (Prefs.lang(this) == "ar") "$p من 100" else "$p%"

    private fun sizeLabel(item: MediaItem): String =
        if (item.size > 0) humanSize(item.size) else getString(R.string.size_unknown)

    /**
     * Turns a page-relative URL ("images/a.jpg", "/files/x.mp4", "//host/x.jpg") into an absolute
     * one against the current page. Without this a relative media URL cannot be fetched or downloaded.
     */
    private fun resolveUrl(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return t
        if (t.startsWith("data:") || t.startsWith("blob:")) return t
        if (t.startsWith("http://") || t.startsWith("https://")) return t
        if (t.startsWith("//")) return "https:" + t
        if (t.startsWith("file:") || t.startsWith("content:") || t.startsWith("about:")) return t
        val base = runCatching { tab().web.url }.getOrNull() ?: ""
        if (base.isEmpty()) return t
        return runCatching { java.net.URI(base).resolve(t).toString() }.getOrDefault(t)
    }

    /** "file:clip.mp4", "content://x/clip.mp4", "blob:…" -> "clip.mp4". */
    private fun stripScheme(name: String): String {
        var n = name.trim()
        n = n.replace(Regex("^(file|content|blob|data|android_asset|android_res|asset):", RegexOption.IGNORE_CASE), "")
        n = n.trimStart('/')
        if (n.contains("://")) n = n.substringAfterLast('/')
        return n
    }

    /** Real file name from the last path segment (URL-decoded), or "" when there is none. */
    private fun mediaName(item: MediaItem): String {
        val seg = runCatching { Uri.parse(item.url).lastPathSegment }.getOrNull() ?: ""
        val decoded = stripScheme(runCatching { java.net.URLDecoder.decode(seg, "UTF-8") }.getOrDefault(seg)
            .substringBefore('?').trim())
        return if (decoded.isNotEmpty() && decoded.contains('.') && !decoded.startsWith("data")) decoded.take(70) else ""
    }

    /** Content-Length via HEAD, so the row can show a real size. */
    private fun fetchMediaSize(item: MediaItem) {
        val target = resolveUrl(item.url)
        android.util.Log.i("AOMDL", "size-start raw=${item.url} target=$target")
        if (!target.startsWith("http")) { android.util.Log.i("AOMDL", "size-skip target=$target"); return }
        val tries = sizeAttempts[item.url] ?: 0
        if (tries >= 2) { android.util.Log.i("AOMDL", "size-skip-tried raw=${item.url}"); return }
        sizeAttempts[item.url] = tries + 1
        Thread {
            val pageUrl = runCatching { tab().web.url }.getOrNull()
            // HEAD does not follow redirects on HttpURLConnection, so follow them here: a wiki
            // Special:FilePath link answers 302 and its first response carries no length.
            fun open(method: String, start: String): java.net.HttpURLConnection? {
                var url = start
                var hops = 0
                while (hops < 5) {
                    val c = runCatching {
                        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                        conn.requestMethod = method
                        conn.instanceFollowRedirects = false
                        conn.connectTimeout = 7000
                        conn.readTimeout = 7000
                        conn.setRequestProperty("User-Agent", Downloads.defaultUa ?: "Mozilla/5.0 (Linux; Android 13)")
                        conn.setRequestProperty("Accept", "*/*")
                        if (!pageUrl.isNullOrBlank()) conn.setRequestProperty("Referer", pageUrl)
                        android.webkit.CookieManager.getInstance().getCookie(url)?.let { conn.setRequestProperty("Cookie", it) }
                        conn
                    }.getOrNull() ?: return null
                    val code = runCatching { c.responseCode }.getOrDefault(0)
                    if (code in 300..399) {
                        val loc = runCatching { c.getHeaderField("Location") }.getOrNull()
                        c.disconnect()
                        if (loc.isNullOrBlank()) return null
                        url = runCatching { java.net.URI(url).resolve(loc).toString() }.getOrDefault(loc)
                        android.util.Log.i("AOMDL", "size-redirect code=$code to=$url")
                        hops++
                        continue
                    }
                    return c
                }
                return null
            }

            var len = -1L
            var isPage = false
            // 1) HEAD, with one retry when the server asks us to slow down.
            for (attempt in 0..1) {
                var retry = false
                runCatching {
                    val c = open("HEAD", target)
                    if (c == null) { android.util.Log.i("AOMDL", "size-head-openfail url=$target"); return@runCatching }
                    val ct = c.contentType ?: ""
                    val code = c.responseCode
                    android.util.Log.i("AOMDL", "size-head code=$code len=${c.contentLengthLong} ct=$ct url=$target")
                    // Only a 2xx text/html answer means "this link is a page". A 429/403/5xx error page
                    // is also HTML but the link may be a perfectly good file, so leave its size unknown.
                    if (ct.startsWith("text/html") && code in 200..299) isPage = true
                    if (code in 200..299) len = c.contentLengthLong
                    if ((code == 429 || code == 503) && attempt == 0) retry = true
                    c.disconnect()
                }
                if (!retry) break
                android.util.Log.i("AOMDL", "size-retry code=429 url=$target")
                Thread.sleep(400)
            }
            if (len <= 0 && !isPage) android.util.Log.i("AOMDL", "size-giveup url=$target")
            // 2) some servers refuse HEAD: ask for one byte and read Content-Range
            if (len <= 0 && !isPage) {
                runCatching {
                    val c = open("GET", target) ?: return@runCatching
                    c.setRequestProperty("Range", "bytes=0-0")
                    val ct = c.contentType ?: ""
                    android.util.Log.i("AOMDL", "size-range code=${c.responseCode} len=${c.contentLengthLong} ct=$ct cr=${c.getHeaderField("Content-Range")} url=$target")
                    if (ct.startsWith("text/html") && c.responseCode in 200..299) isPage = true
                    if (c.responseCode in 200..299) {
                        val cr = c.getHeaderField("Content-Range")
                        val total = cr?.substringAfterLast('/')?.trim()?.toLongOrNull()
                        len = total ?: c.contentLengthLong
                    }
                    c.disconnect()
                }
            }
            android.util.Log.i("AOMDL", "size-final raw=${item.url} len=$len page=$isPage")
            if (isPage) {
                // The link is a web page that happens to end with a media extension. It is not a
                // file: drop it from the sheet instead of offering a download that saves HTML.
                htmlPages.add(item.url)
                runOnUiThread {
                    if (mediaSheetView != null) buildMediaSheet(cleanMedia())
                }
                return@Thread
            }
            if (len > 0) runOnUiThread {
                val tv = mediaRowViews[item.url]?.get(2) as? TextView
                android.util.Log.i("AOMDL", "size-ui raw=${item.url} view=${tv != null}")
                tv?.text = humanSize(len)
            }
        }.start()
    }

    private fun startOne(item: MediaItem) = startMany(listOf(item))

    private fun startMany(items: List<MediaItem>) {
        if (items.isEmpty()) return
        maybeAskNotif()
        if (items.size == 1 && items[0].url.contains(".m3u8") &&
            (mediaQuality[items[0].url] ?: getString(R.string.best_available)) == getString(R.string.best_available)) {
            closeMediaSheet()
            chooseQuality(items[0])
            return
        }
        items.forEach { item ->
            val q = mediaQuality[item.url] ?: "auto"
            val quality = if (q == getString(R.string.best_available)) "auto" else q
            val target = resolveUrl(item.url)
            val task = if (target.contains(".m3u8")) {
                Downloads.add(target, DlKind.HLS, fileNameFor(target, null, null), quality, tab().web.url)
            } else {
                Downloads.add(target, DlKind.DIRECT, fileNameFor(target, null, null), "auto", tab().web.url)
            }
            mediaTaskIds[item.url] = task.id
        }
        toast(getString(R.string.download_started_n, items.size))
        tickProgress()
    }

    /** Updates row progress and the sheet's total progress while downloads run. */
    private fun tickProgress() {
        mediaTicker?.let { sheetHandler.removeCallbacks(it) }
        val tick = object : Runnable {
            override fun run() {
                var active = 0
                var sum = 0
                var counted = 0
                mediaTaskIds.forEach { (url, id) ->
                    val task = Downloads.all().firstOrNull { it.id == id } ?: return@forEach
                    val views = mediaRowViews[url] ?: return@forEach
                    val bar = views[5] as ProgressBar
                    val pct = views[6] as TextView
                    val chip = views[3]
                    val btn = views[4]
                    val done = views[7] as TextView
                    val p = if (task.total > 0) (task.done * 100 / task.total).toInt()
                            else if (task.segTotal > 0) (task.segDone * 100 / task.segTotal) else 0
                    chip.visibility = View.GONE
                    btn.visibility = View.GONE
                    bar.visibility = View.VISIBLE
                    pct.visibility = View.VISIBLE
                    bar.progress = p
                    pct.text = when (task.status) {
                        DlStatus.DONE -> getString(R.string.done_short)
                        DlStatus.FAILED -> getString(R.string.status_failed) + (task.error ?: "")
                        DlStatus.PAUSED -> getString(R.string.status_paused) + pctText(p)
                        else -> getString(R.string.downloading_pct, pctText(p))
                    }
                    if (task.status == DlStatus.DONE) {
                        bar.visibility = View.GONE
                        pct.visibility = View.GONE
                        done.visibility = View.VISIBLE
                    }
                    if (task.status == DlStatus.RUNNING || task.status == DlStatus.QUEUED) active++
                    sum += p
                    counted++
                }
                mediaButton?.let { b ->
                    if (counted > 0) {
                        b.text = if (active > 0) getString(R.string.downloading_pct, pctText(sum / counted))
                                else getString(R.string.download_n, cleanMedia().size)
                    }
                }
                if (active > 0) sheetHandler.postDelayed(this, 700)
            }
        }
        mediaTicker = tick
        sheetHandler.postDelayed(tick, 500)
    }

    private fun chooseQuality(item: MediaItem) {
        val src = resolveUrl(item.url)
        if (!src.contains(".m3u8")) {
            val opts = arrayOf(getString(R.string.quality_original), getString(R.string.quality_audio))
            Dlg.list(this, getString(R.string.pick_quality), opts.toList()) { i ->
                if (i == 0) downloadDirect(item) else {
                    Downloads.add(src, DlKind.AUDIO, nameFor(item, DlKind.AUDIO), "auto")
                    toast(getString(R.string.downloads_started))
                }
            }
            return
        }
        toast(getString(R.string.reading_qualities))
        Thread {
            val variants = runCatching { Downloads.parseMaster(src) }.getOrDefault(emptyList())
            runOnUiThread {
                if (variants.isEmpty()) {
                    Dlg.list(this, getString(R.string.pick_quality),
                        listOf(getString(R.string.best_quality), getString(R.string.audio_only))) { i ->
                        val kind = if (i == 0) DlKind.HLS else DlKind.AUDIO
                        Downloads.add(src, kind, nameFor(item, kind), "auto")
                        toast(getString(R.string.downloads_started))
                    }
                } else {
                    Dlg.list(this, getString(R.string.pick_quality), variants.map { it.second },
                        getString(R.string.audio_only) to {
                            Downloads.add(src, DlKind.AUDIO, nameFor(item, DlKind.AUDIO), "auto")
                            toast(getString(R.string.downloads_started))
                        }) { i ->
                        Downloads.add(src, DlKind.HLS, nameFor(item, DlKind.HLS), variants[i].second)
                        toast(getString(R.string.downloads_started))
                    }
                }
            }
        }.start()
    }

    private val fileExt = Regex("\\.(apk|zip|pdf|mp4|mkv|webm|m3u8|mp3|m4a|aac|ogg|opus|jpg|jpeg|png|gif|webp|svg|epub|rar|7z|doc|docx|xls|xlsx|ppt|pptx|txt|csv|json|iso|exe|dmg|torrent)(\\?|$)", RegexOption.IGNORE_CASE)

    private fun looksLikeFile(url: String): Boolean = fileExt.containsMatchIn(url.substringBefore('#'))

    private fun kindOfFile(url: String): String {
        val u = url.lowercase()
        return when {
            Regex("\\.(mp3|m4a|aac|ogg|opus)(\\?|$)").containsMatchIn(u) -> "audio"
            Regex("\\.(mp4|mkv|webm|m3u8)(\\?|$)").containsMatchIn(u) -> "video"
            Regex("\\.(jpg|jpeg|png|gif|webp|svg)(\\?|$)").containsMatchIn(u) -> "image"
            else -> "file"
        }
    }

    /** A page that is itself a file (…/app.apk, …/clip.mp4): show the media button for it. */
    private fun startFileDownload(rawUrl: String, cd: String?, mime: String?) {
        maybeAskNotif()
        val url = resolveUrl(rawUrl)
        val name = fileNameFor(url, cd, mime)
        Downloads.add(url, DlKind.DIRECT, name, "auto", tab().web.url)
        toast(getString(R.string.downloads_started) + " · " + name)
    }

    /**
     * Pages that answer with a file (video, pdf, octet-stream, attachment) never reach the
     * DownloadListener, because the WebView renders them. Ask the server with HEAD and, when the
     * answer is a download, stop the page and take it through the download queue instead.
     */
    private fun maybeHeadDownload(view: WebView, url: String) {
        if (!url.startsWith("http") || url.contains("start.html") || looksLikeFile(url)) return
        Thread {
            var dl = false
            var mime: String? = null
            var cd: String? = null
            runCatching {
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "HEAD"
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                conn.instanceFollowRedirects = true
                Downloads.defaultUa?.let { conn.setRequestProperty("User-Agent", it) }
                android.webkit.CookieManager.getInstance().getCookie(url)?.let { conn.setRequestProperty("Cookie", it) }
                val code = conn.responseCode
                if (code in 200..399) {
                    val m = conn.contentType?.substringBefore(';')?.trim()?.lowercase() ?: ""
                    mime = m
                    cd = conn.getHeaderField("Content-Disposition")
                    val attach = cd?.lowercase()?.contains("attachment") == true
                    val displayable = m.isEmpty() || m.startsWith("text/") || m.startsWith("image/") ||
                        m.startsWith("application/xhtml") || m.startsWith("application/json") ||
                        m.startsWith("application/xml")
                    dl = attach || (!displayable && (m.startsWith("application/") || m.startsWith("video/") ||
                        m.startsWith("audio/") || m.startsWith("font/") || m.startsWith("multipart/")))
                }
            }
            if (!dl) return@Thread
            runOnUiThread {
                if (view.url != url) return@runOnUiThread
                view.stopLoading()
                startFileDownload(url, cd, mime)
            }
        }.start()
    }

    private val rescanHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var rescanPending = false

    /** Late DOM changes (viewers, preview pages) need another scan after the page settles. */
    private fun rescanMedia(view: WebView) {
        rescanHandler.postDelayed({ runCatching { view.evaluateJavascript("try{window.__aomScan&&window.__aomScan()}catch(e){}", null) } }, 1200)
        rescanHandler.postDelayed({ runCatching { view.evaluateJavascript("try{window.__aomScan&&window.__aomScan()}catch(e){}", null) } }, 3500)
    }

    private fun scheduleRescan(view: WebView) {
        if (rescanPending) return
        rescanPending = true
        rescanHandler.postDelayed({
            rescanPending = false
            runCatching { view.evaluateJavascript("try{window.__aomScan&&window.__aomScan()}catch(e){}", null) }
        }, 1500)
    }

    private fun sniffDirectFile(url: String) {
        if (url.startsWith("file://") || url.contains("start.html")) return
        if (!looksLikeFile(url)) return
        if (media.any { it.url == url }) return
        val name = Uri.parse(url).lastPathSegment?.substringBefore("?") ?: url
        media = listOf(MediaItem(kindOfFile(url), url, name, 0))
        fabWanted = true
        fab.animate().alpha(1f).setDuration(160).start()
        syncFab()
    }

    /** File name from Content-Disposition, else from the URL; keeps the extension. */
    private fun fileNameFor(url: String, contentDisposition: String?, mime: String?): String {
        var name = ""
        if (!contentDisposition.isNullOrBlank()) {
            val star = Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(contentDisposition)
            val plain = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(contentDisposition)
            name = (star?.groupValues?.getOrNull(1) ?: plain?.groupValues?.getOrNull(1) ?: "").trim()
            runCatching { name = java.net.URLDecoder.decode(name, "UTF-8") }
        }
        if (name.isEmpty()) {
            name = Uri.parse(url).lastPathSegment?.substringBefore("?") ?: "download"
        }
        name = stripScheme(name)
        name = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        if (name.isEmpty()) name = "download"
        if (!name.contains(".")) {
            val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime ?: "")
            if (!ext.isNullOrEmpty()) name = name + "." + ext
        }
        return name.take(80)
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
        maybeAskNotif()
        Downloads.add(item.url, DlKind.DIRECT, fileNameFor(item.url, null, null), "auto", tab().web.url)
        toast(getString(R.string.downloads_started))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------------- JS bridge ----------------
    inner class Bridge(private val from: WebView? = null) {
        @JavascriptInterface
        fun onMedia(json: String) {
            val list = MediaSniffer.parse(json)
            runOnUiThread {
                // A background tab must never decide what the current page's button shows.
                if (from != null && from !== tab().web) return@runOnUiThread
                media = list
                fabWanted = list.isNotEmpty()
                fab.animate().alpha(if (fabWanted) 1f else 0f).setDuration(160).start()
                syncFab()
            }
        }

        @JavascriptInterface
        fun onReader(json: String) {
            runCatching {
                val o = JSONObject(json)
                val title = o.optString("title", "")
                val html = o.optString("html", "")
                runOnUiThread {
                    val page = Reader.page(title, html, Pal.night(this@MainActivity), Prefs.font(this@MainActivity), getString(R.string.reader))
                    tab().web.loadDataWithBaseURL(tab().web.url, page, "text/html", "utf-8", null)
                }
            }
        }

        @JavascriptInterface
        fun data(): String = startData()

        @JavascriptInterface
        fun open(url: String) {
            runOnUiThread { this@MainActivity.open(url) }
        }

        @JavascriptInterface
        fun focusAddress() {
            runOnUiThread {
                barHome.visibility = View.GONE
                barBrowse.visibility = View.VISIBLE
                address.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                imm.showSoftInput(address, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
        }

        @JavascriptInterface
        fun clearRecent() {
            runOnUiThread {
                db.clear()
                tab().web.loadUrl(START)
            }
        }

        @JavascriptInterface
        fun addShortcut() {
            runOnUiThread { showAddShortcut() }
        }

        @JavascriptInterface
        fun openSettings() {
            runOnUiThread { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }

        @JavascriptInterface
        fun openStats() {
            runOnUiThread { startActivity(Intent(this@MainActivity, StatsActivity::class.java)) }
        }

        @JavascriptInterface
        fun toggleTheme() {
            runOnUiThread {
                val next = if (Pal.night(this@MainActivity)) "light" else "dark"
                Prefs.setTheme(this@MainActivity, next)
                AomdwnApp.applyTheme(next)
                recreate()
            }
        }

        @JavascriptInterface
        fun refresh() {
            runOnUiThread { renderHome() }
        }
    }

    private fun startData(): String {
        val o = JSONObject()
        o.put("blocked", AdBlocker.count())
        val total = Stats.blockedTotal(this)
        val saved = if (Prefs.lang(this) == "ar") Stats.humanAr(this, Stats.savedBytes(this))
                    else Stats.human(Stats.savedBytes(this))
        o.put("savedLabel", getString(R.string.stats_saved_line, total, saved))

        val recent = JSONArray()
        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val today = dayFmt.format(java.util.Date())
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        val yesterday = dayFmt.format(cal.time)
        db.recent(5).forEach { item ->
            val row = JSONObject()
            row.put("title", item.first)
            row.put("url", item.second)
            val day = dayFmt.format(java.util.Date(item.third))
            row.put("time", when (day) {
                today -> fmt.format(java.util.Date(item.third))
                yesterday -> getString(R.string.yesterday)
                else -> day.substring(5)
            })
            recent.put(row)
        }
        o.put("recent", recent)
        val scArr = JSONArray()
        runCatching {
            val src = JSONArray(shortcutsJson())
            for (i in 0 until src.length()) {
                val it = src.getJSONObject(i)
                val url = it.optString("url")
                val host = Favicons.hostOf(url)
                it.put("host", host)
                it.put("icon", Favicons.bundled(this, host) ?: Favicons.dataUri(this, host) ?: "")
                scArr.put(it)
            }
        }
        o.put("shortcuts", scArr)
        o.put("theme", if (Pal.night(this)) "dark" else "light")
        return o.toString()
    }

    /** The default shortcut list changed once (social sites, no GitHub/Wikipedia/Ko-fi). */
    private fun migrateShortcuts() {
        val sp = getSharedPreferences("aomdwn_prefs", Context.MODE_PRIVATE)
        if (sp.getInt("shortcuts_ver", 1) >= SHORTCUTS_VERSION) return
        sp.edit().putString("shortcuts", DEFAULT_SHORTCUTS).putInt("shortcuts_ver", SHORTCUTS_VERSION).apply()
    }

    /** Downloads missing shortcut icons once, then redraws the home page. */
    private fun prefetchIcons() {
        Thread {
            var changed = false
            runCatching {
                val arr = JSONArray(shortcutsJson())
                for (i in 0 until arr.length()) {
                    val host = Favicons.hostOf(arr.getJSONObject(i).optString("url"))
                    val needsNetwork = host.isNotEmpty() &&
                        Favicons.bundled(this, host) == null &&
                        Favicons.dataUri(this, host) == null
                    if (needsNetwork && Favicons.fetch(this, host)) changed = true
                }
            }
            if (changed) runOnUiThread { renderHome() }
        }.start()
    }

    /** Re-renders the start page in place (used after icons arrive or a shortcut is added). */
    private fun renderHome() {
        val t = tabs.getOrNull(current) ?: return
        if (!isHome(t)) return
        t.web.evaluateJavascript("(function(){try{render(JSON.parse(AOMDWN.data()))}catch(e){}})()", null)
    }

    private fun shortcutsJson(): String =
        getSharedPreferences("aomdwn_prefs", Context.MODE_PRIVATE)
            .getString("shortcuts", DEFAULT_SHORTCUTS) ?: DEFAULT_SHORTCUTS

    private var shortcutDialog: View? = null

    private fun closeShortcutDialog() {
        (shortcutDialog?.parent as? android.view.ViewGroup)?.removeView(shortcutDialog)
        shortcutDialog = null
    }

    /** Add-shortcut dialog, built to the design: rounded card, labels, live icon preview, two buttons. */
    private fun showAddShortcut() {
        closeShortcutDialog()

        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(Color.TRANSPARENT)
        overlay.isClickable = true
        overlay.setOnClickListener { closeShortcutDialog() }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = roundedBg(Pal.surface(this), dp(20).toFloat(), Pal.line(this), dp(1))
        card.elevation = dp(16).toFloat()
        card.setPadding(dp(20), dp(20), dp(20), dp(20))
        card.isClickable = true
        val clp = FrameLayout.LayoutParams(-1, -2)
        clp.gravity = Gravity.CENTER
        clp.setMargins(dp(24), 0, dp(24), 0)
        overlay.addView(card, clp)

        val title = TextView(this)
        title.text = getString(R.string.add_shortcut_title)
        title.setTextColor(Pal.text(this))
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        card.addView(title)

        // icon preview
        val previewBox = FrameLayout(this)
        val preview = ImageView(this)
        preview.scaleType = ImageView.ScaleType.CENTER_CROP
        previewBox.addView(preview, FrameLayout.LayoutParams(-1, -1))
        val previewLetter = TextView(this)
        previewLetter.gravity = Gravity.CENTER
        previewLetter.setTextColor(Color.WHITE)
        previewLetter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        previewLetter.setTypeface(null, android.graphics.Typeface.BOLD)
        previewBox.addView(previewLetter, FrameLayout.LayoutParams(-1, -1))
        val previewSpinner = ProgressBar(this)
        previewSpinner.visibility = View.GONE
        previewBox.addView(previewSpinner, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        previewBox.background = roundedBg(withAlpha(Pal.accent(this), 0.14f), dp(16).toFloat(),
            withAlpha(Pal.accent(this), 0.35f), dp(1))
        val plp = LinearLayout.LayoutParams(dp(56), dp(56))
        plp.setMargins(0, dp(14), 0, dp(4))
        card.addView(previewBox, plp)

        fun paintPreview(host: String) {
            val letter = if (host.isEmpty()) "+" else host.take(1).uppercase()
            previewLetter.text = letter
            previewLetter.visibility = if (preview.drawable == null) View.VISIBLE else View.GONE
            previewBox.background = roundedBg(withAlpha(Pal.accent(this), 0.14f), dp(16).toFloat(),
                withAlpha(Pal.accent(this), 0.35f), dp(1))
        }
        paintPreview("")

        fun label(text: String): TextView {
            val t = TextView(this)
            t.text = text
            t.setTextColor(Pal.muted(this))
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            t.setTypeface(null, android.graphics.Typeface.BOLD)
            t.setPadding(dp(2), dp(12), dp(2), dp(6))
            return t
        }

        fun input(hint: String, ltr: Boolean): EditText {
            val e = EditText(this)
            e.hint = hint
            e.setTextColor(Pal.text(this))
            e.setHintTextColor(Pal.muted(this))
            e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            e.isSingleLine = true
            e.setPadding(dp(12), dp(10), dp(12), dp(10))
            e.background = roundedBg(Pal.bg(this), dp(12).toFloat(), Pal.line(this), dp(1))
            if (ltr) {
                e.textDirection = View.TEXT_DIRECTION_LTR
                e.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                e.inputType = InputType.TYPE_TEXT_VARIATION_URI
            }
            return e
        }

        card.addView(label(getString(R.string.site_name_label)))
        val nameIn = input(getString(R.string.name_placeholder), false)
        card.addView(nameIn, LinearLayout.LayoutParams(-1, -2))

        card.addView(label(getString(R.string.url_label)))
        val urlIn = input("https://example.com", true)
        card.addView(urlIn, LinearLayout.LayoutParams(-1, -2))

        // buttons
        val buttons = LinearLayout(this)
        buttons.orientation = LinearLayout.HORIZONTAL
        val blp = LinearLayout.LayoutParams(-1, -2)
        blp.setMargins(0, dp(18), 0, 0)
        card.addView(buttons, blp)

        val addBtn = TextView(this)
        addBtn.text = getString(R.string.add)
        addBtn.gravity = Gravity.CENTER
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        addBtn.setTypeface(null, android.graphics.Typeface.BOLD)
        val cancelBtn = TextView(this)
        cancelBtn.text = getString(R.string.cancel)
        cancelBtn.gravity = Gravity.CENTER
        cancelBtn.setTextColor(Pal.text(this))
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        cancelBtn.setTypeface(null, android.graphics.Typeface.BOLD)
        cancelBtn.background = roundedBg(Pal.surface(this), dp(12).toFloat(), Pal.line(this), dp(1))
        cancelBtn.setOnClickListener { closeShortcutDialog() }

        fun paintAdd(enabled: Boolean) {
            addBtn.isEnabled = enabled
            addBtn.setTextColor(Color.WHITE)
            addBtn.background = roundedBg(
                if (enabled) Pal.accent(this) else withAlpha(Pal.accent(this), 0.35f),
                dp(12).toFloat(), null, 0)
        }
        paintAdd(false)

        val lp1 = LinearLayout.LayoutParams(0, dp(44), 1f)
        lp1.setMargins(0, 0, dp(8), 0)
        buttons.addView(addBtn, lp1)
        buttons.addView(cancelBtn, LinearLayout.LayoutParams(0, dp(44), 1f))

        // live icon preview + button state
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var pending: Runnable? = null
        fun refreshPreview() {
            val raw = urlIn.text.toString().trim()
            val host = Favicons.hostOf(if (raw.startsWith("http")) raw else "https://$raw")
            paintAdd(nameIn.text.toString().trim().isNotEmpty() && raw.isNotEmpty() && host.contains("."))
            if (host.isEmpty() || !host.contains(".")) {
                preview.setImageDrawable(null)
                previewLetter.text = "+"
                previewLetter.visibility = View.VISIBLE
                previewSpinner.visibility = View.GONE
                return
            }
            val bundled = Favicons.bundled(this, host)
            val cached = Favicons.bitmap(this, host)
            when {
                bundled != null -> {
                    runCatching {
                        val bytes = android.util.Base64.decode(bundled.substringAfter("base64,"), android.util.Base64.DEFAULT)
                        preview.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                    }
                    previewLetter.visibility = View.GONE
                    previewSpinner.visibility = View.GONE
                }
                cached != null -> {
                    preview.setImageBitmap(cached)
                    previewLetter.visibility = View.GONE
                    previewSpinner.visibility = View.GONE
                }
                else -> {
                    preview.setImageDrawable(null)
                    previewLetter.text = host.take(1).uppercase()
                    previewLetter.visibility = View.VISIBLE
                    previewSpinner.visibility = View.VISIBLE
                    Thread {
                        val ok = Favicons.fetch(this, host)
                        val bmp = if (ok) Favicons.bitmap(this, host) else null
                        runOnUiThread {
                            previewSpinner.visibility = View.GONE
                            if (bmp != null) {
                                preview.setImageBitmap(bmp)
                                previewLetter.visibility = View.GONE
                            }
                        }
                    }.start()
                }
            }
        }

        val watcher = object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                pending?.let { handler.removeCallbacks(it) }
                val r = Runnable { refreshPreview() }
                pending = r
                handler.postDelayed(r, 450)
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        }
        urlIn.addTextChangedListener(watcher)
        nameIn.addTextChangedListener(watcher)

        addBtn.setOnClickListener {
            val raw = urlIn.text.toString().trim()
            if (raw.isEmpty()) return@setOnClickListener
            val url = if (raw.startsWith("http")) raw else "https://$raw"
            val name = nameIn.text.toString().trim().ifEmpty { Favicons.hostOf(url) }
            val label2 = Favicons.hostOf(url).take(2).uppercase()
            runCatching {
                val arr = JSONArray(shortcutsJson())
                arr.put(JSONObject().put("label", label2).put("name", name).put("url", url))
                getSharedPreferences("aomdwn_prefs", Context.MODE_PRIVATE).edit()
                    .putString("shortcuts", arr.toString()).apply()
            }
            val host = Favicons.hostOf(url)
            Thread {
                Favicons.fetch(this, host)
                runOnUiThread { renderHome() }
            }.start()
            renderHome()
            closeShortcutDialog()
        }

        shortcutDialog = overlay
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        Dlg.enter(this, card)
        nameIn.requestFocus()
    }

    override fun onBackPressed() {
        if (tab().web.canGoBack()) tab().web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        Zoom.remove(onZoom)
        if (Prefs.clearOnExit(this)) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            db.clear()
        }
        super.onDestroy()
    }

    companion object {
        const val START = "file:///android_asset/start.html"
        const val DEFAULT_SHORTCUTS = """[
          {"label":"YT","name":"يوتيوب","url":"https://m.youtube.com"},
          {"label":"FB","name":"فيسبوك","url":"https://m.facebook.com"},
          {"label":"IG","name":"إنستجرام","url":"https://www.instagram.com"},
          {"label":"X","name":"إكس","url":"https://x.com"},
          {"label":"TG","name":"تليجرام","url":"https://web.telegram.org"},
          {"label":"TT","name":"تيك توك","url":"https://www.tiktok.com"},
          {"label":"WA","name":"واتساب","url":"https://web.whatsapp.com"}
        ]"""
        const val SHORTCUTS_VERSION = 2
    }
}
