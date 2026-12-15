package app.flump.klickdepot

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.text.InputType
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray

private const val PRIVATE_PROFILE = "private"

/**
 * KlickDepot's own tab browser. It sits over the library and keeps its tabs while hidden.
 * Pages here get no bridge to the app. They are ordinary web pages in a WebView.
 */
@SuppressLint("SetJavaScriptEnabled")
class BrowserView(private val act: MainActivity) : FrameLayout(act) {

    private class Tab(val web: WebView) {
        var url: String = ""
        var title: String = ""
        var loaded = false
        var desktop = false
        var chip: LinearLayout? = null
        var label: TextView? = null
        var priv = false
    }

    // the normal tabs and the private ones are two separate lists. "tabs" is whichever is showing.
    private val normalTabs = mutableListOf<Tab>()
    private val privateTabs = mutableListOf<Tab>()
    private var tabs: MutableList<Tab> = normalTabs
    private var current: Tab? = null
    private var otherCurrent: Tab? = null
    private var priv = false
    private val prefs = act.getSharedPreferences("browser", Context.MODE_PRIVATE)
    private var light = false
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null
    private val maxTabs = 40

    private val column = LinearLayout(act)
    private val shell = LinearLayout(act)
    private val bar = LinearLayout(act)
    private val strip = HorizontalScrollView(act)
    private val topRow = LinearLayout(act)
    private val row = LinearLayout(act)
    private val progress = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal)
    private val content = FrameLayout(act)
    private val body = LinearLayout(act)
    private val rail = android.widget.ScrollView(act)
    private val railBox = LinearLayout(act)
    private val railDiv = View(act)
    private val railLine = View(act)
    private lateinit var closeBtn: ImageButton
    private var sideTabs = false
    private val address = EditText(act)
    private lateinit var addBtn: ImageButton
    private lateinit var downBtn: ImageButton
    private lateinit var layoutBtn: ImageButton
    private lateinit var maskBtn: ImageButton
    private lateinit var backBtn: ImageButton
    private lateinit var fwdBtn: ImageButton
    private lateinit var reloadBtn: ImageButton
    private lateinit var moreBtn: ImageButton
    private lateinit var shareBtn: ImageButton
    private val defaultUa: String by lazy { cleanUa(WebSettings.getDefaultUserAgent(act)) }

    // colours follow the library's light and dark switch
    // private mode has its own violet look, in light and dark
    private val bgC: Int get() = if (priv) (if (light) 0xFFF1EDFA.toInt() else 0xFF1D1630.toInt()) else if (light) 0xFFF5F3EF.toInt() else 0xFF0F1115.toInt()
    private val barC: Int get() = if (priv) (if (light) 0xFFFFFFFF.toInt() else 0xFF2A2140.toInt()) else if (light) 0xFFFFFFFF.toInt() else 0xFF171A21.toInt()
    private val chipC: Int get() = if (priv) (if (light) 0xFFEAE4F7.toInt() else 0xFF3A2F57.toInt()) else if (light) 0xFFF0EDE7.toInt() else 0xFF1E222B.toInt()
    private val chipOnC: Int get() = if (priv) (if (light) 0xFFDDD3F2.toInt() else 0xFF4A3D6E.toInt()) else if (light) 0xFFE6E2D9.toInt() else 0xFF2B303C.toInt()
    private val inkC: Int get() = if (priv) (if (light) 0xFF1E1633.toInt() else 0xFFEAE6F7.toInt()) else if (light) 0xFF181A20.toInt() else 0xFFEEF1F6.toInt()
    private val mutedC: Int get() = if (priv) (if (light) 0xFF6A5F8C.toInt() else 0xFFB9AEDB.toInt()) else if (light) 0xFF5F6676.toInt() else 0xFF98A1B3.toInt()
    private val lineC: Int get() = if (priv) (if (light) 0xFFD9D0EE.toInt() else 0xFF3F3460.toInt()) else if (light) 0xFFE1DDD3.toInt() else 0xFF2A2F3A.toInt()
    private val accent: Int get() = if (priv) (if (light) 0xFF7C4DFF.toInt() else 0xFFB79CFF.toInt()) else if (light) 0xFFF5A300.toInt() else 0xFFFFB224.toInt()

    // the little app logo follows the light and dark switch too
    private val brandIcons = mutableListOf<android.widget.ImageView>()
    private val brandRes: Int get() = if (light) R.drawable.ic_brand_light else R.drawable.ic_brand

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // The side list needs a wide screen. A phone, even sideways, stays on the top strip.
    private fun sideMode(): Boolean = sideTabs && resources.configuration.screenWidthDp >= 720

    init {
        sideTabs = prefs.getBoolean("side", false)
        visibility = View.GONE
        isClickable = true
        buildUi()
        applyTabLayout()
        applyColors()
        keepRailWhenKeyboardOpens()
        wipePrivateProfile(0)   // anything a private session left behind when the app was closed
    }

    /** When the on-screen keyboard shrinks the window, the side buttons keep the place they had instead of riding up above the keyboard. */
    private fun keepRailWhenKeyboardOpens() {
        var tallest = 0
        var lastW = 0
        shell.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val w = right - left
            val h = bottom - top
            val lp = railBox.layoutParams
            val locked = lp.height != ViewGroup.LayoutParams.MATCH_PARENT
            if (w != lastW) { lastW = w; tallest = 0 }   // turned the screen or changed the layout: start again
            if (h > tallest) tallest = h
            if (!locked && tallest - h > dp(120)) { lp.height = tallest; railBox.post { railBox.layoutParams = lp } }
            else if (locked && tallest - h <= dp(40)) { lp.height = ViewGroup.LayoutParams.MATCH_PARENT; railBox.post { railBox.layoutParams = lp } }
        }
    }

    // ---------- layout ----------

    private fun icon(res: Int, desc: String, onClick: () -> Unit): ImageButton {
        val b = ImageButton(act)
        b.setImageResource(res)
        b.contentDescription = desc
        b.scaleType = android.widget.ImageView.ScaleType.CENTER
        b.setPadding(dp(10), dp(10), dp(10), dp(10))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun buildUi() {
        column.orientation = LinearLayout.VERTICAL
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(4), dp(4), dp(4), dp(4))
        downBtn = icon(R.drawable.ic_down, "Back to the library") { hide() }
        backBtn = icon(R.drawable.ic_back, "Back") { current?.web?.let { if (it.canGoBack()) it.goBack() } }
        fwdBtn = icon(R.drawable.ic_forward, "Forward") { current?.web?.let { if (it.canGoForward()) it.goForward() } }
        reloadBtn = icon(R.drawable.ic_reload, "Reload") { reloadOrStop() }
        moreBtn = icon(R.drawable.ic_more, "Menu") { showMenu() }
        shareBtn = icon(R.drawable.ic_share, "Share") { current?.let { t -> val u = t.web.url ?: t.url; if (u.startsWith("http")) act.shareText(u, t.title) } }
        closeBtn = icon(R.drawable.ic_close, "Close this tab") { current?.let { closeTab(it) } }
        layoutBtn = icon(R.drawable.ic_layout_top, "Tabs on top") {
            sideTabs = !sideTabs
            prefs.edit().putBoolean("side", sideTabs).apply()
            // the page is resized and re-laid out a few times while the bars move, so it is hidden until it has settled
            content.animate().cancel()
            content.animate().alpha(0f).setDuration(80).withEndAction {
                applyTabLayout()
                content.postDelayed({ content.animate().alpha(1f).setDuration(160).start() }, 140)
            }.start()
        }

        maskBtn = icon(R.drawable.ic_mask, "Private mode") { togglePrivate() }

        address.setSingleLine(true)
        address.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        address.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        address.textSize = 15f
        address.setPadding(dp(14), 0, dp(14), 0)
        address.ellipsize = TextUtils.TruncateAt.END
        address.hint = "Search or type an address"
        address.setSelectAllOnFocus(true)
        address.setOnEditorActionListener { _, action, ev ->
            if (action == EditorInfo.IME_ACTION_GO || (ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN)) {
                go(address.text.toString())
                true
            } else false
        }
        address.setOnFocusChangeListener { _, focused ->
            if (focused) {
                address.setText(current?.url ?: "")
                address.post { address.selectAll() }
            } else showAddress()
        }
        column.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        strip.isHorizontalScrollBarEnabled = false
        strip.isHorizontalFadingEdgeEnabled = true   // tabs fade out at the edges instead of being cut off
        strip.setFadingEdgeLength(dp(32))
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(6), 0, dp(6), 0)
        strip.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addBtn = icon(R.drawable.ic_plus, "New tab") { newTab() }
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL
        val appIcon = android.widget.ImageView(act)
        appIcon.setImageResource(brandRes); brandIcons.add(appIcon)
        appIcon.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        appIcon.isClickable = false
        topRow.addView(appIcon, LinearLayout.LayoutParams(dp(30), dp(30)).also { it.setMargins(dp(8), 0, dp(4), 0) })
        topRow.addView(strip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        column.addView(topRow, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))   // tabs on top, the address bar under them   // tabs on top, the address bar under them

        progress.max = 100
        progress.visibility = View.INVISIBLE
        progress.isIndeterminate = false
        column.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)))
        body.orientation = LinearLayout.HORIZONTAL
        rail.isVerticalScrollBarEnabled = false
        railLine.visibility = View.GONE
        railBox.orientation = LinearLayout.VERTICAL
        railBox.gravity = Gravity.CENTER_HORIZONTAL
        railBox.visibility = View.GONE
        body.addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        column.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        // the side rail runs the full height on the left, the address bar and page sit to its right
        shell.orientation = LinearLayout.HORIZONTAL
        shell.addView(railBox, LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.MATCH_PARENT))
        shell.addView(railLine, LinearLayout.LayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT))
        shell.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        addView(shell, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun ripple(fill: Int): RippleDrawable {
        val shape = GradientDrawable()
        shape.cornerRadius = dp(12).toFloat()
        shape.setColor(fill)
        val mask = GradientDrawable()
        mask.cornerRadius = dp(12).toFloat()
        mask.setColor(Color.BLACK)
        return RippleDrawable(android.content.res.ColorStateList.valueOf(if (light) 0x22000000 else 0x33FFFFFF), shape, mask)
    }

    private fun applyColors() {
        brandIcons.removeAll { it.parent == null }
        brandIcons.forEach { it.setImageResource(brandRes) }
        setBackgroundColor(bgC)
        column.setBackgroundColor(bgC)
        bar.setBackgroundColor(barC)
        strip.setBackgroundColor(barC)
        topRow.setBackgroundColor(barC)
        railBox.setBackgroundColor(barC)
        railDiv.setBackgroundColor(lineC)
        railLine.setBackgroundColor(lineC)
        content.setBackgroundColor(bgC)
        listOf(downBtn, layoutBtn, maskBtn, backBtn, fwdBtn, reloadBtn, moreBtn, shareBtn, addBtn, closeBtn).forEach {
            it.setColorFilter(inkC)
            it.background = ripple(0)
        }
        // the mask lights up while private mode is on
        maskBtn.contentDescription = if (priv) "Leave private mode" else "Private mode"
        if (priv) {
            val lit = GradientDrawable()
            lit.cornerRadius = dp(12).toFloat()
            lit.setColor(accent)
            maskBtn.background = lit
            maskBtn.setColorFilter(if (light) 0xFFFFFFFF.toInt() else 0xFF1D1630.toInt())
        }
        address.setTextColor(inkC)
        address.setHintTextColor(mutedC)
        val box = GradientDrawable()
        box.cornerRadius = dp(20).toFloat()
        box.setColor(chipC)
        box.setStroke(dp(1), lineC)
        address.background = box
        progress.progressTintList = android.content.res.ColorStateList.valueOf(accent)
        progress.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0)
        (normalTabs + privateTabs).forEach { it.web.setBackgroundColor(bgC) }
        redrawChips()
        updateNav()
    }

    fun setLight(on: Boolean) {
        light = on
        applyColors()
    }

    // ---------- tabs ----------

    val isOpen: Boolean get() = visibility == View.VISIBLE
    val tabCount: Int get() = normalTabs.size

    fun show() {
        if (tabs.isEmpty()) newTab()
        visibility = View.VISIBLE
        current?.let { loadIfNeeded(it); it.web.onResume() }
        redrawChips()
        prefs.edit().putBoolean("open", true).apply()
    }

    fun hide() {
        address.clearFocus()
        hideKeyboard()
        if (customView != null) leaveFullscreen()
        if (priv) switchMode(false)   // the library always sees the normal tabs. The private ones wait, hidden.
        visibility = View.GONE
        prefs.edit().putBoolean("open", false).apply()
        act.browserHidden()
    }

    /** Opens the address in a tab: the tab that already has it, or a new one. */
    fun open(url: String) {
        if (priv) switchMode(false)
        val ex = tabs.firstOrNull { it.url == url }
        if (ex != null) { select(ex); show(); return }
        if (tabs.size >= maxTabs) { act.toast("Too many tabs open. Close a few first."); return }
        val t = addTab(url, true)
        show()
        select(t)
    }

    fun openMany(urls: List<String>) {
        if (priv) switchMode(false)
        var last: Tab? = null
        for (u in urls) {
            if (tabs.size >= maxTabs) break
            val ex = tabs.firstOrNull { it.url == u }
            last = ex ?: addTab(u, false)
        }
        show()
        last?.let { select(it) }
    }

    private fun newTab() {
        if (tabs.size >= maxTabs) { act.toast("Too many tabs open. Close a few first."); return }
        val t = addTab("", false)
        select(t)
    }

    fun setDesktopDefault(on: Boolean) { prefs.edit().putBoolean("deskdef", on).apply() }

    private fun cleanUa(ua: String): String = ua.replace("; wv)", ")").replace(Regex(" Version/\\d+(\\.\\d+)*"), "")

    private fun desktopUa(): String {
        val v = Regex("Chrome/([\\d.]+)").find(defaultUa)?.groupValues?.get(1) ?: "124.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$v Safari/537.36"
    }

    private fun addTab(url: String, activate: Boolean, existing: WebView? = null): Tab {
        val w = existing ?: WebView(act)
        val t = Tab(w)
        t.priv = priv
        if (priv) {
            // a separate profile keeps this tab's cookies, logins and cache apart. It is deleted when private mode ends.
            try { WebViewCompat.setProfile(w, PRIVATE_PROFILE) } catch (e: Exception) { }
        }
        t.url = url
        val s = w.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.allowFileAccess = false
        s.allowContentAccess = false
        // new tabs start as desktop sites when the setting says so, and the tab menu can still flip one tab
        t.desktop = prefs.getBoolean("deskdef", false)
        s.userAgentString = if (t.desktop) desktopUa() else defaultUa
        s.mediaPlaybackRequiresUserGesture = true
        if (!priv) {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        } else {
            try {
                val cm = ProfileStore.getInstance().getOrCreateProfile(PRIVATE_PROFILE).cookieManager
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(w, true)
            } catch (e: Exception) { }
        }
        w.setBackgroundColor(bgC)
        w.visibility = View.GONE
        w.webViewClient = client(t)
        w.webChromeClient = chrome(t)
        w.setDownloadListener { u, ua, cd, mime, _ -> act.handleDownload(u, ua, cd, mime) }
        w.setOnLongClickListener { view -> longPress(view as WebView) }
        content.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tabs.add(t)
        makeChip(t)
        if (activate) select(t)
        saveTabs()
        notifyTabs()
        return t
    }

    private fun loadIfNeeded(t: Tab) {
        if (t.loaded) return
        t.loaded = true
        if (t.url.isNotEmpty()) t.web.loadUrl(t.url)
    }

    private fun select(t: Tab) {
        current = t
        tabs.forEach { it.web.visibility = if (it === t) View.VISIBLE else View.GONE }
        if (isOpen) loadIfNeeded(t)
        t.web.onResume()
        t.web.requestFocus()
        progress.visibility = View.INVISIBLE
        showAddress()
        updateNav()
        redrawChips()
        if (!priv) prefs.edit().putInt("cur", tabs.indexOf(t)).apply()
    }

    private fun closeTab(t: Tab) {
        val i = tabs.indexOf(t)
        if (i < 0) return
        tabs.removeAt(i)
        content.removeView(t.web)
        t.web.stopLoading()
        t.web.destroy()
        t.chip?.let { row.removeView(it) }
        if (tabs.isEmpty()) {
            current = null
            if (priv) { leavePrivate(true); return }
            saveTabs()
            notifyTabs()
            hide()
            return
        }
        if (current === t) select(tabs[minOf(i, tabs.size - 1)]) else redrawChips()
        saveTabs()
        notifyTabs()
    }

    private fun closeAll() {
        if (priv) { leavePrivate(true); return }
        tabs.toList().forEach { content.removeView(it.web); it.web.stopLoading(); it.web.destroy() }
        tabs.clear()
        current = null
        row.removeAllViews()
        saveTabs()
        notifyTabs()
        hide()
    }

    // ---------- private mode ----------

    /** The library's tab count only ever counts the normal tabs. */
    private fun notifyTabs() { act.tabsChanged(normalTabs.size) }

    private fun privateSupported(): Boolean = try { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) } catch (e: Exception) { false }

    /** Deletes the private profile's cookies, logins and cache. It can only go once no private page is alive, so it tries again a little later. */
    private fun wipePrivateProfile(attempt: Int) {
        if (!privateSupported() || privateTabs.isNotEmpty()) return
        try {
            ProfileStore.getInstance().deleteProfile(PRIVATE_PROFILE)
        } catch (e: Exception) {
            if (attempt < 3) postDelayed({ wipePrivateProfile(attempt + 1) }, 800L)
        }
    }

    private fun togglePrivate() {
        if (priv) { leavePrivate(false); act.toast("Private tabs closed and cleared"); return }
        if (!privateSupported()) { act.toast("Private mode needs a newer Android System WebView"); return }
        act.requireUnlock({ enterPrivate() })
    }

    private fun enterPrivate() {
        if (priv) return
        if (privateTabs.isEmpty()) wipePrivateProfile(0)
        switchMode(true)
        if (tabs.isEmpty()) newTab()
    }

    /** Closes every private tab and wipes what they left. */
    fun leavePrivate(hideIfNoTabs: Boolean = false) {
        if (!priv && privateTabs.isEmpty()) return
        address.clearFocus()
        hideKeyboard()
        if (priv) switchMode(false)
        try { ProfileStore.getInstance().getProfile(PRIVATE_PROFILE)?.let { it.cookieManager.removeAllCookies(null); it.webStorage.deleteAllData() } } catch (e: Exception) { }
        privateTabs.toList().forEach { content.removeView(it.web); it.web.stopLoading(); it.web.destroy() }
        privateTabs.clear()
        otherCurrent = null
        postDelayed({ wipePrivateProfile(0) }, 400L)
        if (hideIfNoTabs && normalTabs.isEmpty()) { saveTabs(); notifyTabs(); hide() }
        else if (normalTabs.isEmpty() && isOpen) newTab()
    }

    /** Called when the lock comes due: private tabs don't survive it. */
    fun lockPrivate() { leavePrivate(true) }

    /** Swaps between the normal and the private tabs without closing either set. */
    private fun switchMode(on: Boolean) {
        if (on == priv) return
        address.clearFocus()
        hideKeyboard()
        val old = tabs
        old.forEach { it.web.visibility = View.GONE }
        val keep = current
        current = otherCurrent
        otherCurrent = keep
        priv = on
        tabs = if (on) privateTabs else normalTabs
        row.removeAllViews()
        tabs.forEach { t -> t.chip?.let { row.addView(it, chipParams(sideMode())) } }
        if (current == null || !tabs.contains(current)) current = tabs.lastOrNull()
        act.setSecure(on)
        applyColors()
        current?.let { select(it) }
    }

    private fun makeChip(t: Tab) {
        val chip = LinearLayout(act)
        chip.orientation = LinearLayout.HORIZONTAL
        chip.gravity = Gravity.CENTER_VERTICAL
        chip.setPadding(dp(12), 0, dp(4), 0)
        val label = TextView(act)
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.textSize = 13.5f
        label.maxWidth = dp(150)
        chip.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val x = ImageButton(act)
        x.setImageResource(R.drawable.ic_close)
        x.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        x.setPadding(dp(9), dp(9), dp(9), dp(9))
        x.contentDescription = "Close tab"
        x.setOnClickListener { closeTab(t) }
        x.background = null
        chip.addView(x, LinearLayout.LayoutParams(dp(30), dp(30)))
        chip.setOnClickListener { select(t) }
        t.chip = chip
        t.label = label
        row.addView(chip, chipParams(sideMode()))
        sizeChip(t, sideMode())
        redrawChips()
    }

    private fun redrawChips() {
        // the plus button always sits last
        if (addBtn.parent === row) row.removeView(addBtn)
        val side = sideMode()
        tabs.forEach { t ->
            val on = t === current
            val d = GradientDrawable()
            d.cornerRadius = dp(if (side) 16 else 16).toFloat()
            d.setColor(if (on) chipOnC else chipC)
            if (on) d.setStroke(dp(if (side) 2 else 1), accent) else d.setStroke(dp(1), lineC)
            t.chip?.background = d
            val title = t.title.ifEmpty { if (t.url.isEmpty()) "New tab" else hostOf(t.url) }
            if (side) {
                t.label?.text = (hostOf(t.url).ifEmpty { "+" }).take(1).uppercase()
                t.label?.setTextColor(tabColor(t))
            } else {
                t.label?.text = title
                t.label?.setTextColor(if (on) inkC else mutedC)
            }
            t.chip?.contentDescription = title
            (t.chip?.getChildAt(1) as? ImageButton)?.setColorFilter(if (on) inkC else mutedC)
        }
        row.addView(addBtn, if (side) LinearLayout.LayoutParams(dp(48), dp(48)).also { it.bottomMargin = dp(10) } else LinearLayout.LayoutParams(dp(36), dp(36)))
        current?.chip?.let { c ->
            if (side) rail.post { rail.smoothScrollTo(0, maxOf(0, c.top - dp(60))) }
            else strip.post { strip.smoothScrollTo(maxOf(0, c.left - dp(40)), 0) }
        }
    }

    private fun ringBg(): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(0)
        d.setStroke(dp(2), inkC)
        return d
    }

    /** Puts the tabs and the buttons where the chosen layout wants them: along the top, or in a slim list down the side. */
    private fun applyTabLayout() {
        val side = sideMode()
        (row.parent as? ViewGroup)?.removeView(row)
        listOf(downBtn, layoutBtn, maskBtn, backBtn, fwdBtn, address, reloadBtn, moreBtn, shareBtn, closeBtn, rail, railDiv).forEach { (it.parent as? ViewGroup)?.removeView(it) }
        bar.removeAllViews()
        railBox.removeAllViews()
        val btn = { LinearLayout.LayoutParams(dp(44), dp(44)) }
        val wide = resources.configuration.screenWidthDp >= 720
        layoutBtn.setImageResource(if (side) R.drawable.ic_layout_top else R.drawable.ic_layout_side)
        layoutBtn.contentDescription = if (side) "Tabs on top" else "Tabs on the side"
        val addr = LinearLayout.LayoutParams(0, dp(40), 1f).also { it.setMargins(dp(4), 0, dp(4), 0) }
        topRow.visibility = if (side) View.GONE else View.VISIBLE
        railBox.visibility = if (side) View.VISIBLE else View.GONE
        railLine.visibility = railBox.visibility
        if (side) {
            bar.addView(downBtn, btn()); if (wide) bar.addView(layoutBtn, btn()); bar.addView(maskBtn, btn()); bar.addView(backBtn, btn()); bar.addView(fwdBtn, btn()); bar.addView(reloadBtn, btn())
            bar.addView(address, addr); bar.addView(closeBtn, btn()); bar.addView(shareBtn, btn()); bar.addView(moreBtn, btn())
            railBox.setPadding(0, dp(12), 0, dp(12))
            row.orientation = LinearLayout.VERTICAL
            row.gravity = Gravity.CENTER_HORIZONTAL
            row.setPadding(0, 0, 0, 0)
            rail.isVerticalScrollBarEnabled = false
            rail.isVerticalFadingEdgeEnabled = true
            rail.setFadingEdgeLength(dp(32))
            rail.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            railBox.addView(rail, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            val appIcon = android.widget.ImageView(act)
            appIcon.setImageResource(brandRes); brandIcons.add(appIcon)
            appIcon.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            appIcon.isClickable = false
            railBox.addView(appIcon, LinearLayout.LayoutParams(dp(40), dp(40)).also { it.topMargin = dp(8) })
        } else {
            railBox.setPadding(0, 0, 0, 0)
            bar.addView(downBtn, btn()); if (wide) bar.addView(layoutBtn, btn()); bar.addView(maskBtn, btn()); bar.addView(backBtn, btn()); bar.addView(fwdBtn, btn()); bar.addView(reloadBtn, btn())
            bar.addView(address, addr); bar.addView(shareBtn, btn()); bar.addView(moreBtn, btn())
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(6), 0, dp(6), 0)
            strip.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        tabs.forEach { t ->
            t.chip?.layoutParams = chipParams(side)
            sizeChip(t, side)
        }
        applyColors()
    }

    /** In the side list a tab is a small tile with the first letter of the site. On the top it shows the title and a close button. */
    private fun sizeChip(t: Tab, side: Boolean) {
        val label = t.label ?: return
        val x = t.chip?.getChildAt(1)
        if (side) {
            label.maxWidth = Int.MAX_VALUE
            label.gravity = Gravity.CENTER
            label.textSize = 20f
            label.setTypeface(null, android.graphics.Typeface.BOLD)
            (label.layoutParams as? LinearLayout.LayoutParams)?.let { it.width = ViewGroup.LayoutParams.MATCH_PARENT; it.weight = 0f }
            t.chip?.setPadding(0, 0, 0, 0)
            x?.visibility = View.GONE
        } else {
            label.maxWidth = dp(150)
            label.gravity = Gravity.START
            label.textSize = 13.5f
            label.setTypeface(null, android.graphics.Typeface.NORMAL)
            (label.layoutParams as? LinearLayout.LayoutParams)?.let { it.width = ViewGroup.LayoutParams.WRAP_CONTENT; it.weight = 0f }
            t.chip?.setPadding(dp(12), 0, dp(4), 0)
            x?.visibility = View.VISIBLE
        }
    }

    private val hueByUrl = HashMap<String, Float>()
    private val hueByHost = HashMap<String, Float>()

    /** The library sends each saved link's colour, so a tab's letter matches the link it came from. */
    fun setHues(json: String) {
        try {
            val arr = JSONArray(json)
            hueByUrl.clear(); hueByHost.clear()
            for (i in 0 until arr.length()) {
                val e = arr.getJSONArray(i)
                val h = e.getDouble(2).toFloat()
                hueByUrl.putIfAbsent(e.getString(0), h)
                hueByHost.putIfAbsent(e.getString(1), h)
            }
            if (tabs.isNotEmpty()) redrawChips()
        } catch (ex: Exception) { }
    }

    private fun tabColor(t: Tab): Int {
        val host = hostOf(t.url).ifEmpty { "x" }
        val known = hueByUrl[t.web.url ?: t.url] ?: hueByUrl[t.url] ?: hueByHost[host]
        val hue = known ?: (((host.hashCode() % 360) + 360) % 360f)
        // the same colour the library uses for the letter on a link tile
        return Color.HSVToColor(floatArrayOf(hue, if (light) 0.71f else 0.60f, if (light) 0.59f else 0.89f))
    }

    private fun chipParams(side: Boolean): LinearLayout.LayoutParams {
        val lp = if (side) LinearLayout.LayoutParams(dp(48), dp(48)) else LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32))
        if (side) lp.setMargins(0, 0, 0, dp(10)) else lp.setMargins(dp(3), 0, dp(3), 0)
        return lp
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applyTabLayout()
    }

    private fun hostOf(u: String): String = try { Uri.parse(u).host?.removePrefix("www.") ?: u } catch (e: Exception) { u }

    // ---------- address bar ----------

    private fun showAddress() {
        if (address.hasFocus()) return
        val u = current?.url ?: ""
        address.setText(if (u.isEmpty()) "" else if (u.startsWith("https://")) u.removePrefix("https://").removePrefix("www.").trimEnd('/') else u.trimEnd('/'))
    }

    private fun toUrl(input: String): String? {
        val t = input.trim()
        if (t.isEmpty()) return null
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*").matches(t)) return t
        val hostPart = t.substringBefore('/').substringBefore('?')
        val isIp = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?$").matches(hostPart)
        if (isIp || hostPart.startsWith("localhost")) return "http://$t"
        if (!t.contains(' ') && hostPart.contains('.')) return "https://$t"
        return act.searchUrl.replace("%s", Uri.encode(t))
    }

    private fun go(text: String) {
        val u = toUrl(text) ?: return
        val t = current ?: return
        address.clearFocus()
        hideKeyboard()
        t.url = u
        t.loaded = true
        t.web.loadUrl(u)
        act.ensureLocalNet(u)
        showAddress()
    }

    private fun reloadOrStop() {
        val t = current ?: return
        if (progress.visibility == View.VISIBLE) t.web.stopLoading() else if (t.loaded && t.web.url != null) t.web.reload() else { t.loaded = false; loadIfNeeded(t) }
    }

    private fun updateNav() {
        val w = current?.web
        backBtn.alpha = if (w != null && w.canGoBack()) 1f else 0.35f
        fwdBtn.alpha = if (w != null && w.canGoForward()) 1f else 0.35f
        reloadBtn.setImageResource(if (progress.visibility == View.VISIBLE) R.drawable.ic_close else R.drawable.ic_reload)
    }

    private fun showKeyboard() {
        (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(address, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
    }

    // ---------- back ----------

    fun handleBack() {
        if (customView != null) { leaveFullscreen(); return }
        if (address.hasFocus()) { address.clearFocus(); hideKeyboard(); return }
        val t = current
        if (t != null && t.web.canGoBack()) t.web.goBack() else hide()
    }

    // ---------- menu ----------

    private fun showMenu() {
        val t = current ?: return
        val url = t.web.url ?: t.url
        if (url.isEmpty() || priv) { openMenu(t, false); return }
        act.isSaved(url) { saved -> openMenu(t, saved) }
    }

    /** One row of the app's own menus. */
    private class MItem(val label: String, val on: Boolean? = null, val enabled: Boolean = true, val run: () -> Unit)

    /** A menu in the app's colours, so it matches the light and dark switch (the stock popup can't be themed). */
    private fun showThemedMenu(anchor: View, endAlign: Boolean, items: List<MItem>, title: String? = null, center: Boolean = false) {
        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(6), 0, dp(6))
        var pw: android.widget.PopupWindow? = null
        if (title != null) {
            val tv = android.widget.TextView(context)
            tv.text = title
            tv.setTextColor(mutedC)
            tv.textSize = 13f
            tv.maxLines = 1
            tv.ellipsize = TextUtils.TruncateAt.END
            tv.setPadding(dp(18), dp(8), dp(18), dp(8))
            col.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        items.forEach { it0 ->
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(18), 0, dp(18), 0)
            row.background = ripple(Color.TRANSPARENT)
            val tv = android.widget.TextView(context)
            tv.text = it0.label
            tv.textSize = 16f
            tv.setTextColor(if (it0.enabled) inkC else (mutedC and 0x00FFFFFF) or 0x80000000.toInt())
            row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (it0.on != null) {
                val box = android.widget.TextView(context)
                box.gravity = Gravity.CENTER
                box.textSize = 15f
                val bg = GradientDrawable()
                bg.cornerRadius = dp(6).toFloat()
                if (it0.on) { bg.setColor(accent); box.text = "\u2713"; box.setTextColor(0xFF1B1204.toInt()) }
                else { bg.setColor(Color.TRANSPARENT); bg.setStroke(dp(2), mutedC) }
                box.background = bg
                val lp = LinearLayout.LayoutParams(dp(22), dp(22))
                lp.leftMargin = dp(16)
                row.addView(box, lp)
            }
            row.isEnabled = it0.enabled
            if (it0.enabled) row.setOnClickListener { pw?.dismiss(); it0.run() }
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))
        }
        val scroll = android.widget.ScrollView(context)
        scroll.addView(col)
        val frame = FrameLayout(context)
        val bg = GradientDrawable()
        bg.cornerRadius = dp(14).toFloat()
        bg.setColor(barC)
        bg.setStroke(dp(1), lineC)
        frame.background = bg
        frame.clipToOutline = true
        frame.elevation = dp(8).toFloat()
        frame.addView(scroll)
        val sw = resources.displayMetrics.widthPixels
        val sh = resources.displayMetrics.heightPixels
        val w = minOf(maxOf(dp(230), sw / 4), sw - dp(24))
        frame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(sh - dp(48), View.MeasureSpec.AT_MOST))
        val h = frame.measuredHeight
        val p = android.widget.PopupWindow(frame, w, h, true)
        p.isOutsideTouchable = true
        p.setBackgroundDrawable(null)
        p.elevation = dp(8).toFloat()
        pw = p
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val host = act.window.decorView
        if (center) {
            p.showAtLocation(host, Gravity.CENTER, 0, 0)
        } else {
            var x = if (endAlign) loc[0] + anchor.width - w else loc[0]
            x = x.coerceIn(dp(8), sw - w - dp(8))
            var y = loc[1] + anchor.height + dp(4)
            if (y + h > sh - dp(8)) y = (loc[1] - h - dp(4)).coerceAtLeast(dp(8))
            p.showAtLocation(host, Gravity.NO_GRAVITY, x, y)
        }
    }

    private fun openMenu(t: Tab, saved: Boolean) {
        val url = t.web.url ?: t.url
        val hasPage = url.startsWith("http")
        val items = ArrayList<MItem>()
        items.add(MItem("New tab") { newTab() })
        items.add(MItem("Open in another browser", null, hasPage) { act.openExternal(url, false) })
        items.add(MItem("Copy link", null, hasPage) { act.copyText(url) })
        items.add(MItem("Share", null, hasPage) { act.shareText(url, t.title) })
        if (priv) {
            items.add(MItem("Save to KlickDepot…", null, hasPage) { act.savePrivateLink(url, t.title) })
        } else {
            items.add(MItem(if (saved) "Saved in KlickDepot" else "Save to KlickDepot", null, hasPage && !saved) { act.saveToDepot(url, t.title) })
            items.add(MItem("Read later in KlickDepot", null, hasPage) { act.saveToDepot(url, t.title, true) })
        }
        items.add(MItem("Desktop site", t.desktop) {
            t.desktop = !t.desktop
            t.web.settings.userAgentString = if (t.desktop) desktopUa() else defaultUa
            t.web.reload()
        })
        items.add(MItem("Close this tab") { closeTab(t) })
        items.add(MItem("Close all tabs") { closeAll() })
        if (priv) items.add(MItem("Leave private mode") { leavePrivate(false); act.toast("Private tabs closed and cleared") })
        showThemedMenu(moreBtn, true, items)
    }

    private fun longPress(w: WebView): Boolean {
        val r = w.hitTestResult
        val u = r.extra ?: return false
        if (r.type != WebView.HitTestResult.SRC_ANCHOR_TYPE && r.type != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return false
        if (!u.startsWith("http")) return false
        val items = ArrayList<MItem>()
        items.add(MItem("Open in a new tab") { addTab(u, true) })
        items.add(MItem("Open in another browser") { act.openExternal(u, false) })
        items.add(MItem("Copy link") { act.copyText(u) })
        if (priv) {
            items.add(MItem("Save to KlickDepot…") { act.savePrivateLink(u, "") })
        } else {
            items.add(MItem("Save to KlickDepot") { act.saveToDepot(u, "") })
            items.add(MItem("Read later in KlickDepot") { act.saveToDepot(u, "", true) })
        }
        showThemedMenu(this, false, items, hostOf(u), true)
        return true
    }

    // ---------- web clients ----------

    private fun client(t: Tab) = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val u = request.url
            val scheme = (u.scheme ?: "").lowercase()
            if (scheme == "http" || scheme == "https") { act.ensureLocalNet(u.toString()); return false }
            if (scheme == "kd") {
                if (u.host == "retry") { t.web.loadUrl(t.url) } else if (u.host == "external") { act.openExternal(t.url, false) }
                return true
            }
            if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "javascript") return false
            // other apps (intent:, market:, mailto:, tel: ...) only when the person tapped something
            if (request.hasGesture()) openOtherApp(u.toString())
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (!url.startsWith("data:") && !url.startsWith("about:")) { t.url = url; t.title = "" }
            if (t === current) { showAddress(); updateNav() }
            redrawChips()
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (!url.startsWith("data:") && !url.startsWith("about:")) t.url = url
            if (t === current) { showAddress(); updateNav() }
            saveTabs()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (t === current) updateNav()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            t.url = request.url.toString()
            view.loadDataWithBaseURL(null, errorPage(t.url, why(error.errorCode, error.description?.toString() ?: "")), "text/html", "utf-8", null)
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            t.url = error.url ?: t.url
            view.loadDataWithBaseURL(null, errorPage(t.url, "The site’s security certificate can’t be trusted, so the page wasn’t opened."), "text/html", "utf-8", null)
        }

        override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
            val ctx = ContextThemeWrapper(act, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert)
            val box = LinearLayout(ctx)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(dp(22), dp(8), dp(22), 0)
            val user = EditText(ctx); user.hint = "User name"; user.setSingleLine(true)
            val pass = EditText(ctx); pass.hint = "Password"; pass.setSingleLine(true)
            pass.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            box.addView(user); box.addView(pass)
            AlertDialog.Builder(ctx).setTitle("Sign in to $host").setMessage(realm).setView(box)
                .setPositiveButton("Sign in") { _, _ -> handler.proceed(user.text.toString(), pass.text.toString()) }
                .setNegativeButton("Cancel") { _, _ -> handler.cancel() }
                .setOnCancelListener { handler.cancel() }
                .create().also { it.show(); themeDialog(it) }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // the page's process died: give the tab a fresh WebView at the same address
            val i = tabs.indexOf(t)
            if (i < 0) return true
            val wasCurrent = t === current
            val url = t.url
            closeTabQuiet(t)
            val n = addTab(url, false)
            if (wasCurrent) { select(n); loadIfNeeded(n) }
            return true
        }
    }

    private fun closeTabQuiet(t: Tab) {
        tabs.remove(t)
        content.removeView(t.web)
        t.web.destroy()
        t.chip?.let { row.removeView(it) }
        if (current === t) current = null
    }

    private fun why(code: Int, raw: String): String = when (code) {
        WebViewClient.ERROR_HOST_LOOKUP -> "That address doesn’t exist, or you have no connection."
        WebViewClient.ERROR_CONNECT -> "Nothing answered at that address."
        WebViewClient.ERROR_TIMEOUT -> "The site took too long to answer."
        WebViewClient.ERROR_IO -> "The connection dropped while loading."
        else -> raw.ifEmpty { "The page couldn’t be loaded." }
    }

    private fun errorPage(url: String, why: String): String {
        val ink = if (light) "#181a20" else "#eef1f6"
        val muted = if (light) "#5f6676" else "#98a1b3"
        val bg = if (light) "#f5f3ef" else "#0f1115"
        val card = if (light) "#ffffff" else "#171a21"
        val line = if (light) "#e1ddd3" else "#2a2f3a"
        val u = TextUtils.htmlEncode(url)
        val w = TextUtils.htmlEncode(why)
        return """<html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;font-family:sans-serif;color:$ink;background:$bg}
.c{margin:20px;padding:28px 24px;max-width:460px;width:100%;border-radius:22px;border:1px solid $line;background:$card;text-align:center}
h1{font-size:1.35rem;margin:0 0 10px}
p{color:$muted;line-height:1.5;margin:6px 0}
.u{margin:14px 0;padding:8px 12px;border-radius:12px;border:1px solid $line;color:$muted;font-size:.85rem;overflow-wrap:anywhere}
a{display:block;margin-top:12px;padding:13px;border-radius:12px;font-weight:700;text-decoration:none;color:$ink;border:1px solid $line}
a.p{background:#ffb224;color:#1b1204;border-color:#ffb224}
</style></head><body><div class="c"><h1>Can’t open this page</h1><p>$w</p><div class="u">$u</div>
<a class="p" href="kd://retry">Try again</a><a href="kd://external">Open in another browser</a></div></body></html>"""
    }

    private fun openOtherApp(url: String) {
        try {
            val i = if (url.startsWith("intent:")) Intent.parseUri(url, Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, Uri.parse(url))
            i.addCategory(Intent.CATEGORY_BROWSABLE)
            i.component = null
            i.selector = null
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            act.startActivity(i)
        } catch (e: Exception) {
            act.toast("No app can open that link")
        }
    }

    private fun chrome(t: Tab) = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            if (t !== current) return
            progress.progress = newProgress
            progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
            updateNav()
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (title == null || title.startsWith("data:")) return
            t.title = title
            redrawChips()
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture || tabs.size >= maxTabs) return false
            val n = addTab("", true, WebView(act))
            n.loaded = true
            val transport = resultMsg.obj as WebView.WebViewTransport
            transport.webView = n.web
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) {
            tabs.firstOrNull { it.web === window }?.let { closeTab(it) }
        }

        override fun onShowFileChooser(webView: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean =
            act.chooseFile(callback, params)

        override fun onPermissionRequest(request: PermissionRequest) { request.deny() }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) { callback.invoke(origin, false, false) }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) { callback.onCustomViewHidden(); return }
            customView = view
            customCb = callback
            view.setBackgroundColor(Color.BLACK)
            addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            shell.visibility = View.GONE
            act.setFullscreen(true)
        }

        override fun onHideCustomView() { leaveFullscreen() }

        override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean {
            dialog(url, message, false, null, { result.confirm() }, { result.cancel() })
            return true
        }

        override fun onJsConfirm(view: WebView, url: String, message: String, result: JsResult): Boolean {
            dialog(url, message, true, null, { result.confirm() }, { result.cancel() })
            return true
        }

        override fun onJsPrompt(view: WebView, url: String, message: String, defaultValue: String?, result: JsPromptResult): Boolean {
            val input = EditText(act)
            input.setText(defaultValue ?: "")
            input.setSingleLine(true)
            dialog(url, message, true, input, { result.confirm(input.text.toString()) }, { result.cancel() })
            return true
        }
    }

    /** The system dialogs (sign-in, page alerts) in the app's colours instead of Android's blue. */
    val dialogThemeRes: Int get() = if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert

    fun themeDialog(d: AlertDialog) {
        val bg = android.graphics.drawable.GradientDrawable().also { it.setColor(barC); it.cornerRadius = dp(22).toFloat(); it.setStroke(dp(1), lineC) }
        d.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(bg, dp(8)))
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL).forEach { d.getButton(it)?.setTextColor(accent) }
        d.findViewById<android.widget.TextView>(android.R.id.message)?.setTextColor(mutedC)
        d.findViewById<android.widget.TextView>(resources.getIdentifier("alertTitle", "id", "android"))?.setTextColor(inkC)
        d.findViewById<android.widget.TextView>(android.R.id.title)?.setTextColor(inkC)
    }

    private fun dialog(url: String, message: String, cancelable: Boolean, input: EditText?, ok: () -> Unit, cancel: () -> Unit) {
        val ctx = ContextThemeWrapper(act, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert)
        val b = AlertDialog.Builder(ctx).setTitle(hostOf(url)).setMessage(message)
            .setPositiveButton("OK") { _, _ -> ok() }
            .setOnCancelListener { cancel() }
        if (cancelable) b.setNegativeButton("Cancel") { _, _ -> cancel() }
        if (input != null) {
            val box = FrameLayout(ctx)
            box.setPadding(dp(22), 0, dp(22), 0)
            box.addView(input)
            b.setView(box)
        }
        b.create().also { it.show(); themeDialog(it) }
    }

    private fun leaveFullscreen() {
        val v = customView ?: return
        removeView(v)
        customView = null
        customCb?.onCustomViewHidden()
        customCb = null
        shell.visibility = View.VISIBLE
        act.setFullscreen(false)
    }

    // ---------- saving the tabs, so they are still there after the app is closed ----------

    private fun saveTabs() {
        val arr = JSONArray()
        normalTabs.forEach { if (it.url.startsWith("http")) arr.put(it.url) }
        prefs.edit().putString("tabs", arr.toString()).apply()
    }

    fun restore() {
        try {
            val arr = JSONArray(prefs.getString("tabs", "[]") ?: "[]")
            for (i in 0 until minOf(arr.length(), maxTabs)) addTab(arr.getString(i), false)
            if (normalTabs.isNotEmpty()) {
                val cur = prefs.getInt("cur", 0).coerceIn(0, normalTabs.size - 1)
                select(normalTabs[cur])
                // Android may have closed the app while it was in the background: go back to the browser if that is where we were
                if (prefs.getBoolean("open", false)) show()
            }
        } catch (e: Exception) {
            // a damaged list just means no saved tabs
        }
    }

    fun onPause() {
        (normalTabs + privateTabs).forEach { it.web.onPause() }
        CookieManager.getInstance().flush()
        saveTabs()
    }

    fun onResume() { if (isOpen) current?.web?.onResume() }

    fun destroy() {
        (normalTabs + privateTabs).forEach { it.web.destroy() }
        normalTabs.clear(); privateTabs.clear()
    }
}
