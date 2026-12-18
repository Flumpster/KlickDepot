package app.flump.klickdock

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.text.InputType
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Switch
import android.widget.ProgressBar
import android.widget.TextView
import androidx.webkit.ProfileStore
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject

private const val PRIVATE_PROFILE = "private"

private data class Eng(val key: String, val name: String, val url: String)
private val engines = listOf(
    Eng("ddg", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    Eng("brave", "Brave Search", "https://search.brave.com/search?q=%s"),
    Eng("google", "Google", "https://www.google.com/search?q=%s"),
    Eng("bing", "Bing", "https://www.bing.com/search?q=%s"),
    Eng("startpage", "Startpage", "https://www.startpage.com/do/search?q=%s")
)

/**
 * KlickDock's own tab browser. It sits over the library and keeps its tabs while hidden.
 * Pages here get no bridge to the app. They are ordinary web pages in a WebView.
 */
@SuppressLint("SetJavaScriptEnabled")
class BrowserView(private val act: MainActivity) : FrameLayout(act) {

    private class Tab(val web: WebView) {
        var pageLang: String? = null; var langUrl = ""   // the page's own language (from the page itself) and the address it was read for
        var url: String = ""
        var title: String = ""
        var loaded = false
        var shot: Bitmap? = null   // a small picture of the page, taken when the tab is left, used by the drag card
        var painted = false   // the page has drawn something: until then the view shows the app colour, not a stark white
        var desktop = false
        var chip: LinearLayout? = null
        var label: TextView? = null
        var priv = false
        var closing = false
        @Volatile var blocked = 0
        // a tab a page opened is kept out of sight until its first address has been checked against the pop-up filters
        @Volatile var popupFrom: String? = null
        var popupLink = false
        @Volatile var popupShown = false
        @Volatile var popupHref: String? = null
        var popupOrigin: Tab? = null
        var popupAt = 0L
        @Volatile var lastGood = 0L
        // set when http was moved to https, so a site that can't do https can be offered over http
        var httpOriginal: String? = null
        var upgraded: String? = null
        var bareHttps: String? = null   // the https address made from a name typed without a scheme, and its http twin: a site with no working https gets the same Continue over http page
        var bareHttp: String? = null
        var icon: Bitmap? = null   // the page's own small icon, shown at the start of the address bar
        var iconHost = ""
        var pageBg = 0   // the colour at the bottom left of the page, painted behind the side rail so the gap under its curve matches the page
        // the error page is a built-in page, so reload must load the real address again
        var errorShown = false
        var trace = ""   // the addresses a page load went through, shown in the error details
        var httpTried = ""   // the site the person chose to continue to over http, so a redirect straight back to a broken https isn't offered again in a loop
        var errGen: (() -> String)? = null   // draws the error page again, so a theme change shows at once
        var retries = 0
        @Volatile var errLog = ""
        var googleId = false
        var pendingTitle: String? = null
        // the address a page load started from, before any redirect. A retry starts again from here, like typing it in again does
        @Volatile var firstUrl = ""
    }

    // the normal tabs and the private ones are two separate lists. "tabs" is whichever is showing.
    private val normalTabs = mutableListOf<Tab>()
    private val privateTabs = mutableListOf<Tab>()
    private var tabs: MutableList<Tab> = normalTabs
    private var current: Tab? = null
    private var otherCurrent: Tab? = null
    private var priv = false
    private val prefs = act.getSharedPreferences("browser", Context.MODE_PRIVATE)
    init { Shield.init(act) }
    private var light = false
    val isLight: Boolean get() = light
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
    private lateinit var micBtn: ImageButton
    private lateinit var starBtn: ImageButton
    private lateinit var translateBtn: ImageButton
    private var starSaved = false
    private var starId = ""
    private var starFor = ""
    private lateinit var closeTabBtn: ImageButton
    private var sideTabs = false
    /** A selection handle shaped like a drop, in the accent colour. [hot] is where along its width the point sits, which is where Android puts it under the text. */
    private inner class DropHandle(private val hot: Float) : android.graphics.drawable.Drawable() {
        private val r = dp(9).toFloat()
        private val tip = r * 0.7f
        private val w = (if (hot == 0.5f) 2f * r + dp(2) else 4f * r).toInt()
        private val h = (tip + 2f * r + dp(2)).toInt()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = android.graphics.Path()
        override fun getIntrinsicWidth() = w
        override fun getIntrinsicHeight() = h
        override fun draw(c: Canvas) {
            val b = bounds
            val cx = b.left + b.width() * hot; val cy = b.top + tip + r
            paint.color = accent
            path.reset()
            path.addCircle(cx, cy, r, android.graphics.Path.Direction.CW)
            path.moveTo(cx, b.top.toFloat()); path.lineTo(cx - r * 0.78f, cy - r * 0.62f); path.lineTo(cx + r * 0.78f, cy - r * 0.62f); path.close()
            c.drawPath(path, paint)
        }
        override fun setAlpha(a: Int) { paint.alpha = a }
        override fun setColorFilter(f: android.graphics.ColorFilter?) { paint.colorFilter = f }
        @Suppress("DEPRECATION") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }
    private val address = object : EditText(act) {
        private val selPath = android.graphics.Path()
        private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        init { highlightColor = Color.TRANSPARENT }
        /** Draws the selection highlight with rounded corners in the theme colour (the system one is a plain square block). */
        override fun onDraw(canvas: Canvas) {
            val lay = layout
            val a = selectionStart; val b = selectionEnd
            if (lay != null && a >= 0 && b > a) {
                selPaint.color = (accent and 0x00FFFFFF) or (if (light) 0x55000000 else 0x4D000000)
                selPaint.pathEffect = android.graphics.CornerPathEffect(resources.displayMetrics.density * 5f)
                selPath.reset()
                lay.getSelectionPath(a, b, selPath)
                val box = height - extendedPaddingTop - extendedPaddingBottom
                val voff = if ((gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.CENTER_VERTICAL) maxOf(0, (box - lay.height) / 2) else 0
                canvas.save()
                canvas.translate(compoundPaddingLeft.toFloat(), (extendedPaddingTop + voff).toFloat())
                canvas.drawPath(selPath, selPaint)
                canvas.restore()
            }
            super.onDraw(canvas)
        }
        override fun onSelectionChanged(selStart: Int, selEnd: Int) { super.onSelectionChanged(selStart, selEnd); try { syncAddrBtns() } catch (e: Exception) { }; try { removeCallbacks(editRefresh); if (editPw?.isShowing == true) { hideEditMenuForDrag(); postDelayed(editRefresh, 260) } } catch (e: Exception) { } }
    }
    /** The mic shows while the box is empty or all of it is highlighted, the cross once there is text to clear. */
    private fun syncAddrBtns() {
        if (!::micBtn.isInitialized || !::closeBtn.isInitialized) return
        val t = address.text
        val typing = address.hasFocus()
        val micOn = typing && (t.isNullOrEmpty() || (address.selectionStart == 0 && address.selectionEnd == t.length))
        micBtn.visibility = if (micOn) View.VISIBLE else View.GONE
        closeBtn.visibility = if (typing && !micOn) View.VISIBLE else View.GONE
    }
    private lateinit var addBtn: ImageButton
    private lateinit var downBtn: ImageButton
    private lateinit var layoutBtn: ImageButton
    private lateinit var maskBtn: ImageButton
    private lateinit var backBtn: ImageButton
    private lateinit var fwdBtn: ImageButton
    private lateinit var reloadBtn: ImageButton
    private val engBtn = android.widget.TextView(act)
    private val siteIcon = ImageView(act)   // the page's icon (or a padlock) at the start of the address bar, like Chrome
    private val addrBox = FrameLayout(act)
    private var startView: WebView? = null
    private var startData = ""
    private lateinit var moreBtn: ImageButton
    private lateinit var shareBtn: ImageButton
    // The tab keeps the page engine's own user agent text. Chrome's custom text made nxbrew drop connections on a VPN.
    private val defaultUa: String by lazy { WebSettings.getDefaultUserAgent(act) }
    /** Google's sign-in pages refuse a web view, so only on those pages the tab takes on the Chrome look. */
    private val GOOGLE_ID = setOf("accounts.google.com", "accounts.youtube.com", "myaccount.google.com")

    /** Switches the tab to the Chrome look on Google sign-in pages and back to the plain identity elsewhere. */
    private fun identityFor(t: Tab, url: String) {
        val host = try { Uri.parse(url).host ?: "" } catch (e: Exception) { "" }
        val g = host in GOOGLE_ID
        if (t.googleId == g) return
        t.googleId = g
        val st = t.web.settings
        st.userAgentString = if (g) cleanUa(WebSettings.getDefaultUserAgent(act)) else if (t.desktop) desktopUa() else defaultUa
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) WebSettingsCompat.setUserAgentMetadata(st, if (g) chromeMeta(t.desktop) else UserAgentMetadata.Builder().build()) } catch (e: Exception) { }
    }

    // colours follow the library's light and dark switch
    // private mode has its own violet look, in light and dark
    private val bgC: Int get() = if (priv) (if (light) 0xFFE4DCF3.toInt() else 0xFF1D1630.toInt()) else if (light) 0xFFE8E4DA.toInt() else 0xFF0F1115.toInt()
    private val barC: Int get() = if (priv) (if (light) 0xFFDDD3F2.toInt() else 0xFF2A2140.toInt()) else if (light) 0xFFDCD6C8.toInt() else 0xFF171A21.toInt()
    private val chipC: Int get() = if (priv) (if (light) 0xFFEAE4F7.toInt() else 0xFF3A2F57.toInt()) else if (light) 0xFFF7F5F0.toInt() else 0xFF1E222B.toInt()
    /** Cards and chips in the Shield windows: light beige in the light theme, like the cards in the app's pages. */
    private val cardC: Int get() = if (priv) chipC else if (light) 0xFFF7F5F0.toInt() else chipC
    /** The Shield windows themselves: the same beige as the dialogs in the app's pages. */
    private val sheetC: Int get() = if (priv) (if (light) 0xFFF0ECFA.toInt() else barC) else if (light) 0xFFF2EFE8.toInt() else barC
    private val chipOnC: Int get() = if (priv) (if (light) 0xFFDDD3F2.toInt() else 0xFF4A3D6E.toInt()) else if (light) 0xFFEDE8DC.toInt() else 0xFF2B303C.toInt()
    private val inkC: Int get() = if (priv) (if (light) 0xFF1E1633.toInt() else 0xFFEAE6F7.toInt()) else if (light) 0xFF14161C.toInt() else 0xFFEEF1F6.toInt()
    private val mutedC: Int get() = if (priv) (if (light) 0xFF6A5F8C.toInt() else 0xFFB9AEDB.toInt()) else if (light) 0xFF3A4050.toInt() else 0xFF98A1B3.toInt()
    private val lineC: Int get() = if (priv) (if (light) 0xFFD9D0EE.toInt() else 0xFF3F3460.toInt()) else if (light) 0xFFA89F8A.toInt() else 0xFF2A2F3A.toInt()
    val accent: Int get() = if (priv) (if (light) 0xFF7C4DFF.toInt() else 0xFFB79CFF.toInt()) else if (light) 0xFFD17F00.toInt() else 0xFFFFB224.toInt()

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
        engBtn.gravity = Gravity.CENTER
        engBtn.textSize = 15f
        engBtn.setTypeface(null, android.graphics.Typeface.BOLD)
        engBtn.contentDescription = "Search engine"
        engBtn.setPadding(dp(10), 0, dp(10), 0)
        engBtn.visibility = View.GONE
        engBtn.setOnClickListener { showEngineMenu() }
        fx(engBtn, 14)
        addrBox.addView(engBtn, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START).also { it.setMargins(dp(4), dp(4), 0, dp(4)) })
        siteIcon.scaleType = ImageView.ScaleType.FIT_CENTER
        siteIcon.setPadding(dp(11), dp(11), dp(11), dp(11))
        siteIcon.contentDescription = "Site"
        siteIcon.visibility = View.GONE
        siteIcon.setOnClickListener { address.requestFocus(); showKeyboard() }
        addrBox.addView(siteIcon, FrameLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START))
        shareBtn = icon(R.drawable.ic_share, "Share") { current?.let { t -> val u = t.web.url ?: t.url; if (u.startsWith("http")) act.shareText(u, t.title) } }
        // in the side layout this sits inside the address box and, like Firefox, only shows while typing, to clear the box
        closeBtn = icon(R.drawable.ic_close, "Clear") { address.setText(""); address.requestFocus(); showKeyboard() }
        closeBtn.visibility = View.GONE
        // side layout: closes the current tab, sits at the bottom of the rail above the app icon
        closeTabBtn = icon(R.drawable.ic_close, "Close this tab") { current?.let { closeTab(it) } }
        // voice search, shown while the address bar is active, like Firefox
        micBtn = icon(R.drawable.ic_mic, "Search by voice") { act.listen() }
        micBtn.visibility = View.GONE
        // the star at the end of the address bar: outline saves the page, solid opens its edit window. It gives way to Clear and the mic while typing.
        starBtn = icon(R.drawable.ic_star, "Save to KlickDock") { starTap() }
        starBtn.visibility = View.GONE
        // Translate sits beside the star. It opens the page through Google Translate in the same tab, so nothing is added to the app.
        translateBtn = icon(R.drawable.ic_translate, "Translate this page") { translateTap() }
        translateBtn.visibility = View.GONE
        closeBtn.setPadding(dp(7), dp(7), dp(7), dp(7))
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
        address.gravity = Gravity.CENTER_VERTICAL   // the text sits in the middle of the bar, in line with the icon and buttons
        address.includeFontPadding = false
        address.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        address.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        address.textSize = 15f
        address.setPadding(dp(14), 0, dp(14), 0)
        addrBox.addView(address, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addrBox.bringChildToFront(siteIcon)
        addrBox.bringChildToFront(engBtn)   // it sits on top of the field, so taps reach it
        val editCb = object : android.view.ActionMode.Callback2() {
            // The phone's own floating bar (Search, Translate and so on) is placed from this rectangle, so it is put far off screen where it can't show
            override fun onGetContentRect(mode: android.view.ActionMode, view: View, outRect: android.graphics.Rect) { outRect.set(0, -100000, 1, -99999) }
            // Returning false here makes Android collapse the selection to the end of the text, so the mode is kept alive with an empty menu
            // (a blank custom view keeps it from being cancelled) and the app's own themed menu is shown instead.
            override fun onCreateActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean {
                menu.clear()
                try { mode.customView = View(context) } catch (e: Exception) { }
                if (android.os.SystemClock.uptimeMillis() > noMenuUntil) address.post { showEditMenu() }
                return true
            }
            // Android adds its own items (Search and the like) after the menu was cleared, so they are cleared again here
            override fun onPrepareActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean { menu.clear(); return true }
            override fun onActionItemClicked(mode: android.view.ActionMode, item: android.view.MenuItem) = false
            override fun onDestroyActionMode(mode: android.view.ActionMode) { }
        }
        // the app's own drag handles in the theme colour (Android 10 and up): a drop with its point at the text, the left one hangs under the start, the right one under the end
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            address.setTextSelectHandleLeft(DropHandle(0.75f)); address.setTextSelectHandleRight(DropHandle(0.25f)); address.setTextSelectHandle(DropHandle(0.5f))
        }
        address.customSelectionActionModeCallback = editCb
        address.customInsertionActionModeCallback = editCb
        // Android waits for its smart text selection (a background check of what the word is) before it shows the menu, which is the pause after a double tap
        if (android.os.Build.VERSION.SDK_INT >= 26) address.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP)
        address.ellipsize = TextUtils.TruncateAt.END
        address.hint = "Search or type an address"
        address.setSelectAllOnFocus(true)
        address.setOnEditorActionListener { _, action, ev ->
            if (action == EditorInfo.IME_ACTION_GO || (ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN)) {
                go(address.text.toString())
                true
            } else false
        }
        address.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) { }
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { }
            override fun afterTextChanged(s: android.text.Editable?) {
                syncAddrBtns()
                if (!filling && s != null) {
                    val grew = s.length > prevLen   // prevLen is what the person has typed so far, without the selected filled-in part
                    prevLen = s.length
                    onAddrChanged(s, grew)
                }
            }
        })
        address.setOnFocusChangeListener { _, focused ->
            // the page shrinks and grows as the keyboard comes and goes, and the new strip it uncovers shows the white page background for a frame,
            // so while the address is being typed in the page's own bottom colour is used there instead
            current?.let { t ->
                val w = t.web
                if (focused) {
                    if (t.pageBg != 0 && t.painted) { w.tag = t.pageBg; w.setBackgroundColor(t.pageBg) }
                } else {
                    w.postDelayed({ if (t.painted && !address.hasFocus() && w.tag != Color.WHITE) { w.tag = Color.WHITE; w.setBackgroundColor(Color.WHITE) } }, 600)
                }
                Unit
            }
            if (focused) {
                noMenuUntil = android.os.SystemClock.uptimeMillis() + 150   // no copy/paste menu over the keyboard on the first tap (short, so a double tap shows its menu at once)
                address.setText(current?.url ?: "")
                address.post { address.selectAll(); showKeyboard(); address.postDelayed({ if (address.hasFocus()) showKeyboard() }, 150) }
            } else { hideSuggest(); showAddress() }
            updateNav()   // while typing, back, forward and reload give way to the search engine button, like on a new tab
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
        topRow.addView(strip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        column.addView(topRow, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))   // tabs on top, the address bar under them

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
        shell.addView(railBox, LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.MATCH_PARENT).also { it.bottomMargin = dp(8) })   // lifted a little so the rounded bottom corner and its edge line show fully
        shell.addView(railLine, LinearLayout.LayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT))
        shell.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        addView(shell, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Press and hover feedback laid over a view (a soft wash, clipped to a rounded shape), whatever its background is. */
    private fun fx(v: View, radius: Int = 22): View {
        val mask = GradientDrawable()
        mask.cornerRadius = dp(radius).toFloat()
        mask.setColor(Color.BLACK)
        v.foreground = RippleDrawable(android.content.res.ColorStateList.valueOf(if (light) 0x33000000 else 0x40FFFFFF), null, mask)
        return v
    }

    /** A faint press highlight for the dropdown rows, square so it fills the row. */
    private fun softRipple(): RippleDrawable = RippleDrawable(android.content.res.ColorStateList.valueOf(if (light) 0x14000000 else 0x1FFFFFFF), null, ColorDrawable(Color.BLACK))

    private fun ripple(fill: Int): RippleDrawable {
        val shape = GradientDrawable()
        shape.cornerRadius = dp(12).toFloat()
        shape.setColor(fill)
        val mask = GradientDrawable()
        mask.cornerRadius = dp(12).toFloat()
        mask.setColor(Color.BLACK)
        return RippleDrawable(android.content.res.ColorStateList.valueOf(if (light) 0x22000000 else 0x33FFFFFF), shape, mask)
    }

    private fun syncNavBar() { act.setStatusBar(if (isOpen) barC else null) }

    private fun applyColors() {
        act.setPrivateBars(priv)
        brandIcons.removeAll { it.parent == null }
        brandIcons.forEach { it.setImageResource(brandRes) }
        setBackgroundColor(bgC)
        column.setBackgroundColor(bgC)
        bar.setBackgroundColor(barC)
        strip.setBackgroundColor(barC)
        topRow.setBackgroundColor(barC)
        // the rail's bottom corner is rounded, with a fine edge line that follows the curve (the line is drawn off view on the other sides)
        run {
            val r = dp(22).toFloat()
            val g = GradientDrawable()
            g.setColor(barC); g.setStroke(dp(1), lineC)
            g.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, 0f, 0f)
            val ld = android.graphics.drawable.LayerDrawable(arrayOf(g))
            ld.setLayerInset(0, -dp(3), -dp(3), 0, 0)
            railBox.background = ld
            railLine.visibility = View.GONE
        }
        syncNavBar()
        railDiv.setBackgroundColor(lineC)
        railLine.setBackgroundColor(lineC)
        content.setBackgroundColor(bgC)
        listOf(downBtn, layoutBtn, maskBtn, backBtn, fwdBtn, reloadBtn, moreBtn, shareBtn, addBtn, closeBtn, micBtn, closeTabBtn, starBtn, translateBtn).forEach {
            it.setColorFilter(if (it === starBtn && starSaved) starC else inkC)
            it.background = ripple(0)
        }
        // on phones Share and the private button live in the menu (the mask stays while private mode is on, as the way out and the reminder)
        val narrow = resources.configuration.screenWidthDp < 600
        shareBtn.visibility = if (narrow) View.GONE else View.VISIBLE
        maskBtn.visibility = if (narrow && !priv) View.GONE else View.VISIBLE
        // the mask lights up while private mode is on
        maskBtn.contentDescription = if (priv) "Exit private mode" else "Private mode"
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
        addrBox.background = box
        address.background = null
        progress.progressTintList = android.content.res.ColorStateList.valueOf(accent)
        progress.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0)
        (normalTabs + privateTabs).forEach { val c = if (it.painted) Color.WHITE else bgC; if (it.web.tag != c) { it.web.tag = c; it.web.setBackgroundColor(c) } }   // only when it really changes, setting it again makes a page blink   // pages are drawn on white like in Chrome, a page with no background of its own isn't turned dark
        redrawChips()
        buildStart()
        updateNav()
    }

    private fun showError(view: WebView, t: Tab, gen: () -> String) {
        t.errGen = gen
        view.loadDataWithBaseURL(null, gen(), "text/html", "utf-8", null)
    }

    /** In full screen there is no status bar above the tabs, so they get a little room of their own. */
    fun updateTopGap() {
        val g = if (act.libFull) dp(3) else 0
        if (topRow.paddingTop == g) return
        topRow.setPadding(0, g, 0, 0)
        (topRow.layoutParams as? LinearLayout.LayoutParams)?.let { it.height = dp(42) + g; topRow.layoutParams = it }
    }

    fun setLight(on: Boolean) {
        val changed = light != on
        light = on
        applyColors()
        if (changed) {
            // popups that can't be redrawn in place are closed, so none is left in the old colours
            try { transPw?.dismiss() } catch (e: Exception) { }
            if (menuAgain == null) try { menuPw?.dismiss() } catch (e: Exception) { }
            saveToast?.let { removeView(it); saveToast = null }
        }
        if (changed && sugPw?.isShowing == true) lastSug?.let { showSuggest(it.first, it.second) }   // an open address dropdown is drawn again in the new colours
        if (changed) tabs.forEach { t -> val g = t.errGen; if (g != null) t.web.evaluateJavascript(errThemeJs(), null) }
        // a menu that is open when the look changes is drawn again in the new colours
        val again = menuAgain
        if (changed && again != null && menuPw?.isShowing == true) {
            // swapped in place: no fade out and in, so the change doesn't flicker
            menuQuick = true
            val old = menuPw
            again()   // the new menu goes up first and the old one is taken away after, so the page never shows through in between
            // the old menu stays until the new one has really been drawn (two frames), otherwise the page shows through for a moment and its text flashes
            try { old?.animationStyle = 0; old?.update() } catch (e: Exception) { }
            val ch = android.view.Choreographer.getInstance()
            ch.postFrameCallback { ch.postFrameCallback { ch.postFrameCallback { try { old?.dismiss() } catch (e: Exception) { } } } }
        }
    }
    private var menuPw: android.widget.PopupWindow? = null
    private var menuAgain: (() -> Unit)? = null
    private var menuQuick = false

    // ---------- tabs ----------

    val isOpen: Boolean get() = visibility == View.VISIBLE
    val tabCount: Int get() = normalTabs.size

    fun show() {
        if (tabs.isEmpty()) newTab()
        visibility = View.VISIBLE
        syncNavBar()
        current?.let { loadIfNeeded(it); it.web.onResume() }
        redrawChips()
        prefs.edit().putBoolean("open", true).apply()
    }

    fun hide() {
        hideAf()
        hideSuggest()
        address.clearFocus()
        hideKeyboard()
        if (customView != null) leaveFullscreen()
        if (priv) switchMode(false)   // the library always sees the normal tabs. The private ones wait, hidden.
        visibility = View.GONE
        syncNavBar()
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
        // an empty tab that hasn't been used yet is the new tab. Another one isn't made until it has a page.
        tabs.firstOrNull { it.url.isEmpty() && it.web.url == null }?.let { select(it); return }
        if (tabs.size >= maxTabs) { act.toast("Too many tabs open. Close a few first."); return }
        val t = addTab("", false)
        select(t)
    }

    fun setDesktopDefault(on: Boolean) { prefs.edit().putBoolean("deskdef", on).apply() }

    // ---------- ad blocker ----------
    @Volatile private var adsOn = prefs.getBoolean("adblock", true)
    @Volatile private var adsOff: Set<String> = prefs.getStringSet("adoff", emptySet()) ?: emptySet()
    init { QueryLog.init(act); if (adsOn) { AdBlock.start(act); AdProxy.start(act) } }
    fun adblockOn(): Boolean = adsOn
    fun setAdblock(on: Boolean) { adsOn = on; prefs.edit().putBoolean("adblock", on).apply(); if (on) { AdBlock.start(act); AdProxy.start(act) } else AdProxy.stop() }
    // sites the person turned blocking off for in private tabs. Kept in memory only and gone when private mode ends.
    @Volatile private var privAdsOff: Set<String> = emptySet()
    private fun siteOff(host: String, isPriv: Boolean = false): Boolean {
        val set = if (isPriv) privAdsOff else adsOff
        var h = host.removePrefix("www.")
        while (true) {
            if (h in set) return true
            val d = h.indexOf('.'); if (d < 0) return false
            h = h.substring(d + 1)
        }
    }
    private fun toggleSite(host: String, isPriv: Boolean) {
        val h = host.removePrefix("www.")
        val n = HashSet(if (isPriv) privAdsOff else adsOff)
        if (siteOff(h, isPriv)) {
            // off for this site, maybe through a parent domain: take out every entry that covers it
            var x = h
            while (true) { n.remove(x); val d = x.indexOf('.'); if (d < 0) break; x = x.substring(d + 1) }
        } else n.add(h)
        if (isPriv) privAdsOff = n else { adsOff = n; prefs.edit().putStringSet("adoff", n).apply() }
        AdProxy.clearMarks()   // hosts the proxy was already dropping would stay dropped for minutes, so the page would still look blocked
        // ads that loaded while blocking was off are in the page cache, and a cached copy is served without ever reaching the proxy, so turning blocking back on would still show them
        tabs.firstOrNull()?.web?.clearCache(true)
    }
    private fun reqType(r: WebResourceRequest): Int {
        val ext = (r.url.path ?: "").lowercase().substringAfterLast('.', "")
        val accept = r.requestHeaders["Accept"] ?: ""
        return when {
            ext == "js" || ext == "mjs" -> AdEngine.T_SCRIPT
            ext in setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "avif", "bmp") -> AdEngine.T_IMAGE
            ext == "css" -> AdEngine.T_CSS
            ext in setOf("woff", "woff2", "ttf", "otf") -> AdEngine.T_FONT
            ext in setOf("mp4", "webm", "mp3", "m3u8", "ogg", "m4a", "m4s") -> AdEngine.T_MEDIA
            accept.contains("text/html") -> AdEngine.T_FRAME
            accept.contains("image/") -> AdEngine.T_IMAGE
            accept.contains("text/css") -> AdEngine.T_CSS
            r.requestHeaders["X-Requested-With"] == "XMLHttpRequest" -> AdEngine.T_XHR
            else -> AdEngine.T_XHR or AdEngine.T_SCRIPT or AdEngine.T_OTHER
        }
    }
    /** "Are you human" checks (Cloudflare, hCaptcha, reCAPTCHA, Arkose, GeeTest) never get blocked or hidden. Blocking part of one makes it spin and ask again. */
    private fun humanCheckHost(h: String): Boolean {
        val x = h.lowercase()
        return x == "challenges.cloudflare.com" || x.endsWith(".hcaptcha.com") || x == "hcaptcha.com" || x.endsWith(".arkoselabs.com") ||
            x.endsWith(".funcaptcha.com") || x.endsWith(".geetest.com") || x == "recaptcha.net" || x.endsWith(".recaptcha.net")
    }
    private fun humanCheckUrl(u: Uri): Boolean {
        val h = u.host ?: return false
        if (humanCheckHost(h)) return true
        val path = u.path ?: ""
        if (path.startsWith("/cdn-cgi/")) return true
        val x = h.lowercase()
        return (x == "www.google.com" || x == "www.gstatic.com") && path.startsWith("/recaptcha/")
    }
    /** What a blocked request gets back. It fails like a real network error (as uBlock Origin does), except Google ad scripts, which get a harmless stand-in so pages calling them keep working. */
    /** The Google ad scripts get a harmless stand-in instead of being dropped, because pages call adsbygoogle and googletag straight away. */
    private fun standIn(r: WebResourceRequest): Boolean {
        val path = (r.url.path ?: "").lowercase()
        val host = (r.url.host ?: "").lowercase()
        val accept = r.requestHeaders["Accept"] ?: ""
        val ext = path.substringAfterLast('.', "")
        val adHost = host.contains("googlesyndication") || host.contains("doubleclick") || host.contains("googletagservices") || host.contains("adservice") || path.contains("adsbygoogle") || path.contains("/pagead/")
        return adHost && (ext == "js" || ext == "mjs" || accept.contains("javascript"))
    }
    private fun blockedResponse(r: WebResourceRequest, soft: Boolean = false): WebResourceResponse {
        val u = r.url
        val path = (u.path ?: "").lowercase()
        val host = (u.host ?: "").lowercase()
        val accept = r.requestHeaders["Accept"] ?: ""
        val origin = r.requestHeaders["Origin"]
        val headers = HashMap<String, String>()
        headers["Access-Control-Allow-Origin"] = origin ?: "*"
        if (origin != null) headers["Access-Control-Allow-Credentials"] = "true"
        headers["Cache-Control"] = "no-store"
        val ext = path.substringAfterLast('.', "")
        val adHost = host.contains("googlesyndication") || host.contains("doubleclick") || host.contains("googletagservices") || host.contains("adservice") || path.contains("adsbygoogle") || path.contains("/pagead/")
        // Like uBlock Origin, a blocked request really fails (the page gets a network error, so "blocked" checks and onerror handlers see it).
        // Only the Google ad scripts get a harmless stand-in, because pages call adsbygoogle and googletag straight away. Pop-up pages (soft) keep the empty reply.
        val isScript = ext == "js" || ext == "mjs" || accept.contains("javascript")
        if (!soft && !(adHost && isScript)) return WebResourceResponse("text/plain", "utf-8", null)
        val mime: String
        val body: ByteArray
        when {
            ext == "js" || ext == "mjs" || accept.contains("javascript") -> {
                mime = "application/javascript"
                body = (if (adHost) "(function(){try{window.adsbygoogle=window.adsbygoogle||{push:function(){}};window.googletag=window.googletag||{cmd:[],apiReady:true,pubads:function(){return{}}};}catch(e){}})();" else "/* blocked */").toByteArray()
            }
            ext in setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "avif", "bmp") || (accept.contains("image/") && !accept.contains("text/html")) -> {
                mime = "image/gif"
                body = android.util.Base64.decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7", android.util.Base64.DEFAULT)
            }
            ext == "css" || accept.contains("text/css") -> { mime = "text/css"; body = ByteArray(0) }
            accept.contains("text/html") -> { mime = "text/html"; body = ByteArray(0) }
            ext == "json" -> { mime = "application/json"; body = "{}".toByteArray() }
            else -> { mime = "text/plain"; body = ByteArray(0) }
        }
        return WebResourceResponse(mime, "utf-8", 200, "OK", headers, java.io.ByteArrayInputStream(body))
    }
    /** Do Not Track and Global Privacy Control for pages that look at them, and a lighter fingerprint when that switch is on. */
    private val PRIVACY_JS = "(function(){try{if(!window.kdab)return;var d=function(o,k,v){try{Object.defineProperty(o,k,{get:function(){return v},configurable:true})}catch(e){}};" +
        "if(kdab.dnt(location.hostname)){var dp=function(k,v){try{Object.defineProperty(Navigator.prototype,k,{get:function(){return v},configurable:true})}catch(e){}};dp('doNotTrack','1');dp('globalPrivacyControl',true);}" +
        "if(kdab.fp(location.hostname)){d(navigator,'hardwareConcurrency',4);d(navigator,'deviceMemory',8);" +
        "var n=Math.floor(Math.random()*3)+1;var tdu=HTMLCanvasElement.prototype.toDataURL;HTMLCanvasElement.prototype.toDataURL=function(){try{var c=this.getContext('2d');if(c&&this.width>16&&this.height>16){var p=c.getImageData(0,0,1,1);p.data[0]=(p.data[0]+n)&255;c.putImageData(p,0,0);}}catch(e){}return tdu.apply(this,arguments)};" +
        "var gid=CanvasRenderingContext2D.prototype.getImageData;CanvasRenderingContext2D.prototype.getImageData=function(){var r=gid.apply(this,arguments);try{if(r.data.length>64)r.data[0]=(r.data[0]+n)&255}catch(e){}return r};}" +
        "}catch(e){}})();"
    /** Desktop mode: the page is laid out 1280 wide, the way a desktop browser would. Only the top page of a tab in desktop mode, never the frames inside it. */
    private val DESK_JS = "(function(){try{if(window.top!==window||!window.kdab||!kdab.desk())return;var fix=function(){var h=document.head||document.documentElement;if(!h)return;var m=document.querySelector('meta[name=viewport]');if(!m){m=document.createElement('meta');m.name='viewport';h.appendChild(m)}if(m.content!=='width=1280')m.content='width=1280'};fix();var o=new MutationObserver(fix);o.observe(document,{childList:true,subtree:true,attributes:true,attributeFilter:['content']});setTimeout(function(){o.disconnect()},8000)}catch(e){}})();"
    private val CHROME_JS = "try{if(!window.chrome)window.chrome={app:{isInstalled:false},runtime:{}}}catch(e){}"
    private val AD_JS = "(function(){try{if(!location.hostname)return;function go(){if(document.getElementById('kd-ab'))return;var c=window.kdab?kdab.css(location.hostname):'';if(!c)return;var s=document.createElement('style');s.id='kd-ab';s.textContent=c;document.documentElement.appendChild(s)}if(document.documentElement)go();else{var o=new MutationObserver(function(){if(document.documentElement){o.disconnect();go()}});o.observe(document,{childList:true})}}catch(e){}})();"

    /** The page sees the same user agent Chrome sends: no "wv", no Version/4.0, the frozen device part and a Chrome/NNN.0.0.0 version. */
    private fun cleanUa(ua: String): String {
        val v = Regex("Chrome/(\\d+)").find(ua)?.groupValues?.get(1) ?: "124"
        // Chrome on a tablet leaves "Mobile" out of the user agent
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$v.0.0.0 " + (if (isTablet()) "" else "Mobile ") + "Safari/537.36"
    }

    private fun isTablet(): Boolean = resources.configuration.smallestScreenWidthDp >= 600

    /** The real version of the installed Chrome engine, like 131.0.6778.135, the way Chrome itself reports it in the client hints. */
    private fun engineFullVersion(): String = try { WebViewCompat.getCurrentWebViewPackage(act)?.versionName?.takeIf { Regex("\\d+\\.\\d+\\.\\d+\\.\\d+").matches(it) } } catch (e: Exception) { null } ?: (chromeMajor() + ".0.0.0")

    private fun chromeMajor(): String = Regex("Chrome/(\\d+)").find(defaultUa)?.groupValues?.get(1) ?: "124"

    /** Desktop mode keeps the same real identity as always (Android, this device) in Chrome's tablet form, so Cloudflare's checks see nothing made up. The desktop layout comes from a wide viewport instead. */
    private fun desktopUa(): String =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${chromeMajor()}.0.0.0 Safari/537.36"

    /** Makes the tab look like Chrome to sites. Google's sign-in refuses a web view, and tells by the X-Requested-With header (our package name), the client hint brands (Android WebView) and a missing window.chrome. */
    private fun chromeLike(w: WebView) {
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) WebSettingsCompat.setRequestedWithHeaderOriginAllowList(w.settings, emptySet()) } catch (e: Exception) { }
    }

    /** The client hints of a Chrome of this engine's version, used on Google sign-in pages. */
    private fun chromeMeta(desktop: Boolean): UserAgentMetadata {
        val m = chromeMajor()
        val full = engineFullVersion()
        fun b(n: String, v: String, f: String) = UserAgentMetadata.BrandVersion.Builder().setBrand(n).setMajorVersion(v).setFullVersion(f).build()
        // Chrome makes up the odd brand and the order of the three from the version number, so the list is built the same way
        val seed = m.toIntOrNull() ?: 124
        val gc = listOf(" ", "(", ":", "-", ".", "/", ")", ";", "=", "?", "_")
        val gv = listOf("8", "99", "24")[seed % 3]
        val ord = listOf(intArrayOf(0, 1, 2), intArrayOf(0, 2, 1), intArrayOf(1, 0, 2), intArrayOf(1, 2, 0), intArrayOf(2, 0, 1), intArrayOf(2, 1, 0))[seed % 6]
        val brands = arrayOfNulls<UserAgentMetadata.BrandVersion>(3)
        brands[ord[0]] = b("Not" + gc[seed % 11] + "A" + gc[(seed + 1) % 11] + "Brand", gv, "$gv.0.0.0")
        brands[ord[1]] = b("Chromium", m, full)
        brands[ord[2]] = b("Google Chrome", m, full)
        return UserAgentMetadata.Builder()
            .setBrandVersionList(brands.filterNotNull())
            .setFullVersion(full)
            .setPlatform("Android")
            .setPlatformVersion(Build.VERSION.RELEASE + ".0.0")
            .setMobile(!desktop && !isTablet())
            .setArchitecture("")
            .setBitness(UserAgentMetadata.BITNESS_DEFAULT)
            .setModel(Build.MODEL)
            .build()
    }

    /** One unused page engine is made a moment after the app starts, so the first link doesn't wait for it. */
    private var spare: WebView? = null
    fun prewarm() { if (spare == null) spare = WebView(act) }

    private fun addTab(url: String, activate: Boolean, existing: WebView? = null): Tab {
        val w = existing ?: spare?.also { spare = null } ?: WebView(act)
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
        t.desktop = prefs.getBoolean("deskdef", true)
        s.userAgentString = if (t.desktop) desktopUa() else defaultUa
        chromeLike(w)
        s.mediaPlaybackRequiresUserGesture = true
        if (!priv) {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, !Shield.thirdOff)
        } else {
            try {
                val cm = ProfileStore.getInstance().getOrCreateProfile(PRIVATE_PROFILE).cookieManager
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(w, !Shield.thirdOff)
            } catch (e: Exception) { }
        }
        applySafe(w)
        w.tag = bgC; w.setBackgroundColor(bgC)
        // sites are shown as they are: no forced dark mode on top of them
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) WebSettingsCompat.setAlgorithmicDarkeningAllowed(w.settings, false) } catch (e: Exception) { }
        w.visibility = View.GONE
        w.addJavascriptInterface(object {
            @JavascriptInterface
            fun css(host: String): String = if (adsOn && !humanCheckHost(host) && !siteOff(host, t.priv)) AdBlock.css(host) else ""
            @JavascriptInterface
            fun js(host: String): String = if (adsOn && !humanCheckHost(host) && !siteOff(host, t.priv)) AdBlock.js(host) else "[]"
            @JavascriptInterface
            fun desk(): Boolean = t.desktop
            @JavascriptInterface
            fun dnt(host: String): Boolean = Shield.dntOn && !humanCheckHost(host)
            @JavascriptInterface
            fun fp(host: String): Boolean = Shield.fpOn && !humanCheckHost(host)
            @JavascriptInterface
            fun proc(host: String): String = if (adsOn && !humanCheckHost(host) && !siteOff(host, t.priv)) AdBlock.proc(host) else "[]"
            @JavascriptInterface
            fun wall(host: String): Boolean = adsOn && !humanCheckHost(host) && !siteOff(host, t.priv)
        }, "kdab")
        // the page can only say that a login field was tapped or a login form was sent. It never gets a password back.
        w.addJavascriptInterface(object {
            @JavascriptInterface
            fun focus(kind: String) { act.runOnUiThread { onFormFocus(t, kind) } }
            @JavascriptInterface
            fun submit(user: String, pass: String) { act.runOnUiThread { onFormSubmit(t, user.take(300), pass.take(300)) } }
        }, "kdpw")
        // the check frames of Cloudflare and hCaptcha get no app bridge, so nothing in them looks different from Chrome
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, "try{delete window.kdab;delete window.kdpw}catch(e){}", setOf("https://challenges.cloudflare.com", "https://*.hcaptcha.com")) } catch (e: Exception) { }
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, AF_JS, setOf("*")) } catch (e: Exception) { }
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, AD_JS, setOf("*")) } catch (e: Exception) { }
        // uBlock Origin style scriptlets run before the page's own scripts
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, ScriptletJs.JS, setOf("*")) } catch (e: Exception) { }
        // walls that say "ads blocker detected" are taken off the page by what they say, whatever their class names are
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, WallJs.JS, setOf("*")) } catch (e: Exception) { }
        // a real Chrome has window.chrome, Google's sign-in page looks for it
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, CHROME_JS, setOf("https://accounts.google.com", "https://accounts.youtube.com", "https://myaccount.google.com")) } catch (e: Exception) { }
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, PRIVACY_JS, setOf("*")) } catch (e: Exception) { }
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, DESK_JS, setOf("*")) } catch (e: Exception) { }
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) WebViewCompat.addDocumentStartJavaScript(w, ProcJs.JS, setOf("*")) } catch (e: Exception) { }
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
        if (t.url.isNotEmpty()) t.web.loadUrl(cleanUrl(t, t.url))
    }

    private fun privacyHeaders(): Map<String, String> = if (Shield.dntOn) mapOf("DNT" to "1", "Sec-GPC" to "1") else emptyMap()

    private fun applySafe(w: WebView) {
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) WebSettingsCompat.setSafeBrowsingEnabled(w.settings, Shield.safeOn) } catch (e: Exception) { }
    }

    /** Applies the Shield switches that need a change on tabs that are already open. */
    private fun applyShield() {
        (normalTabs + privateTabs).forEach { applySafe(it.web); try { CookieManager.getInstance().setAcceptThirdPartyCookies(it.web, !Shield.thirdOff) } catch (e: Exception) { } }
        try { val cm = ProfileStore.getInstance().getOrCreateProfile(PRIVATE_PROFILE).cookieManager; privateTabs.forEach { cm.setAcceptThirdPartyCookies(it.web, !Shield.thirdOff) } } catch (e: Exception) { }
    }

    /** The address a page load should really use: tracking parameters taken out and plain http moved to https. */
    private fun cleanUrl(t: Tab, u: String): String {
        var x = u
        identityFor(t, u)
        t.httpOriginal = null; t.upgraded = null
        if (Shield.stripOn) Shield.stripTracking(x)?.let { x = it; Shield.count(Shield.PARAMS) }
        if (Shield.httpsOn) Shield.upgrade(x)?.let { t.httpOriginal = x; t.upgraded = it; x = it; Shield.count(Shield.HTTPS) }
        return x
    }

    /** A small picture of the page as it looks now, kept for the tab drag card (a hidden tab can't be drawn later). */
    private fun snap(t: Tab) {
        try {
            if (t.web.width > 0 && t.web.height > 0 && t.web.visibility == View.VISIBLE && t.painted) {
                val sc = dp(200).toFloat() / t.web.width
                val bmp = Bitmap.createBitmap(dp(200), (t.web.height * sc).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                val cv = Canvas(bmp); cv.scale(sc, sc); t.web.draw(cv)
                t.shot = bmp
            }
        } catch (e: Throwable) { }
    }

    private fun select(t: Tab) {
        hideAf()
        current?.let { if (it !== t) snap(it) }
        t.shot?.recycle(); t.shot = null   // the tab you are on is drawn live, its saved picture isn't needed
        current = t
        tabs.forEach { it.web.visibility = if (it === t) View.VISIBLE else View.GONE }
        if (isOpen) loadIfNeeded(t)
        t.web.onResume()
        t.web.requestFocus()
        shell.setBackgroundColor(t.pageBg)
        refreshStar()
        progress.visibility = View.INVISIBLE
        showAddress()
        updateNav()
        redrawChips()
        if (!priv) prefs.edit().putInt("cur", tabs.indexOf(t)).apply()
    }

    /** The tab shrinks and fades away first, so closing it can be seen. Then the page behind it changes. */
    private fun closeTab(t: Tab) {
        if (t.closing) return
        val chip = t.chip
        if (chip == null || !chip.isAttachedToWindow) { closeTabNow(t); return }
        t.closing = true
        chip.animate().cancel()
        chip.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(150).withEndAction { closeTabNow(t) }.start()
    }

    // ---------- pop-up tabs ----------

    /** True when the address is one the pop-up filters block. A page's script opening a tab for another site is also blocked when that site is a known ad address. */
    private fun popupAllowed(t: Tab, url: String): Boolean {
        val from = t.popupFrom ?: return true
        val host = AdEngine.hostOf(url)
        if (host.isEmpty()) return true
        if (AdEngine.registrable(host) == AdEngine.registrable(from)) return true
        if (AdBlock.shouldBlock(url, from, AdEngine.T_POPUP)) return false
        // a tab a real link opened starts at that link's address. When a click opens some other site, a script on the page did it.
        if (t.popupLink && !t.popupShown) {
            val hh = t.popupHref?.takeIf { it.startsWith("http") }?.let { AdEngine.hostOf(it) } ?: ""
            if (hh.isEmpty() || AdEngine.registrable(hh) != AdEngine.registrable(host)) return false
        }
        if (!t.popupLink && AdBlock.shouldBlock(url, from, AdEngine.T_SCRIPT)) return false
        return true
    }

    /** Called for every main page address of a tab a page opened. Returns true when it was blocked and the tab is being closed. */
    private fun popupCheck(t: Tab, url: String): Boolean {
        if (t.popupFrom == null || !url.startsWith("http")) return false
        if (popupAllowed(t, url)) {
            if (!t.popupShown) { t.popupShown = true; t.popupOrigin?.lastGood = System.currentTimeMillis(); post { showPopup(t) } }
            return false
        }
        post { killPopup(t) }
        return true
    }

    private fun showPopup(t: Tab) {
        if (!tabs.contains(t)) return
        t.popupShown = true
        t.chip?.visibility = View.VISIBLE
        select(t)
    }

    private fun killPopup(t: Tab) {
        if (!tabs.contains(t)) return
        t.popupFrom = null
        val origin = t.popupOrigin
        val href = t.popupHref?.takeIf { it.startsWith("http") }
        val at = t.popupAt
        closeTabNow(t, true)
        // some sites use the first tap on a link for an ad and drop the link itself. If nothing opened or loaded because of the tap, the link is opened for you.
        if (origin != null && href != null && t.popupLink) postDelayed({
            if (tabs.contains(origin) && origin.lastGood < at && tabs.size < maxTabs) {
                origin.lastGood = System.currentTimeMillis()
                addTab(cleanUrl(origin, href), true).loaded = true
            }
        }, 900)
        Shield.count(Shield.POPUPS)
        act.toast("Blocked a pop-up")
    }

    private fun popupTimeout(t: Tab) {
        if (t.popupFrom == null || t.popupShown || !tabs.contains(t)) return
        if (t.popupLink) showPopup(t) else killPopup(t)
    }

    private fun closeTabNow(t: Tab, quiet: Boolean = false) {
        val i = tabs.indexOf(t)
        if (i < 0) return
        val wasCurrent = current === t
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
        if (wasCurrent) {
            select(tabs[minOf(i, tabs.size - 1)])
            // the page behind dips and comes back, so the change is seen
            content.animate().cancel()
            content.alpha = 0.25f
            content.animate().alpha(1f).setDuration(180).start()
        } else redrawChips()
        saveTabs()
        notifyTabs()
        if (!quiet) act.toast(if (tabs.size == 1) "Tab closed. 1 tab open" else "Tab closed. " + tabs.size + " tabs open")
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

    /** Closes every tab, normal and private, for "Delete everything". */
    fun wipeTabs() {
        leavePrivate()
        closeAll()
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
        // the lock was just passed, so the private folder's pins can go to the new tab page, if the setting is on
        act.js("try{__privStart()}catch(e){}")
    }

    /** Closes every private tab and wipes what they left. */
    fun leavePrivate(hideIfNoTabs: Boolean = false) {
        if (!priv && privateTabs.isEmpty()) return
        address.clearFocus()
        hideKeyboard()
        if (priv) switchMode(false)
        try { ProfileStore.getInstance().getProfile(PRIVATE_PROFILE)?.let { it.cookieManager.removeAllCookies(null); it.webStorage.deleteAllData() } } catch (e: Exception) { }
        privateTabs.toList().forEach { content.removeView(it.web); it.web.stopLoading(); it.web.destroy() }
        privateTabs.clear(); privAdsOff = emptySet(); privStartData = ""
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
        tabs.forEach { t -> t.chip?.let { row.addView(it, chipParams(sideMode())); sizeChip(t, sideMode()) } }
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
        fx(x, 15)
        x.setOnClickListener { closeTab(t) }
        x.background = null
        chip.addView(x, LinearLayout.LayoutParams(dp(30), dp(30)))
        chip.setOnClickListener { select(t) }
        attachTabDrag(chip, t)
        t.chip = chip
        t.label = label
        row.addView(chip, chipParams(sideMode()))
        sizeChip(t, sideMode())
        redrawChips()
    }

    /** Hold a tab for a moment and drag it along the strip (top layout) or down the rail (side layout) to reorder. The others slide out of the way, and the row scrolls by itself when the tab is held near an end. */
    private fun attachTabDrag(chip: View, t: Tab) {
        val slop = android.view.ViewConfiguration.get(act).scaledTouchSlop
        var downRaw = 0f; var downRawOther = 0f; var curRaw = 0f
        var dragging = false
        var scrollAtLift = 0
        var from = 0; var to = 0
        // pulling a tab out of the strip towards the page turns it into a preview card, dropped on the page it opens that site here
        var card: View? = null
        var cardHeight = dp(190)
        fun cardW() = dp(170)
        fun cardH() = cardHeight
        fun showCard() {
            val decor = act.window.decorView as ViewGroup
            val box = LinearLayout(act); box.orientation = LinearLayout.VERTICAL
            box.background = roundBg(sheetC, 16, accent)
            box.elevation = dp(14).toFloat()
            box.setPadding(dp(6), dp(6), dp(6), dp(8))
            // the picture has the same shape as the page area, so it looks like the page shrunk down
            val ref = current?.web?.takeIf { it.width > 0 && it.height > 0 }
            val ratio = if (ref != null) ref.height.toFloat() / ref.width else if (width > 0 && height > 0) height.toFloat() / width else 1.4f
            val imgW = cardW() - dp(12)
            val imgH = (imgW * ratio).toInt().coerceIn(dp(60), dp(320))
            cardHeight = imgH + dp(6) + dp(8) + dp(30)
            val img = ImageView(act); img.scaleType = ImageView.ScaleType.CENTER_CROP
            img.background = roundBg(bgC, 12)
            img.clipToOutline = true
            try {
                var bmp: Bitmap? = null
                if (t === current && t.web.width > 0 && t.web.height > 0) {
                    val sc = dp(200).toFloat() / t.web.width
                    bmp = Bitmap.createBitmap(dp(200), (t.web.height * sc).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    val cv = Canvas(bmp); cv.scale(sc, sc); t.web.draw(cv)
                } else bmp = t.shot
                if (bmp != null) img.setImageBitmap(bmp)
            } catch (e: Throwable) { }
            box.addView(img, LinearLayout.LayoutParams(imgW, imgH))
            val ttl = t.title.ifEmpty { hostOf(t.url).ifEmpty { "New tab" } }
            val tv = txt(act, ttl, 12.5f, inkC, true); tv.maxLines = 1; tv.ellipsize = TextUtils.TruncateAt.END
            tv.setPadding(dp(4), dp(6), dp(4), 0)
            box.addView(tv)
            box.scaleX = 0.6f; box.scaleY = 0.6f; box.alpha = 0f
            box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(140).start()
            decor.addView(box, FrameLayout.LayoutParams(cardW(), cardH()))
            card = box
        }
        fun moveCard(rx: Float, ry: Float) {
            val c = card ?: return
            val loc = IntArray(2); (act.window.decorView).getLocationOnScreen(loc)
            c.x = rx - loc[0] - cardW() / 2f
            c.y = ry - loc[1] - cardH() / 2f
        }
        fun dropCard() { val c = card ?: return; card = null; c.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(120).withEndAction { (c.parent as? ViewGroup)?.removeView(c) }.start() }
        val wanted = HashMap<View, Float>()   // where each neighbour was last sent, so a slide is only started when its target really changes
        fun axisProp() = if (sideMode()) View.TRANSLATION_Y else View.TRANSLATION_X
        fun start(x: View) = if (sideMode()) x.top else x.left
        fun size(x: View) = if (sideMode()) x.height else x.width
        fun scrollNow() = if (sideMode()) rail.scrollY else strip.scrollX
        fun chips(): List<View?> = tabs.map { it.chip }
        // how far the dragged tab is from where it was picked up: the finger's travel plus what the row scrolled under it
        fun travel() = (curRaw - downRaw) + (scrollNow() - scrollAtLift)
        // the space between neighbouring tabs
        fun gap(): Int {
            val c = chips()
            val x = c.getOrNull(0); val y = c.getOrNull(1)
            return if (x != null && y != null) start(y) - (start(x) + size(x)) else 0
        }
        // the others move out of the way, nothing is added to or taken out of the row while the finger is down, so the touch is never lost
        fun update(animate: Boolean) {
            val c = chips()
            val g = gap()
            // like Chrome: a neighbour slides across once the dragged tab's front edge reaches the middle of it
            // the dragged tab can't leave the row: it stops at the first and last places
            val all = chips()
            val firstV = all.firstOrNull { it != null }; val lastV = all.lastOrNull { it != null }
            val tr = if (firstV != null && lastV != null) travel().coerceIn((start(firstV) - start(chip)).toFloat(), (start(lastV) + size(lastV) - start(chip) - size(chip)).toFloat()) else travel()
            val lead = start(chip) + tr
            val trail = lead + size(chip)
            var target = from
            var j = from + 1
            while (j < c.size) { val v = c[j]; if (v != null && trail > start(v) + size(v) / 2f) { target = j; j++ } else break }
            if (target == from) {
                j = from - 1
                while (j >= 0) { val v = c[j]; if (v != null && lead < start(v) + size(v) / 2f) { target = j; j-- } else break }
            }
            to = target
            axisProp().set(chip, tr)
            val shift = (size(chip) + g).toFloat()
            c.forEachIndexed { j, v ->
                if (v == null || j == from) return@forEachIndexed
                val want = if (j > from && j <= to) -shift else if (j < from && j >= to) shift else 0f
                if ((wanted[v] ?: 0f) != want) {
                    wanted[v] = want
                    if (animate) v.animate().setDuration(120).let { an -> if (sideMode()) an.translationY(want) else an.translationX(want) }.start()
                    else axisProp().set(v, want)
                }
            }
        }
        // scrolls the strip or rail while the finger sits near its start or end, faster the closer to the edge
        val scroller = object : Runnable {
            override fun run() {
                if (!dragging) return
                val sd = sideMode()
                val vp: View = if (sd) rail else strip
                val loc = IntArray(2); vp.getLocationOnScreen(loc)
                val vpStart = (if (sd) loc[1] else loc[0]).toFloat()
                val vpSize = (if (sd) vp.height else vp.width).toFloat()
                val rel = curRaw - vpStart
                val zone = dp(64).toFloat()
                var dx = 0
                if (rel < zone) dx = -(dp(14) * ((zone - rel) / zone).coerceIn(0.1f, 1f)).toInt()
                else if (rel > vpSize - zone) dx = (dp(14) * ((rel - (vpSize - zone)) / zone).coerceIn(0.1f, 1f)).toInt()
                if (dx != 0) {
                    val before = scrollNow()
                    if (sd) rail.scrollBy(0, dx) else strip.scrollBy(dx, 0)
                    if (scrollNow() != before) update(true)
                }
                chip.postOnAnimation(this)
            }
        }
        val lift = Runnable {
            from = tabs.indexOf(t)
            if (from < 0) return@Runnable
            to = from
            wanted.clear()
            dragging = true
            scrollAtLift = scrollNow()
            chip.isPressed = false
            var p: android.view.ViewParent? = chip.parent
            while (p != null) { p.requestDisallowInterceptTouchEvent(true); p = p.parent }
            row.clipChildren = false; row.clipToPadding = false
            chip.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            chip.translationZ = dp(10).toFloat()
            chip.animate().scaleX(1.07f).scaleY(1.07f).setDuration(110).start()
            chip.postOnAnimation(scroller)
        }
        chip.setOnTouchListener { v, e ->
            val sd = sideMode()
            val raw = if (sd) e.rawY else e.rawX
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRaw = raw; curRaw = raw; downRawOther = if (sd) e.rawX else e.rawY
                    dragging = false
                    v.postDelayed(lift, 380)
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging) {
                        if (Math.abs(raw - downRaw) > slop || Math.abs((if (sd) e.rawX else e.rawY) - downRawOther) > slop) v.removeCallbacks(lift)
                        false
                    } else {
                        curRaw = raw
                        val away = (if (sd) e.rawX else e.rawY) - downRawOther
                        val thr = dp(if (sd) 90 else 64).toFloat()
                        if (card == null && away > thr) {
                            // out of the strip: the others settle back, the tab becomes a card
                            to = from
                            wanted.clear()
                            tabs.forEachIndexed { j, x -> if (j != from) x.chip?.animate()?.setDuration(120)?.let { an -> if (sd) an.translationY(0f) else an.translationX(0f) }?.start() }
                            chip.animate().alpha(0f).setDuration(100).start()
                            showCard()
                        } else if (card != null && away < thr * 0.55f) {
                            dropCard()
                            chip.animate().alpha(1f).setDuration(100).start()
                        }
                        if (card != null) moveCard(e.rawX, e.rawY) else update(true)
                        true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(lift)
                    if (dragging && card != null) {
                        // dropped on the page: that tab becomes the one shown, the tab you were on is left alone, and the card flings back into the tab's place
                        dragging = false
                        v.removeCallbacks(scroller)
                        val drop = e.actionMasked == MotionEvent.ACTION_UP
                        tabs.forEach { x -> if (x.chip !== chip) x.chip?.let { cv -> cv.animate().cancel(); cv.translationX = 0f; cv.translationY = 0f } }
                        chip.animate().cancel(); chip.translationX = 0f; chip.translationY = 0f; chip.scaleX = 1f; chip.scaleY = 1f; chip.translationZ = 0f
                        val c = card
                        card = null
                        if (c != null) {
                            val dl = IntArray(2); (act.window.decorView).getLocationOnScreen(dl)
                            val cl = IntArray(2); chip.getLocationOnScreen(cl)
                            val tx = cl[0] - dl[0] + chip.width / 2f - cardW() / 2f
                            val ty = cl[1] - dl[1] + chip.height / 2f - cardH() / 2f
                            c.animate().x(tx).y(ty).scaleX(chip.width.toFloat() / cardW()).scaleY(chip.height.toFloat() / cardH())
                                .setDuration(230).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
                                .alpha(0.35f).withEndAction { chip.alpha = 1f; (c.parent as? ViewGroup)?.removeView(c) }.start()
                        } else chip.alpha = 1f
                        if (drop && t !== current) { select(t); loadIfNeeded(t) }
                        true
                    } else if (dragging) {
                        dragging = false
                        v.removeCallbacks(scroller)
                        // the tab settles into its new slot, then the order is changed for real and the row is drawn again
                        val c = chips()
                        val g = gap()
                        var land = 0f
                        if (to > from) for (j in from + 1..to) c.getOrNull(j)?.let { land += size(it) + g }
                        else if (to < from) for (j in to until from) c.getOrNull(j)?.let { land -= size(it) + g }
                        val moveTo = to; val moveFrom = from
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140).let { an -> if (sd) an.translationY(land) else an.translationX(land) }.withEndAction {
                            c.forEach { x -> x?.animate()?.cancel(); x?.translationX = 0f; x?.translationY = 0f; x?.scaleX = 1f; x?.scaleY = 1f; x?.translationZ = 0f }
                            if (moveTo != moveFrom && moveFrom in tabs.indices) {
                                val tab = tabs.removeAt(moveFrom)
                                tabs.add(moveTo.coerceIn(0, tabs.size), tab)
                                saveTabs()
                                if (addBtn.parent === row) row.removeView(addBtn)
                                tabs.forEach { x -> x.chip?.let { cv -> row.removeView(cv); row.addView(cv, chipParams(sideMode())) } }
                                redrawChips()
                            }
                        }.start()
                        true
                    } else false
                }
                else -> false
            }
        }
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
        syncNavBar()
        (row.parent as? ViewGroup)?.removeView(row)
        listOf(downBtn, layoutBtn, maskBtn, backBtn, fwdBtn, addrBox, reloadBtn, moreBtn, shareBtn, closeBtn, micBtn, starBtn, translateBtn, closeTabBtn, rail, railDiv).forEach { (it.parent as? ViewGroup)?.removeView(it) }
        bar.removeAllViews()
        railBox.removeAllViews()
        // phones: Share and Private move into the menu (see applyColors and openMenu) and under 400dp the buttons are slimmer, so the address gets room
        val slim = resources.configuration.screenWidthDp < 400
        val bw = if (slim) 38 else 44
        val bp = if (slim) dp(7) else dp(10)
        listOf(layoutBtn, maskBtn, backBtn, fwdBtn, reloadBtn, moreBtn, shareBtn).forEach { it.setPadding(bp, bp, bp, bp) }
        val btn = { LinearLayout.LayoutParams(dp(bw), dp(44)) }
        val wide = resources.configuration.screenWidthDp >= 720
        layoutBtn.setImageResource(if (side) R.drawable.ic_layout_top else R.drawable.ic_layout_side)
        layoutBtn.contentDescription = if (side) "Tabs on top" else "Tabs on the side"
        val addr = LinearLayout.LayoutParams(0, dp(40), 1f).also { it.setMargins(dp(4), 0, dp(4), 0) }
        topRow.visibility = if (side) View.GONE else View.VISIBLE
        railBox.visibility = if (side) View.VISIBLE else View.GONE
        railLine.visibility = View.GONE
        if (side) {
            bar.addView(backBtn, btn()); bar.addView(fwdBtn, btn()); bar.addView(maskBtn, btn()); bar.addView(reloadBtn, btn())
            bar.addView(addrBox, addr); addrBox.addView(closeBtn, FrameLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)); addrBox.addView(micBtn, FrameLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)); addrBox.addView(starBtn, FrameLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)); addrBox.addView(translateBtn, FrameLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END).also { it.rightMargin = dp(40) })
            bar.addView(shareBtn, btn()); if (wide) bar.addView(layoutBtn, btn()); bar.addView(moreBtn, btn())
            railBox.setPadding(0, dp(12), 0, dp(12))
            row.orientation = LinearLayout.VERTICAL
            row.gravity = Gravity.CENTER_HORIZONTAL
            row.setPadding(0, 0, 0, 0)
            rail.isVerticalScrollBarEnabled = false
            rail.isVerticalFadingEdgeEnabled = true
            rail.setFadingEdgeLength(dp(32))
            railBox.addView(downBtn, LinearLayout.LayoutParams(dp(48), dp(48)).also { it.bottomMargin = dp(8) })
            rail.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            railBox.addView(rail, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            railBox.addView(closeTabBtn, LinearLayout.LayoutParams(dp(44), dp(44)).also { it.topMargin = dp(8); it.gravity = Gravity.CENTER_HORIZONTAL })
            val appIcon = android.widget.ImageView(act)
            appIcon.setImageResource(brandRes); brandIcons.add(appIcon)
            appIcon.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            appIcon.isClickable = false
            railBox.addView(appIcon, LinearLayout.LayoutParams(dp(40), dp(40)).also { it.topMargin = dp(8) })
        } else {
            railBox.setPadding(0, 0, 0, 0)
            bar.addView(backBtn, btn()); bar.addView(fwdBtn, btn()); bar.addView(maskBtn, btn()); bar.addView(reloadBtn, btn())
            bar.addView(addrBox, addr); addrBox.addView(closeBtn, FrameLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)); addrBox.addView(micBtn, FrameLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)); addrBox.addView(starBtn, FrameLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)); addrBox.addView(translateBtn, FrameLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END).also { it.rightMargin = dp(40) })
            bar.addView(shareBtn, btn()); if (wide) bar.addView(layoutBtn, btn()); bar.addView(moreBtn, btn())
            topRow.addView(downBtn, 0, LinearLayout.LayoutParams(dp(44), dp(42)).also { it.setMargins(dp(2), 0, dp(2), 0) })
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(6), 0, dp(6), 0)
            strip.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        // both sets of tabs, so the ones in the other mode (normal or private) are not left half in the old layout
        (normalTabs + privateTabs).forEach { t ->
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

    // ---- address bar suggestions (library links and visited pages, library only in private tabs) ----
    private val suggest = AddrSuggest().also { it.loadVisited(prefs.getString("visited", "") ?: "") }
    private var sugPw: android.widget.PopupWindow? = null
    private var filling = false
    private var prevLen = 0
    private var visSavePending = false

    fun setSuggest(json: String) { suggest.setLibrary(json) }

    private fun saveVisitedSoon() {
        if (visSavePending) return
        visSavePending = true
        content.postDelayed({ visSavePending = false; prefs.edit().putString("visited", suggest.visitedJson()).apply() }, 5000)
    }

    private fun hideSuggest() { try { sugPw?.dismiss() } catch (e: Exception) { }; sugPw = null }

    private fun onAddrChanged(e: android.text.Editable, grew: Boolean) {
        if (!address.hasFocus()) { hideSuggest(); return }
        val q = e.toString()
        if (q.isBlank() || q.length > 200) { hideSuggest(); return }
        val withVis = current?.priv != true
        // like Firefox: finish the site name while typing, with the added part selected so the next key replaces it.
        // Done a moment later, once the keyboard has finished placing the cursor, so every key behaves the same.
        if (grew && !q.contains(' ')) {
            address.post {
                val t = address.text
                if (address.hasFocus() && t.toString() == q && address.selectionStart == q.length && address.selectionEnd == q.length) {
                    val suf = suggest.complete(q, withVis)
                    if (!suf.isNullOrEmpty()) {
                        filling = true
                        try { t.append(suf); android.text.Selection.setSelection(t, q.length, t.length) } finally { filling = false }
                    }
                }
            }
        }
        showSuggest(q, withVis)
    }

    private var lastSug: Pair<String, Boolean>? = null
    private var transPw: android.widget.PopupWindow? = null
    /** Where the address dropdown goes: the whole bar on a phone, exactly the width of the address box on bigger screens. */
    private fun sugGeom(): Triple<View, Int, Int> {
        val phoneW = resources.configuration.screenWidthDp < 600
        val anchor: View = if (phoneW && bar.width > 0) bar else addrBox
        val w = if (anchor === bar) bar.width else addrBox.width.coerceAtLeast(dp(240)) + dp(16)
        return Triple(anchor, w, if (anchor === bar) 0 else -dp(8))
    }
    private var sugWatch = false
    /** The address box grows or shrinks while typing (the buttons beside it hide), so an open dropdown follows its width. */
    private fun watchSuggestWidth() {
        if (sugWatch) return
        sugWatch = true
        addrBox.addOnLayoutChangeListener { _, l, _, r, _, ol, _, oldR, _ ->
            if (r - l != oldR - ol) {
                val pw = sugPw
                if (pw != null && pw.isShowing) { val (a, w, ox) = sugGeom(); try { pw.update(a, ox, dp(8), w, ViewGroup.LayoutParams.WRAP_CONTENT) } catch (e: Exception) { } }
            }
        }
    }
    private fun showSuggest(q: String, withVis: Boolean) {
        lastSug = q to withVis
        val hits = suggest.list(q, withVis, 5)
        if (hits.isEmpty()) { hideSuggest(); return }
        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(4), 0, dp(4))
        hits.forEachIndexed { i, h ->
            if (i > 0) col.addView(View(context).also { it.setBackgroundColor(lineC); it.alpha = 0.35f }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).also { it.leftMargin = dp(60) })
            val host = hostOf(h.url)
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(12), dp(8), dp(4), dp(8))
            row.background = softRipple()
            // a tile with the site's letter, in the colour the library gives that link
            val tile = android.widget.TextView(context)
            val hue = hueByUrl[h.url] ?: hueByHost[host] ?: (((host.hashCode() % 360) + 360) % 360f)
            tile.text = (host.firstOrNull { it.isLetterOrDigit() } ?: 'K').uppercase()
            tile.gravity = Gravity.CENTER; tile.textSize = 16f; tile.setTypeface(null, android.graphics.Typeface.BOLD); tile.setTextColor(Color.WHITE)
            tile.background = GradientDrawable().also { it.cornerRadius = dp(10).toFloat(); it.setColor(Color.HSVToColor(floatArrayOf(hue, if (light) 0.71f else 0.60f, if (light) 0.59f else 0.75f))) }
            row.addView(tile, LinearLayout.LayoutParams(dp(36), dp(36)).also { it.rightMargin = dp(12) })
            val txt = LinearLayout(context)
            txt.orientation = LinearLayout.VERTICAL
            val t1 = android.widget.TextView(context)
            t1.text = if (h.title.isNotBlank() && !h.title.startsWith("data:")) h.title else host
            t1.textSize = 15f; t1.setTextColor(inkC); t1.maxLines = 1; t1.ellipsize = TextUtils.TruncateAt.END
            val t2 = android.widget.TextView(context)
            t2.text = h.url.removePrefix("https://").removePrefix("http://").removePrefix("www.")
            t2.textSize = 12.5f; t2.setTextColor(accentInk); t2.maxLines = 1; t2.ellipsize = TextUtils.TruncateAt.END
            txt.addView(t1); txt.addView(t2)
            row.addView(txt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            // the arrow puts the address in the bar to carry on typing, without opening it
            val fill = ImageButton(context)
            fill.setImageResource(R.drawable.ic_fill); fill.setColorFilter(mutedC); fill.background = softRipple()
            fill.contentDescription = "Use this address"
            fill.setOnClickListener {
                val u = h.url.removePrefix("https://").removePrefix("www.")
                address.setText(u); address.setSelection(u.length)
            }
            // the copy icon sits to the left of the arrow and puts the full address on the clipboard
            val cp = ImageButton(context)
            cp.setImageResource(R.drawable.ic_copy); cp.setColorFilter(mutedC); cp.background = softRipple()
            cp.contentDescription = "Copy this address"
            cp.setOnClickListener {
                (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("", h.url))
                flash("Copied")
            }
            row.addView(cp, LinearLayout.LayoutParams(dp(44), dp(44)))
            row.addView(fill, LinearLayout.LayoutParams(dp(44), dp(44)))
            row.setOnClickListener { hideSuggest(); go(h.url) }
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        // like Chrome, the last row searches for what is typed
        col.addView(View(context).also { it.setBackgroundColor(lineC); it.alpha = 0.35f }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).also { it.leftMargin = dp(60) })
        val sr = LinearLayout(context)
        sr.orientation = LinearLayout.HORIZONTAL; sr.gravity = Gravity.CENTER_VERTICAL
        sr.setPadding(dp(12), dp(8), dp(16), dp(8)); sr.background = softRipple()
        val si = ImageView(context); si.setImageResource(R.drawable.ic_search); si.setColorFilter(mutedC)
        sr.addView(si, LinearLayout.LayoutParams(dp(36), dp(36)).also { it.rightMargin = dp(12) }.also { si.setPadding(dp(7), dp(7), dp(7), dp(7)) })
        val st = android.widget.TextView(context)
        st.text = "Search for \u201c" + q.trim() + "\u201d"; st.textSize = 15f; st.setTextColor(inkC); st.maxLines = 1; st.ellipsize = TextUtils.TruncateAt.END
        sr.addView(st, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sr.setOnClickListener { hideSuggest(); go(act.searchUrl.replace("%s", Uri.encode(q.trim()))) }
        col.addView(sr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val frame = FrameLayout(context)
        val bg = GradientDrawable()
        bg.cornerRadius = dp(14).toFloat(); bg.setColor(if (!priv) chipC else sheetC); bg.setStroke(dp(1), lineC)   // the address bar's own colour
        frame.background = bg
        frame.clipToOutline = true
        frame.elevation = dp(8).toFloat()
        frame.addView(col)
        watchSuggestWidth()
        val (anchor, w, ox) = sugGeom()
        val open = sugPw
        val keep = sugHolder
        if (open != null && open.isShowing && keep != null) {
            // typing: the rows are swapped inside the same popup, so nothing closes and opens again (that flickered)
            keep.removeAllViews(); keep.addView(frame)
            try { open.update(anchor, ox, dp(8), w, ViewGroup.LayoutParams.WRAP_CONTENT) } catch (e: Exception) { }
            return
        }
        try { open?.dismiss() } catch (e: Exception) { }
        val holder = FrameLayout(context)
        holder.setPadding(dp(8), dp(2), dp(8), dp(10))
        holder.addView(frame)
        sugHolder = holder
        val np = android.widget.PopupWindow(holder, w, ViewGroup.LayoutParams.WRAP_CONTENT, false)   // not focusable, so the keyboard and typing stay put
        np.setBackgroundDrawable(null)
        np.animationStyle = 0
        np.isOutsideTouchable = false
        np.inputMethodMode = android.widget.PopupWindow.INPUT_METHOD_NOT_NEEDED
        sugPw = np
        try { np.showAsDropDown(anchor, ox, dp(8)) } catch (e: Exception) { sugPw = null }   // dp(8) is a small gap under the bar
    }
    private var sugHolder: FrameLayout? = null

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

    /** The library sends its logo and the pinned links (oldest pinned first) for the new-tab page. */
    fun setStart(json: String) { startData = json; buildStart() }

    /** The private folder's pinned links, sent after the lock is passed on entering private mode, only when the setting is on. They are never kept. */
    private var privStartData = ""
    fun setStartPriv(json: String) { privStartData = json; if (priv) buildStart() }

    private fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)

    @android.annotation.SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun buildStart() {
        if (startData.isEmpty() && startView == null) return
        val sv = startView ?: WebView(act).also { v ->
            v.settings.javaScriptEnabled = true
            v.settings.allowFileAccess = false
            v.settings.allowContentAccess = false
            v.isVerticalScrollBarEnabled = false
            v.visibility = View.GONE
            v.addJavascriptInterface(object {
                @android.webkit.JavascriptInterface fun open(u: String) { post { if (u.startsWith("http")) go(u) } }
                @android.webkit.JavascriptInterface fun hold(id: String, u: String, t: String, l: Double, tp: Double, r: Double, b: Double) {
                    post {
                        // the tile's box (page pixels are dp) in screen pixels, so the menu opens right beside it
                        val loc = IntArray(2); startView?.getLocationOnScreen(loc)
                        val d = resources.displayMetrics.density
                        pinMenu(id, u, t, android.graphics.Rect(loc[0] + (l * d).toInt(), loc[1] + (tp * d).toInt(), loc[0] + (r * d).toInt(), loc[1] + (b * d).toInt()))
                    }
                }
                @android.webkit.JavascriptInterface fun shield() { post { current?.let { showShield(it) } } }
            }, "KDStart")
            content.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            startView = v
        }
        sv.setBackgroundColor(bgC)
        var logo = ""; val tiles = StringBuilder()
        try {
            val o = org.json.JSONObject(if (startData.isEmpty()) "{}" else startData)
            logo = o.optString("logo")
            // the white tile of the logo becomes a card colour in dark mode so it sits in the theme
            if (!light || priv) logo = logo.replace("fill=\"#fff\"", "fill=\"" + hex(chipC) + "\"").replace("stroke=\"#dfe3ea\"", "stroke=\"" + hex(lineC) + "\"")
            // private mode shows no saved links (and loads no site icons) unless the private folder's pins were switched on
            val arr = if (priv) ((try { org.json.JSONObject(if (privStartData.isEmpty()) "{}" else privStartData).optJSONArray("pins") } catch (e: Exception) { null }) ?: JSONArray()) else o.optJSONArray("pins") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                val col = Color.HSVToColor(floatArrayOf(e.optDouble("h", 0.0).toFloat(), if (light) 0.71f else 0.60f, if (light) 0.59f else 0.89f))
                val ic = e.optString("i")
                val own = e.optInt("o", 0) == 1
                val inner = if (ic.isNotEmpty()) "<img" + (if (own) " class=\"own\"" else "") + " src=\"" + android.text.Html.escapeHtml(ic) + "\" referrerpolicy=\"no-referrer\" onerror=\"this.remove()\">" else ""
                tiles.append("<a href=\"#\" data-d=\"" + android.text.Html.escapeHtml(e.optString("d")) + "\" data-t=\"" + android.text.Html.escapeHtml(e.optString("t")) + "\" data-u=\"" + android.text.Html.escapeHtml(e.optString("u")) + "\"><i style=\"color:" + hex(col) + "\"><b>" + android.text.Html.escapeHtml(e.optString("c")) + "</b>" + inner + "</i><span>" + android.text.Html.escapeHtml(e.optString("t")) + "</span></a>")
            }
        } catch (ex: Exception) { }
        val html = "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>" +
            "html,body{margin:0;background:" + hex(bgC) + ";color:" + hex(inkC) + ";font-family:sans-serif;-webkit-tap-highlight-color:transparent}" +
            "body{padding:6vh 16px 28px;text-align:center;display:flex;flex-direction:column;align-items:center;min-height:100vh;box-sizing:border-box}" +
            ".br{display:flex;align-items:center;justify-content:center;gap:14px;font-weight:800;font-size:34px;letter-spacing:-.02em;margin:2vh 0 5vh}" +
            ".br svg{width:56px;height:56px}.br em{font-style:normal}.br em b{color:" + hex(accent) + "}" +
            ".g{display:flex;flex-wrap:wrap;justify-content:center;gap:22px 10px;width:100%;max-width:760px;margin:0 auto;overflow:hidden}.g.all{max-height:none!important}" +
            ".sa[hidden]{display:none}.sa{display:inline-flex;align-items:center;gap:8px;margin:26px auto 0;padding:10px 18px;border:0;border-radius:20px;background:transparent;color:" + hex(inkC) + ";font-size:16px}.sa:active{background:" + hex(chipC) + "}.sa svg{width:16px;height:16px;transition:transform .2s}.g.all+.sa svg{transform:rotate(180deg)}" +
            "a{-webkit-touch-callout:none;-webkit-user-select:none;user-select:none}" +
            "a{width:88px;color:" + hex(inkC) + ";text-decoration:none;font-size:13px}" +
            "a i{position:relative;display:grid;place-items:center;width:64px;height:64px;margin:0 auto 8px;border-radius:50%;background:" + hex(chipC) + ";font-style:normal;overflow:hidden}" +
            "a i b{font-size:26px}a i img{position:absolute;width:38px;height:38px;border-radius:9px;object-fit:contain;background:" + hex(chipC) + "}" +
            "a i img.own{width:100%;height:100%;border-radius:0;object-fit:cover}a:active i{box-shadow:0 0 0 2px " + hex(accent) + "}" +
            ".sp{flex:1;min-height:28px}.sh{display:flex;align-items:center;gap:10px;padding:12px 20px;border:1px solid " + hex(lineC) + ";border-radius:24px;background:" + hex(chipC) + ";color:" + hex(inkC) + ";font-size:15px}.sh:active{box-shadow:0 0 0 2px " + hex(accent) + "}" +
            "a span{display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;word-break:break-word}" +
            "</style></head><body><div class=\"br\">" + logo + "<em>Klick<b>Dock</b></em></div><div class=\"g\">" + tiles + "</div>" +
            "<button class=\"sa\" id=\"sa\" hidden><svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2.2\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M6 9l6 6 6-6\"/></svg><span id=\"sat\">Show all</span></button>" +
            "<div class=\"sp\"></div>" +
            "<div class=\"sh\" id=\"sh\" onclick=\"KDStart.shield()\">\uD83D\uDEE1\uFE0F <span id=\"shc\" style=\"display:inline\"></span></div>" +
            "<script>var g=document.querySelector('.g'),sa=document.getElementById('sa'),held=false,tm=0;" +
            "function fit(){var a=g.querySelectorAll('a'),tops=[];g.classList.remove('all');g.style.maxHeight='none';for(var i=0;i<a.length;i++){var t=a[i].offsetTop;if(tops.indexOf(t)<0)tops.push(t)}" +
            "tops.sort(function(x,y){return x-y});if(tops.length>2){g.style.maxHeight=(tops[2]-g.offsetTop-22)+'px';sa.hidden=false}else{sa.hidden=true}document.getElementById('sat').textContent='Show all'}" +
            "fit();window.addEventListener('resize',fit);" +
            "sa.onclick=function(){g.classList.toggle('all');document.getElementById('sat').textContent=g.classList.contains('all')?'Show less':'Show all'};" +
            "g.addEventListener('contextmenu',function(e){e.preventDefault()});" +
            "g.addEventListener('pointerdown',function(e){var a=e.target.closest('a');if(!a)return;held=false;clearTimeout(tm);tm=setTimeout(function(){held=true;var r=a.getBoundingClientRect();KDStart.hold(a.dataset.d,a.dataset.u,a.dataset.t,r.left,r.top,r.right,r.bottom)},520)});" +
            "['pointerup','pointercancel','pointermove'].forEach(function(n){g.addEventListener(n,function(){clearTimeout(tm)})});" +
            "g.addEventListener('click',function(e){var a=e.target.closest('a');if(!a)return;e.preventDefault();if(held){held=false;return}KDStart.open(a.dataset.u)});" +
            "</script></body></html>"
        sv.loadDataWithBaseURL("https://klickdock.invalid/", html, "text/html", "utf-8", null)
        updateNav()   // a blank tab shows this page even when its data arrived after the tab was made
    }

    /** Press and hold on a pinned tile: Edit, Unpin, Share or Delete. */
    private fun pinMenu(id: String, url: String, title: String, box: android.graphics.Rect) {
        if (priv) { showThemedMenu(this, false, listOf(MItem("Share") { act.shareText(url, title) }), at = box); return }
        val q = org.json.JSONObject.quote(id)
        showThemedMenu(this, false, listOf(
            MItem("Edit") { hide(); act.js("try{KD.editLink(" + q + ")}catch(e){}") },
            MItem("Unpin") { act.js("try{KD.unpinLink(" + q + ")}catch(e){}"); act.toast("Unpinned") },
            MItem("Share") { act.shareText(url, title) },
            MItem("Delete") { confirmDelete(id, title.ifEmpty { hostOf(url) }) }
        ), at = box)
    }

    private fun confirmDelete(id: String, name: String) {
        val ctx = ContextThemeWrapper(act, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert)
        val d = AlertDialog.Builder(ctx).setTitle("Delete this link?").setMessage(name)
            .setPositiveButton("Delete") { _, _ -> act.js("try{KD.deleteLink(" + org.json.JSONObject.quote(id) + ")}catch(e){}"); act.toast("Link deleted") }
            .setNegativeButton("Cancel", null).create()
        d.show(); themeDialog(d)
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
        for (r in ArrayList(resizers)) r()
    }

    /** Open windows that size themselves to the screen, so they can follow a rotation. */
    private val resizers = ArrayList<() -> Unit>()
    private fun followScreen(d: android.app.Dialog, size: () -> Unit) {
        resizers.add(size); size()
        d.setOnDismissListener { resizers.remove(size) }
    }

    private fun hostOf(u: String): String = try { Uri.parse(u).host?.removePrefix("www.") ?: u } catch (e: Exception) { u }

    // ---------- address bar ----------

    /** The saved star: the accent, a little softer in light mode where the full amber is harsh. */
    private val starC: Int get() = if (light && !priv) 0xFFE3A94A.toInt() else accent

    private fun paintStar() {
        starBtn.setImageResource(if (starSaved) R.drawable.ic_star_on else R.drawable.ic_star)
        starBtn.setColorFilter(if (starSaved) starC else inkC)
        starBtn.contentDescription = if (starSaved) "Edit this saved link" else "Save to KlickDock"
    }

    /** Asks the library whether this page is saved, and shows the star filled or not. */
    private fun refreshStar(tries: Int = 0) {
        val url = starFor
        if (url.isEmpty() || priv) return
        act.saveInfo(url) { st, id ->
            if (url != starFor) return@saveInfo
            // the library page wasn't ready to answer (just started or busy), so ask again shortly instead of leaving the star unlit
            if (st == "err") { if (tries < 4) starBtn.postDelayed({ refreshStar(tries + 1) }, 700L * (tries + 1)); return@saveInfo }
            val on = st != "none"
            if (on != starSaved || id != starId) { starSaved = on; starId = id; paintStar() }
        }
    }

    /** Google's translated pages refuse every form, which breaks cookie buttons. The click still reaches the site's own code, but the form itself is not sent, so Google's "can't support this form" box never opens. */
    private val TRANSLATE_JS = "(function(){if(window.__kdTr)return;window.__kdTr=1;" +
        "var st=document.createElement('style');st.textContent='#gt-nvframe,iframe[id^=gt-nvframe],.goog-te-banner-frame,#goog-gt-tt{display:none!important;visibility:hidden!important;height:0!important}html,body{top:0!important;margin-top:0!important}';(document.head||document.documentElement).appendChild(st);" +
        "var rm=function(){var f=document.getElementById('gt-nvframe');if(f)f.remove();var h=document.documentElement;if(h.style.marginTop&&h.style.marginTop!=='0px')h.style.setProperty('margin-top','0','important');var b=document.body;if(b&&b.style.top&&b.style.top!=='0px')b.style.setProperty('top','0','important');};rm();" +
        "new MutationObserver(rm).observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['style']});" +
        "window.addEventListener('click',function(e){var b=e.target&&e.target.closest&&e.target.closest('button,input[type=submit],input[type=button],input[type=image]');" +
        "if(!b||!b.form)return;var ty=(b.getAttribute('type')||'submit').toLowerCase();if(ty!=='submit')return;e.preventDefault();},true);" +
        // whatever way a form is sent (Enter, an image button, a script), it is stopped before Google's own handler can see it and open its box
        "var nop=function(e){e.preventDefault();e.stopImmediatePropagation()};window.addEventListener('submit',nop,true);document.addEventListener('submit',nop,true);" +
        "try{HTMLFormElement.prototype.submit=function(){};HTMLFormElement.prototype.requestSubmit=function(){};}catch(x){}})();"

    /** The page's real address, worked out from a translated one (proza-ru.translate.goog becomes proza.ru), or null if the page isn't translated. */
    private fun untranslated(u: String): String? {
        val uri = try { Uri.parse(u) } catch (e: Exception) { return null }
        val h = uri.host ?: return null
        if (!h.endsWith(".translate.goog")) return null
        val orig = h.removeSuffix(".translate.goog").replace("--", "\u0000").replace("-", ".").replace("\u0000", "-")
        val q = (uri.queryParameterNames ?: emptySet()).filter { !it.startsWith("_x_tr_") && it != "googsrc" }
            .joinToString("&") { k -> (uri.getQueryParameters(k)).joinToString("&") { v -> Uri.encode(k) + "=" + Uri.encode(v) } }
        return "https://" + orig + (uri.encodedPath ?: "/") + (if (q.isNotEmpty()) "?$q" else "")
    }

    private fun translateTo(url: String, lang: String) {
        act.toast("Translating with Google Translate")
        go("https://translate.google.com/translate?sl=auto&tl=" + lang + "&u=" + Uri.encode(url))
    }

    /** True only when the page says it is in another language than the phone. No language given, or the same base language (en-GB and en-US match), keeps the button hidden. */
    private fun pageNeedsTranslate(t: Tab?, pageUrl: String): Boolean {
        t ?: return false
        val l = t.pageLang?.takeIf { t.langUrl == pageUrl } ?: return false
        fun base(x: String): String { val b = x.trim().lowercase().replace('_', '-').substringBefore('-'); return when (b) { "iw" -> "he"; "in" -> "id"; "ji" -> "yi"; else -> b } }
        val page = base(l)
        if (page.length < 2 || page == "x" || page == "und") return false
        return page != base(java.util.Locale.getDefault().language)
    }
    /** Reads the page's language (html lang, then the content-language meta, then og:locale) once it has loaded and refreshes the button. */
    private fun readPageLang(t: Tab, view: WebView, url: String) {
        view.evaluateJavascript("(function(){try{var d=document.documentElement,l=d&&d.getAttribute('lang');if(!l){var m=document.querySelector('meta[http-equiv=\"content-language\" i]');l=m&&m.content}if(!l){var o=document.querySelector('meta[property=\"og:locale\"]');l=o&&o.content}var s=(document.body&&document.body.innerText||'').slice(0,3000),L=(s.match(/[A-Za-z\\u00C0-\\u024F]/g)||[]).length,T=[['ja',/[\\u3040-\\u30FF]/g],['zh',/[\\u4E00-\\u9FFF]/g],['ru',/[\\u0400-\\u04FF]/g],['ko',/[\\uAC00-\\uD7AF]/g],['ar',/[\\u0600-\\u06FF]/g],['he',/[\\u0590-\\u05FF]/g],['th',/[\\u0E00-\\u0E7F]/g],['el',/[\\u0370-\\u03FF]/g],['hi',/[\\u0900-\\u097F]/g]],b='',n=0;for(var i=0;i<T.length;i++){var c=(s.match(T[i][1])||[]).length;if(T[i][0]=='ja'&&c>=5){b='ja';n=c;break}if(c>n){n=c;b=T[i][0]}}if(n>=20&&n>L&&(!l||/^en/i.test(l)))return b;return (l||'')+''}catch(e){return ''}})()") { r ->
            val v = (r ?: "").trim().trim('"').trim()
            t.pageLang = v.ifEmpty { null }; t.langUrl = url
            if (t === current) updateNav()
        }
    }
    private fun translateTap() {
        val t = current ?: return
        val url = starFor.ifEmpty { return }
        val lang = java.util.Locale.getDefault().language.ifEmpty { "en" }
        val orig = untranslated(url)
        if (orig == null) { translateTo(url, lang); return }
        // already translated: the same options as Chrome's translate bar
        val cur = try { Uri.parse(url).getQueryParameter("_x_tr_tl") } catch (e: Exception) { null } ?: lang
        val name = java.util.Locale(cur).getDisplayLanguage(java.util.Locale.ENGLISH).ifEmpty { cur }
        val sl = try { Uri.parse(url).getQueryParameter("_x_tr_sl") } catch (e: Exception) { null }
        val from = if (sl.isNullOrEmpty() || sl == "auto") "Detected language" else java.util.Locale(sl).getDisplayLanguage(java.util.Locale.ENGLISH).ifEmpty { sl }
        translatePopup(from + " to " + name, orig, cur)
    }

    /** Like Chrome's translate bar: an icon, "Page translated" with the languages, an Undo button, and the options with icons. */
    private fun translatePopup(sub: String, orig: String, cur: String) {
        var pw: android.widget.PopupWindow? = null
        val soft = (accent and 0x00FFFFFF) or 0x33000000
        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        fun tv(t: String, sz: Float, c: Int, bold: Boolean = false) = android.widget.TextView(context).also { it.text = t; it.textSize = sz; it.setTextColor(c); if (bold) it.setTypeface(null, Typeface.BOLD) }
        fun icon(res: Int, c: Int, pad: Int = 0) = ImageView(context).also { it.setImageResource(res); it.setColorFilter(c); it.setPadding(pad, pad, pad, pad) }
        val head = LinearLayout(context)
        head.orientation = LinearLayout.HORIZONTAL; head.gravity = Gravity.CENTER_VERTICAL; head.setPadding(dp(14), dp(14), dp(12), dp(14))
        val tile = icon(R.drawable.ic_translate, accentInk, dp(9))
        tile.background = GradientDrawable().also { it.cornerRadius = dp(12).toFloat(); it.setColor(soft) }
        head.addView(tile, LinearLayout.LayoutParams(dp(42), dp(42)).also { it.rightMargin = dp(12) })
        val tx = LinearLayout(context); tx.orientation = LinearLayout.VERTICAL
        tx.addView(tv("Page translated", 16f, inkC, true)); tx.addView(tv(sub, 13f, mutedC))
        head.addView(tx, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val undo = tv("Undo", 14f, accentInk, true)
        undo.gravity = Gravity.CENTER; undo.setPadding(dp(14), dp(8), dp(14), dp(8))
        undo.background = GradientDrawable().also { it.cornerRadius = dp(14).toFloat(); it.setColor(soft) }
        undo.setOnClickListener { pw?.dismiss(); go(orig) }
        head.addView(undo)
        col.addView(head)
        fun option(ic: Int, label: String, run: () -> Unit) {
            col.addView(View(context).also { it.setBackgroundColor(lineC); it.alpha = 0.5f }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
            val r = LinearLayout(context)
            r.orientation = LinearLayout.HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL; r.setPadding(dp(14), 0, dp(10), 0)
            r.background = ripple(Color.TRANSPARENT)
            r.addView(icon(ic, accentInk), LinearLayout.LayoutParams(dp(22), dp(22)).also { it.rightMargin = dp(14) })
            r.addView(tv(label, 15f, inkC), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(icon(R.drawable.ic_chevron, mutedC), LinearLayout.LayoutParams(dp(22), dp(22)))
            r.setOnClickListener { pw?.dismiss(); run() }
            col.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))
        }
        option(R.drawable.ic_eye, "Show original") { go(orig) }
        option(R.drawable.ic_globe, "Translate to another language") { translateLanguages(orig, cur) }
        val frame = FrameLayout(context)
        frame.background = GradientDrawable().also { it.cornerRadius = dp(18).toFloat(); it.setColor(sheetC); it.setStroke(dp(1), lineC) }
        frame.clipToOutline = true; frame.elevation = dp(10).toFloat()
        frame.addView(col)
        val sw = resources.displayMetrics.widthPixels
        val w = minOf(dp(320), sw - dp(24))
        frame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val p = android.widget.PopupWindow(frame, w, frame.measuredHeight, true)
        p.isOutsideTouchable = true; p.setBackgroundDrawable(null); p.elevation = dp(10).toFloat()
        pw = p; transPw = p
        val loc = IntArray(2); translateBtn.getLocationOnScreen(loc)
        val x = (loc[0] + translateBtn.width - w).coerceIn(dp(8), sw - w - dp(8))
        p.showAtLocation(act.window.decorView, Gravity.NO_GRAVITY, x, loc[1] + translateBtn.height + dp(6))
    }

    private fun translateLanguages(orig: String, cur: String) {
        val codes = listOf("en", "es", "fr", "de", "it", "pt", "nl", "pl", "ru", "uk", "tr", "ar", "hi", "zh-CN", "ja", "ko")
        showThemedMenu(translateBtn, true, codes.map { c ->
            val n = java.util.Locale.forLanguageTag(c).getDisplayLanguage(java.util.Locale.ENGLISH).ifEmpty { c }
            MItem(n, c == cur) { translateTo(orig, c) }
        }, "Translate to")
    }

    private fun starTap() {
        val t = current ?: return
        val url = starFor.ifEmpty { return }
        if (priv) { act.savePrivateLink(url, t.title); return }
        if (starSaved && starId.isNotEmpty()) { act.editLinkFromBrowser(starId); return }
        act.saveToDock(url, t.title)
        // the save is answered a moment later, so look again after it has landed
        starBtn.postDelayed({ refreshStar() }, 600)
        starBtn.postDelayed({ refreshStar() }, 1500)
    }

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

    /** What the speech recogniser heard: it goes in the address bar and is opened or searched at once. */
    fun voiceResult(text: String) {
        if (text.isBlank()) return
        address.setText(text)
        go(text)
    }

    private fun go(text: String) {
        val u = toUrl(text) ?: return
        val t = current ?: return
        hideSuggest()
        address.clearFocus()
        hideKeyboard()
        val c = cleanUrl(t, u)
        t.url = c
        val bare = !Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(text.trim()) && c.startsWith("https://")
        t.bareHttps = if (bare) c else null
        t.bareHttp = if (bare) "http://" + c.removePrefix("https://") else null
        t.loaded = true
        t.retries = 0
        t.web.loadUrl(c, privacyHeaders())
        act.ensureLocalNet(u)
        showAddress()
        updateNav()
    }

    /** The web address to try again: where the load started, never the error page's own data: address. */
    private fun retryAddr(t: Tab): String = t.firstUrl.takeIf { it.startsWith("http") } ?: t.url

    private fun reloadOrStop() {
        val t = current ?: return
        if (progress.visibility == View.VISIBLE) t.web.stopLoading() else if ((t.errorShown || t.errGen != null) && t.url.startsWith("http")) { t.errorShown = false; t.errGen = null; go(retryAddr(t)) } else if (t.loaded && t.web.url != null) {
            // a real refresh: fetch the page and its pictures again, and show it happening
            reloadBtn.animate().rotationBy(360f).setDuration(450).start()
            progress.progress = 8; progress.visibility = View.VISIBLE
            t.web.settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
            // load the address the same way the address bar does, since that is the path known to work on every site
            t.retries = 0
            t.web.loadUrl(cleanUrl(t, t.web.url ?: t.url), privacyHeaders())
        } else { t.loaded = false; loadIfNeeded(t) }
    }

    private fun curEngine(): Eng = engines.firstOrNull { it.url == act.searchUrl } ?: engines[0]

    // Paste, copy and so on in the app's own menu instead of Android's floating bar
    private fun showEditMenu() {
        hideSuggest()   // the suggestions would sit behind the menu
        val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = try { cm.primaryClip?.getItemAt(0)?.coerceToText(act)?.toString() ?: "" } catch (e: Exception) { "" }
        val a = minOf(address.selectionStart, address.selectionEnd).coerceAtLeast(0)
        val b = maxOf(address.selectionStart, address.selectionEnd).coerceAtLeast(0)
        val items = ArrayList<MItem>()
        // the selection is read again when an item is tapped, because the handles can be dragged while the menu is open
        fun live(): Pair<Int, Int> = minOf(address.selectionStart, address.selectionEnd).coerceAtLeast(0) to maxOf(address.selectionStart, address.selectionEnd).coerceAtLeast(0)
        if (b > a) {
            items.add(MItem("Cut") { val (x, y) = live(); if (y > x) { cm.setPrimaryClip(android.content.ClipData.newPlainText("", address.text.substring(x, y))); address.text.delete(x, y) } })
            items.add(MItem("Copy") { val (x, y) = live(); if (y > x) cm.setPrimaryClip(android.content.ClipData.newPlainText("", address.text.substring(x, y))) })
        }
        items.add(MItem("Paste", null, clip.isNotEmpty()) { val (x, y) = live(); address.text.replace(x, y, clip) })
        if (address.text.isNotEmpty() && !(a == 0 && b == address.text.length)) items.add(MItem("Select all") { address.selectAll() })   // not offered when everything is already selected
        // the menu sits under the middle of the selected text, or the cursor when nothing is selected
        val lay = address.layout
        var box: android.graphics.Rect? = null
        if (lay != null) {
            val xy = IntArray(2); address.getLocationOnScreen(xy)
            val base = xy[0] + address.totalPaddingLeft - address.scrollX
            val x1 = base + lay.getPrimaryHorizontal(a).toInt()
            val x2 = base + lay.getPrimaryHorizontal(b).toInt()
            box = android.graphics.Rect(minOf(x1, x2), xy[1], maxOf(x1, x2), xy[1] + address.height)
        }
        val sig = items.joinToString("|") { it.label + it.enabled }
        editSig = sig
        // whatever edit menu is already up is taken away once the new one is showing, so two can never stack (the phone can ask for the menu again while a handle is dragged)
        val prev: android.widget.PopupWindow? = editPw
        showThemedMenu(address, false, items, null, false, true, box, true)
        editPw = menuPw
        editXY[0] = menuLastXY[0]; editXY[1] = menuLastXY[1]
        if (prev != null && prev !== menuPw) { try { prev.animationStyle = 0; prev.update(); prev.dismiss() } catch (e: Exception) { } }
    }

    // the cut and copy menu follows the selection while the handles are dragged: it is drawn again under the new selection, with the items that fit it
    private var editPw: android.widget.PopupWindow? = null
    private fun refreshEditMenu(): Unit {
        val old: android.widget.PopupWindow? = editPw
        if (old != null && old.isShowing && address.hasFocus()) {
            menuQuick = true
            showEditMenu()
            val np: android.widget.PopupWindow? = editPw
            if (np != null && np !== old) {
                // the menu slides back in under the new selection once the handle is let go
                val v: View = np.contentView
                v.alpha = 0f; v.translationY = -dp(8).toFloat()
                v.animate().alpha(1f).translationY(0f).setDuration(180).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
            }
        }
    }
    // while a handle is being dragged the menu tucks away, like Firefox, and comes back when the selection settles
    private fun hideEditMenuForDrag(): Unit {
        val v: View? = editPw?.contentView
        if (v != null) v.animate().alpha(0f).translationY(-dp(8).toFloat()).setDuration(90).start()
    }
    private val editXY = IntArray(2)
    private var editSig = ""
    private val editRefresh: Runnable = Runnable { refreshEditMenu() }

    private fun showEngineMenu() {
        val cur = curEngine()
        showThemedMenu(engBtn, false, engines.map { e -> MItem(e.name, e.key == cur.key) { act.chooseEngine(e.key, e.url); updateNav() } }, "Search with")
    }

    private fun updateNav() {
        updateTopGap()
        val w = current?.web
        val blank = current != null && current!!.url.isEmpty() && w?.url == null
        val typing = address.hasFocus()
        syncAddrBtns()
        val phone = resources.configuration.screenWidthDp < 600
        maskBtn.visibility = if (phone && (typing || !priv)) View.GONE else View.VISIBLE   // on a phone only the search engine button stays beside the address while typing
        moreBtn.visibility = if (typing) View.GONE else View.VISIBLE   // the menu button steps aside so the address bar gets the room
        val pageUrl = current?.let { t -> listOf(t.web.url, t.url).firstOrNull { it != null && it.startsWith("http") } } ?: ""
        starBtn.visibility = if (!typing && pageUrl.isNotEmpty()) View.VISIBLE else View.GONE
        translateBtn.visibility = if (!typing && pageUrl.isNotEmpty() && !hostOf(pageUrl).startsWith("translate.google") && (hostOf(pageUrl).endsWith(".translate.goog") || pageNeedsTranslate(current, pageUrl))) View.VISIBLE else View.GONE
        translateBtn.setColorFilter(if (hostOf(pageUrl).endsWith(".translate.goog")) accent else inkC)
        if (pageUrl != starFor) { starFor = pageUrl; starSaved = false; starId = ""; paintStar(); refreshStar() }
        siteIcon.visibility = if (!typing && pageUrl.isNotEmpty()) View.VISIBLE else View.GONE
        val ic = current?.let { t -> t.icon?.takeIf { t.iconHost == hostOf(pageUrl) } }
        if (ic != null) { siteIcon.clearColorFilter(); siteIcon.setImageBitmap(ic) }
        else { siteIcon.setImageResource(R.drawable.ic_lock); siteIcon.setColorFilter(if (pageUrl.startsWith("https")) mutedC else 0xFFE5484D.toInt()) }
        val nav = if (blank || typing) View.GONE else View.VISIBLE
        backBtn.visibility = nav; fwdBtn.visibility = nav; reloadBtn.visibility = nav
        engBtn.visibility = if (blank || typing) View.VISIBLE else View.GONE
        startView?.let { sv -> if (blank) { sv.visibility = View.VISIBLE; if (content.indexOfChild(sv) != content.childCount - 1) sv.bringToFront() }   // a new tab's page view can be added after it and hide it, so it is brought up again
            if (blank) { Shield.flush(); val n = Shield.week(); sv.evaluateJavascript("var e=document.getElementById('shc');if(e)e.textContent='" + (if (n == 0L) "Shield is on" else "$n blocked this week") + "'", null) }
             else if (!blank) sv.visibility = View.GONE }
        engBtn.text = curEngine().name.take(1) + "  ▾"
        engBtn.setTextColor(accent)
        engBtn.background = GradientDrawable().also { it.cornerRadius = dp(14).toFloat(); it.setColor(if (light && !priv) 0xFFEFEBE0.toInt() else chipOnC); if (light) it.setStroke(dp(1), lineC) }
        address.setPadding(if (blank || typing) dp(66) else if (siteIcon.visibility == View.VISIBLE) dp(40) else dp(14), 0, if (typing) dp(40) else if (translateBtn.visibility == View.VISIBLE) dp(84) else if (starBtn.visibility == View.VISIBLE) dp(44) else dp(14), 0)
        backBtn.alpha = if (w != null && w.canGoBack()) 1f else 0.35f
        fwdBtn.alpha = if (w != null && w.canGoForward()) 1f else 0.35f
        reloadBtn.setImageResource(if (progress.visibility == View.VISIBLE) R.drawable.ic_close else R.drawable.ic_reload)
    }

    private var noMenuUntil = 0L

    private fun showKeyboard() {
        (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(address, 0)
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
        if (url.isEmpty() || priv) { openMenu(t, "none"); return }
        act.saveState(url) { st -> openMenu(t, st) }
    }

    /** One row of the app's own menus. */
    private class MItem(val label: String, val on: Boolean? = null, val enabled: Boolean = true, val sub: String? = null, val side: String? = null, val picks: List<Int>? = null, val pickCur: Int = 0, val pickRun: ((Int) -> Unit)? = null, val tog: ((Boolean) -> Unit)? = null, val togOn: Boolean = false, val run: () -> Unit)

    /** A menu in the app's colours, so it matches the light and dark switch (the stock popup can't be themed). */
    private fun showThemedMenu(anchor: View, endAlign: Boolean, items: List<MItem>, title: String? = null, center: Boolean = false, keepFocus: Boolean = false, at: android.graphics.Rect? = null, mid: Boolean = false) {
        val col = LinearLayout(context)
        col.orientation = if (mid) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if (mid) col.setPadding(dp(6), 0, dp(6), 0) else col.setPadding(0, dp(6), 0, dp(6))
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
            if (it0.label.startsWith("#")) {
                val h = android.widget.TextView(context)
                h.text = it0.label.substring(1).trim().uppercase()
                h.setTextColor(mutedC); h.textSize = 11.5f; h.typeface = Typeface.DEFAULT_BOLD; h.letterSpacing = 0.08f
                h.setPadding(dp(18), if (col.childCount == 0) dp(4) else dp(12), dp(18), dp(4))
                col.addView(h, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                return@forEach
            }
            if (mid) {
                // the cut and copy menu is one row of words, as wide as the words in it
                val mt = android.widget.TextView(context)
                mt.text = it0.label; mt.textSize = 16f; mt.gravity = Gravity.CENTER
                mt.setTextColor(if (it0.enabled) inkC else (mutedC and 0x00FFFFFF) or 0x80000000.toInt())
                mt.setPadding(dp(16), 0, dp(16), 0)
                mt.background = ripple(Color.TRANSPARENT)
                mt.isEnabled = it0.enabled
                if (it0.enabled) mt.setOnClickListener { pw?.dismiss(); it0.run() }
                col.addView(mt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)))
                return@forEach
            }
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(18), 0, dp(18), 0)
            row.background = ripple(Color.TRANSPARENT)
            val tv = android.widget.TextView(context)
            tv.text = it0.label
            tv.textSize = 16f
            tv.setTextColor(if (it0.enabled) inkC else (mutedC and 0x00FFFFFF) or 0x80000000.toInt())
            if (it0.sub != null) {
                val stack = LinearLayout(context)
                stack.orientation = LinearLayout.VERTICAL
                stack.addView(tv)
                val st = android.widget.TextView(context)
                st.text = it0.sub
                st.textSize = 12.5f
                st.setTextColor(mutedC)
                stack.addView(st)
                row.addView(stack, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            } else row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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
            if (it0.side != null) {
                val sv = android.widget.TextView(context)
                sv.text = it0.side
                sv.textSize = 14f
                sv.setTextColor(accent)
                sv.setPadding(dp(16), 0, 0, 0)
                row.addView(sv)
            }
            if (it0.picks != null) {
                val seg = LinearLayout(context)
                seg.orientation = LinearLayout.HORIZONTAL
                seg.setPadding(dp(3), dp(3), dp(3), dp(3))
                seg.background = GradientDrawable().also { g -> g.cornerRadius = dp(20).toFloat(); g.setColor(cardC); g.setStroke(dp(1), lineC) }
                val cells = ArrayList<ImageView>()
                var cur = it0.pickCur
                fun paintSeg() = cells.forEachIndexed { n, v ->
                    val on = n == cur
                    v.setColorFilter(if (on) accent else mutedC)
                    v.background = if (on) GradientDrawable().also { g -> g.cornerRadius = dp(17).toFloat(); g.setColor((accent and 0x00FFFFFF) or 0x24000000); g.setStroke(dp(1), (accent and 0x00FFFFFF) or 0x8C000000.toInt()) } else null
                }
                it0.picks.forEachIndexed { n, res ->
                    val v = ImageView(context)
                    v.setImageResource(res)
                    v.scaleType = ImageView.ScaleType.CENTER
                    v.setOnClickListener { cur = n; paintSeg(); it0.pickRun?.invoke(n) }
                    cells.add(v)
                    seg.addView(v, LinearLayout.LayoutParams(dp(38), dp(34)).also { lp -> if (n > 0) lp.leftMargin = dp(2) })
                }
                paintSeg()
                row.addView(seg)
            }
            if (it0.tog != null) {
                var on = it0.togOn
                val sw = FrameLayout(context)
                val track = GradientDrawable(); track.cornerRadius = dp(13).toFloat()
                val knob = View(context)
                val kd = GradientDrawable(); kd.shape = GradientDrawable.OVAL; kd.setColor(Color.WHITE); knob.background = kd
                sw.addView(knob, FrameLayout.LayoutParams(dp(20), dp(20)).also { lp -> lp.gravity = Gravity.CENTER_VERTICAL; lp.leftMargin = dp(3) })
                fun paintTog() { track.setColor(if (on) accent else lineC); sw.background = track; knob.translationX = if (on) dp(20).toFloat() else 0f }
                paintTog()
                sw.setOnClickListener { on = !on; paintTog(); it0.tog.invoke(on); pw?.dismiss() }
                row.addView(sw, LinearLayout.LayoutParams(dp(46), dp(26)).also { lp -> lp.leftMargin = dp(14) })
            }
            row.isEnabled = it0.enabled
            if (it0.enabled && it0.picks == null) row.setOnClickListener { pw?.dismiss(); it0.run() }
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (it0.sub != null) 52 else 40)))
        }
        val scroll = android.widget.ScrollView(context)
        scroll.addView(col)
        val frame = FrameLayout(context)
        val bg = GradientDrawable()
        bg.cornerRadius = dp(14).toFloat()
        bg.setColor(sheetC)
        bg.setStroke(dp(1), lineC)
        frame.background = bg
        frame.clipToOutline = true
        frame.elevation = dp(8).toFloat()
        frame.addView(scroll)
        val sw = resources.displayMetrics.widthPixels
        val sh = resources.displayMetrics.heightPixels
        // the cut and copy menu is only as wide as its words, the other menus keep their usual width
        val w = if (mid) { col.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); col.measuredWidth.coerceIn(dp(60), sw - dp(24)) } else minOf(maxOf(dp(230), sw / 4), sw - dp(24))
        frame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(sh - dp(48), View.MeasureSpec.AT_MOST))
        val h = frame.measuredHeight
        val p = android.widget.PopupWindow(frame, w, h, !keepFocus)
        p.isOutsideTouchable = true
        p.setBackgroundDrawable(null)
        p.elevation = dp(8).toFloat()
        if (menuQuick) { p.animationStyle = 0; menuQuick = false }
        pw = p
        menuPw = p
        menuAgain = if (title == null && anchor === moreBtn) { { current?.let { t -> openMenu(t, lastMenuState) } } } else null
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val aw = at?.width() ?: anchor.width
        val ah = at?.height() ?: anchor.height
        if (at != null) { loc[0] = at.left; loc[1] = at.top }
        val host = act.window.decorView
        if (center) {
            p.showAtLocation(host, Gravity.CENTER, 0, 0)
        } else {
            var x = if (endAlign) loc[0] + aw - w else if (at != null && mid) loc[0] + aw / 2 - w / 2 else if (at != null) loc[0] + aw / 2 else loc[0]
            x = x.coerceIn(dp(8), sw - w - dp(8))
            var y = loc[1] + ah + dp(4)
            if (y + h > sh - dp(8)) y = (loc[1] - h - dp(4)).coerceAtLeast(dp(8))
            menuLastXY[0] = x; menuLastXY[1] = y
            val from = menuGlideFrom; menuGlideFrom = null
            if (from != null) {
                // the menu slid from where the old one was, instead of snapping to the new spot
                p.showAtLocation(host, Gravity.NO_GRAVITY, from[0], from[1])
                val fx0 = from[0]; val fy0 = from[1]
                android.animation.ValueAnimator.ofFloat(0f, 1f).also { va ->
                    va.duration = 150
                    va.interpolator = android.view.animation.DecelerateInterpolator()
                    va.addUpdateListener { a -> val t = a.animatedValue as Float; try { if (p.isShowing) p.update((fx0 + (x - fx0) * t).toInt(), (fy0 + (y - fy0) * t).toInt(), -1, -1) } catch (e: Exception) { } }
                    va.start()
                }
            } else p.showAtLocation(host, Gravity.NO_GRAVITY, x, y)
        }
    }
    private val menuLastXY = IntArray(2)
    private var menuGlideFrom: IntArray? = null

    private var saveToast: View? = null
    /** A pill toast in the app's colours: a green tick, the message, and an Edit button inside a thin ring that counts down over 8 seconds. */
    fun editToast(msg: String, id: String) {
        saveToast?.let { removeView(it) }
        val box = LinearLayout(context)
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER_VERTICAL
        box.setPadding(dp(14), dp(8), dp(10), dp(8))
        val bg = GradientDrawable(); bg.cornerRadius = dp(32).toFloat(); bg.setColor(chipC); bg.setStroke(dp(1), lineC)
        box.background = bg
        box.elevation = dp(8).toFloat()
        val tick = android.widget.TextView(context)
        tick.text = "\u2713"; tick.textSize = 13f; tick.typeface = Typeface.DEFAULT_BOLD; tick.gravity = Gravity.CENTER
        tick.setTextColor(0xFF06210F.toInt())
        tick.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(okC) }
        box.addView(tick, LinearLayout.LayoutParams(dp(22), dp(22)).also { it.rightMargin = dp(10) })
        val tv = android.widget.TextView(context)
        tv.text = msg; tv.setTextColor(inkC); tv.textSize = 14.5f
        box.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val div = View(context); div.setBackgroundColor(lineC)
        box.addView(div, LinearLayout.LayoutParams(dp(1), dp(22)).also { it.setMargins(dp(12), 0, dp(6), 0) })
        var progress = 1f
        val ringView = object : View(context) {
            private val pt = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE; it.strokeWidth = dp(2).toFloat() + dp(1) / 2f; it.strokeCap = Paint.Cap.ROUND }
            override fun onDraw(c: Canvas) {
                val inset = pt.strokeWidth / 2f
                val r = RectF(inset, inset, width - inset, height - inset)
                pt.color = lineC; c.drawArc(r, 0f, 360f, false, pt)
                pt.color = accent; c.drawArc(r, -90f, 360f * progress, false, pt)
            }
        }
        val edit = FrameLayout(context)
        edit.addView(ringView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val b = android.widget.TextView(context)
        b.text = "Edit"; b.setTextColor(accentInk); b.textSize = 13.5f; b.typeface = Typeface.DEFAULT_BOLD; b.gravity = Gravity.CENTER
        edit.addView(b, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        fx(edit, 23)
        box.addView(edit, LinearLayout.LayoutParams(dp(46), dp(46)))
        val lp = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        lp.setMargins(dp(14), 0, dp(14), dp(22))
        addView(box, lp)
        saveToast = box
        val anim = android.animation.ValueAnimator.ofFloat(1f, 0f)
        anim.duration = 8000
        anim.interpolator = android.view.animation.LinearInterpolator()
        anim.addUpdateListener { progress = it.animatedValue as Float; ringView.invalidate() }
        val end = Runnable { if (saveToast === box) { saveToast = null; removeView(box) } }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(a: android.animation.Animator) { cancelled = true }
            override fun onAnimationEnd(a: android.animation.Animator) { if (!cancelled) end.run() }
        })
        anim.start()
        edit.setOnClickListener { anim.cancel(); end.run(); act.editLinkFromBrowser(id) }
    }

    private var lastMenuState = "none"
    private fun openMenu(t: Tab, state: String) {
        lastMenuState = state
        val saved = state != "none"
        val url = listOf(t.web.url, t.url).firstOrNull { it != null && it.startsWith("http") } ?: (t.web.url ?: t.url)
        val hasPage = url.startsWith("http")
        val items = ArrayList<MItem>()
        items.add(MItem("# Page") { })
        val shareUrl = if (Shield.stripOn) Shield.stripTracking(url) ?: url else url
        if (priv) {
            items.add(MItem("Save to KlickDock…", null, hasPage) { act.savePrivateLink(url, t.title) })
        } else {
            items.add(MItem(if (saved) "Saved in KlickDock" else "Save to KlickDock", null, hasPage && !saved) { act.saveToDock(url, t.title) })
            if (state == "later") items.add(MItem("Remove from reading list") { act.removeLater(url) })
            else items.add(MItem("Read later in KlickDock", null, hasPage) { act.saveToDock(url, t.title, true) })
        }
        items.add(MItem("Copy link", null, hasPage) { act.copyText(shareUrl) })
        if (resources.configuration.screenWidthDp < 600) items.add(MItem("Share", null, hasPage) { act.shareText(shareUrl, t.title) })
        items.add(MItem("Open in external browser", null, hasPage) { act.openExternal(url, false) })
        items.add(MItem("# Protection") { })
        items.add(MItem("Shield", null, true, if (!adsOn) "Shield is off" else if (t.blocked == 0) "Shield is on" else t.blocked.toString() + " blocked on this page") { showShield(t) })
        if (adsOn) {
            val ph = AdEngine.hostOf(url).ifEmpty { try { Uri.parse(url).host ?: "" } catch (e: Exception) { "" } }
            val off = ph.isNotEmpty() && siteOff(ph, t.priv)
            items.add(MItem("Block ads on this site", !off, ph.isNotEmpty()) { toggleSite(ph, t.priv); act.toast(if (siteOff(ph, t.priv)) "Ads allowed on " + ph.removePrefix("www.") else "Blocking ads on " + ph.removePrefix("www.")); t.web.reload() })
        }
        items.add(MItem("# View") { })
        items.add(MItem("Desktop site", t.desktop) {
            t.desktop = !t.desktop
            t.web.settings.userAgentString = if (t.desktop) desktopUa() else defaultUa
            chromeLike(t.web)
            t.web.reload()
        })
        items.add(MItem(if (act.libFull) "Exit full screen" else "Full screen") { act.toggleLibFull() })
        val themeKeys = listOf("system", "dark", "light")
        items.add(MItem("Theme", picks = listOf(R.drawable.ic_theme_device, R.drawable.ic_theme_dark, R.drawable.ic_theme_light), pickCur = themeKeys.indexOf(if (themeMode == "dark" || themeMode == "light") themeMode else "system"), pickRun = { n ->
            val k = themeKeys[n]
            themeMode = k
            act.js("try{db.settings.theme='" + k + "';persist();applyTheme();}catch(e){}")
        }) { })
        if (resources.configuration.screenWidthDp < 600 && !priv) items.add(MItem("Private mode") { togglePrivate() })
        items.add(MItem("# Tabs") { })
        items.add(MItem("Close this tab") { closeTab(t) })
        items.add(MItem("Close all tabs") { closeAll() })
        if (priv) items.add(MItem("Exit private mode") { leavePrivate(false); act.toast("Private tabs closed and cleared") })
        showThemedMenu(moreBtn, true, items)
    }

    private fun longPress(w: WebView): Boolean {
        val r = w.hitTestResult
        val u = r.extra ?: return false
        if (r.type != WebView.HitTestResult.SRC_ANCHOR_TYPE && r.type != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return false
        if (!u.startsWith("http")) return false
        val items = ArrayList<MItem>()
        items.add(MItem("Open in a new tab") { addTab(u, true) })
        items.add(MItem("Open in external browser") { act.openExternal(u, false) })
        items.add(MItem("Copy link") { act.copyText(u) })
        if (priv) {
            items.add(MItem("Save to KlickDock…") { act.savePrivateLink(u, "") })
        } else {
            items.add(MItem("Save to KlickDock") { act.saveToDock(u, "") })
            items.add(MItem("Read later in KlickDock") { act.saveToDock(u, "", true) })
        }
        showThemedMenu(this, false, items, hostOf(u), true)
        return true
    }

    // ---------- web clients ----------

    /** Sites the person chose to open despite a certificate warning. Kept only until the app closes. */
    private val sslOk = HashSet<String>()

    private var loadingNote = false
    /** While the saved filter lists are read in after start-up, pages wait for them. This says so, again every few seconds until they are ready. */
    private fun noteLoadingLists() {
        if (loadingNote) return
        loadingNote = true
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        lateinit var again: Runnable
        again = Runnable { if (AdBlock.isLoading()) { act.toast("Loading filter lists\u2026"); h.postDelayed(again, 2500) } else loadingNote = false }
        again.run()
    }

    private fun client(t: Tab) = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val u = request.url
            if (request.isForMainFrame && t.popupFrom != null && popupCheck(t, u.toString())) return true
            val scheme = (u.scheme ?: "").lowercase()
            if (scheme == "http" || scheme == "https") {
                if (request.isForMainFrame && request.method == "GET") {
                    val idBefore = t.googleId
                    val c = cleanUrl(t, u.toString())
                    if (c != u.toString() || t.googleId != idBefore) { view.post { view.loadUrl(c) }; return true }
                }
                if (request.isForMainFrame && request.isRedirect) t.trace = (if (t.trace.isEmpty()) t.firstUrl else t.trace) + "  ->  " + u
                act.ensureLocalNet(u.toString())
                return false
            }
            if (scheme == "kd") {
                if (u.host == "retry") { if (u.getQueryParameter("m") != null) t.retries = 0; t.errorShown = false; view.post { t.web.loadUrl(cleanUrl(t, retryAddr(t)), privacyHeaders()) } }
                else if (u.host == "external") { act.openExternal(t.url, false) }
                else if (u.host == "log") { act.saveTextFile("KlickDock-error-log.txt", "KlickDock error log, " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.UK).format(java.util.Date()) + "\n\n" + t.errLog + (if (lastProbe.isNotEmpty()) "\n\n" + lastProbe else "")) }
                else if (u.host == "sslok") { hostOf(t.url).let { if (it.isNotEmpty()) sslOk.add(it) }; view.post { t.web.loadUrl(t.url) } }
                else if (u.host == "http") { Shield.allowHttp(hostOf(t.url)); t.httpTried = hostOf(t.url); val plain = "http://" + t.url.substringAfter("://"); t.httpOriginal = null; t.upgraded = null; t.url = plain; view.post { t.web.loadUrl(plain) } }
                return true
            }
            if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "javascript") return false
            // other apps (intent:, market:, mailto:, tel: ...) only when the person tapped something
            if (request.hasGesture()) openOtherApp(u.toString())
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (request.isForMainFrame) {
                if (!request.isRedirect && request.url.scheme.let { it == "http" || it == "https" }) { t.firstUrl = request.url.toString(); t.trace = "" }
                t.blocked = 0   // a new page starts here, ahead of every request it makes, so the page count can't be wiped late by the page-started callback
                request.url.host?.let { AdProxy.page(it); if (adsOn && !t.priv) QueryLog.add(it.lowercase(), "", false) }   // opening a site as a page always works
                if (t.popupFrom != null && popupCheck(t, request.url.toString())) return blockedResponse(request, true)
                return null
            }
            if (!adsOn) return null
            if (AdBlock.isLoading()) view.post { noteLoadingLists() }
            AdBlock.awaitReady()   // right after start-up the saved lists are still being read in, so the page waits for them and nothing slips through
            val u = request.url.toString()
            if (!u.startsWith("http")) return null
            if (humanCheckUrl(request.url)) return null
            val page = AdEngine.hostOf(t.url)
            if (page.isNotEmpty() && siteOff(page, t.priv)) return null
            val isBlocked = AdBlock.shouldBlock(u, page, reqType(request))
            if (!t.priv) QueryLog.add((request.url.host ?: "").lowercase(), page, isBlocked)
            if (!isBlocked) return null
            t.blocked++
            Shield.count(Shield.ADS)
            // When the whole host is blocked, the request goes on to the app's own proxy, which drops it, so the page gets a real network error.
            val h = request.url.host
            if (h != null && AdProxy.active() && !standIn(request) && AdBlock.shouldBlock(request.url.scheme + "://" + h + "/", page, reqType(request))) {
                if (AdProxy.mark(h)) return null
            }
            return blockedResponse(request)
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            t.painted = true; view.tag = Color.WHITE; view.setBackgroundColor(Color.WHITE)
            if (adsOn) view.evaluateJavascript(AD_JS, null)
            view.postDelayed({
                view.evaluateJavascript("(function(){var e=document.elementFromPoint(4,innerHeight-4);while(e){var c=getComputedStyle(e).backgroundColor;if(c&&c.indexOf('rgba(0, 0, 0, 0)')<0&&c!=='transparent')return c;e=e.parentElement}return ''})()") { res ->
                    val m = Regex("(\\d+)[ ,]+(\\d+)[ ,]+(\\d+)").find(res ?: "")
                    if (m != null) {
                        val c = Color.rgb(m.groupValues[1].toInt().coerceIn(0, 255), m.groupValues[2].toInt().coerceIn(0, 255), m.groupValues[3].toInt().coerceIn(0, 255))
                        t.pageBg = c
                        if (t === current) shell.setBackgroundColor(c)
                    }
                }
            }, 500)
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            t.painted = false; view.tag = bgC; view.setBackgroundColor(bgC)
            if (t === current) hideAf()
            t.lastGood = System.currentTimeMillis()
            if (!url.startsWith("data:") && !url.startsWith("about:")) {
                // the tab keeps its name while a page on the same site loads, so the chip doesn't flick to the address and back
                if (hostOf(url) != hostOf(t.url)) t.title = ""
                t.url = url; t.errorShown = false; t.errGen = null   // a new address is loading, so the old error page is gone
            }
            if (t === current) { showAddress(); updateNav() }
            redrawChips()
        }

        // A page that came from a form post can't be reloaded the usual way. The default answer drops the reload without a sound, so load the address again instead.
        override fun onFormResubmission(view: WebView, dontResend: android.os.Message, resend: android.os.Message) {
            dontResend.sendToTarget()
            val u = view.url
            if (u != null && u.startsWith("http")) view.post { view.loadUrl(u) }
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (view.settings.cacheMode == android.webkit.WebSettings.LOAD_NO_CACHE) view.settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            if (t.popupShown) t.popupFrom = null
            if (adsOn) view.evaluateJavascript(AD_JS, null)
            if (url.contains(".translate.goog/")) view.evaluateJavascript(TRANSLATE_JS, null)
            if (url.startsWith("http")) readPageLang(t, view, url)
            if (url.startsWith("http")) view.postDelayed({ if (t.pageLang == null && t.url.isNotEmpty()) readPageLang(t, view, url) }, 2500)   // pages that fill in their text late
            if (!url.startsWith("data:") && !url.startsWith("about:")) { t.url = url; t.retries = 0 }
            if (!t.priv && (url.startsWith("http://") || url.startsWith("https://"))) { suggest.visit(url, view.title ?: ""); saveVisitedSoon() }
            if (t === current) { showAddress(); updateNav(); refreshStar() }   // the star is checked again once the page has loaded
            saveTabs()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (t === current) updateNav()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            var orig = t.httpOriginal
            if (orig == null) {
                val ru = request.url.toString()
                val typed = t.bareHttp != null && ru == t.bareHttps
                val d = error.description?.toString() ?: ""
                // a site with no working https answers nothing or hangs up. That is the same whether the name was typed, picked from the dropdown or opened from a saved link
                val httpsOnly = error.errorCode == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE || d.contains("EMPTY_RESPONSE") || d.contains("CONNECTION_CLOSED") || d.contains("CONNECTION_RESET")
                if (ru.startsWith("https://") && hostOf(ru) != t.httpTried && (httpsOnly || (typed && (error.errorCode == WebViewClient.ERROR_CONNECT || d.contains("CONNECTION_REFUSED"))))) {
                    orig = if (typed) t.bareHttp else "http://" + ru.removePrefix("https://")
                    t.httpOriginal = orig; t.upgraded = ru
                }
            }
            if (orig != null && request.url.toString() == t.upgraded) {
                t.url = orig
                // this page gets the same details and log as every other error page, it had neither so its check never finished
                val det0 = "Secure connection to " + hostOf(request.url.toString()) + " failed.\nError: " + (error.description?.toString() ?: "") + " (code " + error.errorCode + ")"
                t.errLog = errReport(t, request, error, det0)
                showError(view, t) { errorPage(orig, "KlickDock opens sites over a secure connection first, and this one didn’t answer securely.", "No secure connection", "<a href=\"kd://http\">Continue over http</a>", details = det0) }
                probeSite(view, orig)
                return
            }
            t.url = request.url.toString()
            val whyText = if (request.url.scheme == "https" && hostOf(t.url) == t.httpTried) "This site sends plain http visitors on to https, and its https doesn’t work, so it can’t be opened here." else why(error.errorCode, error.description?.toString() ?: "")
            // a dropped connection while opening a page is often a one-off, so the error page tries again by itself a few times, with a visible countdown
            val transient = error.errorCode == WebViewClient.ERROR_UNKNOWN || error.errorCode == WebViewClient.ERROR_IO || error.errorCode == WebViewClient.ERROR_CONNECT
            val det = AdProxy.noteFor(hostOf(t.url)) + (if (t.trace.contains("->")) "\nRedirects: " + t.trace else "") + "\nError: " + (error.description?.toString() ?: "") + " (code " + error.errorCode + ")" + (if (t.blocked > 0) "\n" + t.blocked + " blocked on this page" else "")
            t.errLog = errReport(t, request, error, det)
            if (transient && request.method == "GET" && t.retries < 3 && hostOf(t.url) != t.httpTried) {
                val secs = intArrayOf(5, 6, 8)[t.retries]
                t.retries++
                t.errorShown = true
                showError(view, t) { errorPage(t.url, whyText, auto = secs, details = det) }
                probeSite(view, t.url)
                return
            }
            t.errorShown = true
            showError(view, t) { errorPage(t.url, whyText, details = det) }
            probeSite(view, t.url)
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            val bad = hostOf(error.url ?: "")
            // a picture, script or frame on the page with a bad certificate must not replace the page. Only the page's own address gets the error screen.
            val pageHost = hostOf(view.url ?: t.url)
            if (bad != pageHost && bad != hostOf(t.url)) { handler.cancel(); return }
            if (bad.isNotEmpty() && sslOk.contains(bad)) { handler.proceed(); return }
            handler.cancel()
            t.url = error.url ?: t.url
            showError(view, t) { errorPage(t.url, "The site’s security certificate can’t be trusted, so the page wasn’t opened.", "Connection not secure", "<a href=\"kd://sslok\">Continue anyway<small>NOT SAFE</small></a>") }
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
        t.shot?.recycle(); t.shot = null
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

    private var lastProbe = ""

    /** Everything about the failed page that helps to find the cause. Goes at the top of the error log. */
    private fun errReport(t: Tab, request: WebResourceRequest, error: WebResourceError, det: String): String {
        val sb = StringBuilder()
        sb.append("PAGE\n")
        sb.append("Failed address: ").append(request.url).append('\n')
        sb.append("Method: ").append(request.method).append("  redirect: ").append(request.isRedirect).append("  tapped by you: ").append(request.hasGesture()).append('\n')
        sb.append("Opened from: ").append(t.firstUrl).append('\n')
        sb.append("Tab address: ").append(t.url).append("  private tab: ").append(t.priv).append("  desktop site: ").append(t.desktop).append('\n')
        sb.append("Moved to https by HTTPS-only: ").append(t.upgraded ?: "no").append("  retries so far: ").append(t.retries).append('\n')
        sb.append("Error: ").append(error.description).append(" (code ").append(error.errorCode).append(")\n")
        sb.append("Extra headers KlickDock adds: ").append(privacyHeaders().entries.joinToString(", ") { it.key + ": " + it.value }.ifEmpty { "none" }).append('\n')
        sb.append("Blocked on this page so far: ").append(t.blocked).append('\n')
        sb.append("\nSETTINGS\n")
        sb.append("Shield: ").append(if (adsOn) "on" else "off").append("  proxy: ").append(if (AdProxy.active()) "on" else "off").append('\n')
        sb.append("HTTPS-only: ").append(Shield.httpsOn).append("  strip tracking: ").append(Shield.stripOn).append("  Do Not Track/GPC: ").append(Shield.dntOn)
            .append("  block 3rd-party cookies: ").append(Shield.thirdOff).append("  reduce fingerprinting: ").append(Shield.fpOn).append("  safe browsing: ").append(Shield.safeOn).append('\n')
        sb.append(det.lines().filter { it.startsWith("Shield proxy") }.joinToString("\n")).append('\n')
        sb.append("\nDEVICE\n")
        val ver = try { act.packageManager.getPackageInfo(act.packageName, 0).versionName } catch (e: Throwable) { "?" }
        sb.append("KlickDock ").append(ver).append("  Android ").append(android.os.Build.VERSION.RELEASE).append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")  ")
            .append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL).append('\n')
        sb.append("WebView: ").append(try { WebViewCompat.getCurrentWebViewPackage(act)?.let { it.packageName + " " + it.versionName } } catch (e: Throwable) { null } ?: "?").append('\n')
        sb.append("Identity: the engine's own, with the Chrome look on Google sign-in pages only\n")
        sb.append("Identity sent: ").append(t.web.settings.userAgentString).append('\n')
        val host = hostOf(t.url)
        val recent = QueryLog.list().filter { it.host == host || it.page == host }.takeLast(12)
        if (recent.isNotEmpty()) {
            sb.append("\nRECENT REQUESTS FOR THIS SITE (newest last)\n")
            for (e in recent) sb.append(if (e.blocked) "blocked  " else "allowed  ").append(e.host).append("  x").append(e.count).append('\n')
        }
        return sb.toString().trim()
    }

    /** When a page fails, the app tries the same site itself, outside the page, and puts what it finds in the error box's details and log. */
    private fun probeSite(view: WebView, url: String) {
        val host = hostOf(url)
        if (host.isEmpty() || !url.startsWith("http")) return
        val wvUa = view.settings.userAgentString ?: ""
        val ffUa = "Mozilla/5.0 (Android 16; Mobile; rv:134.0) Gecko/134.0 Firefox/134.0"
        val path = try { java.net.URI(url).rawPath.orEmpty().ifEmpty { "/" } } catch (e: Throwable) { "/" }
        val net = try {
            val cm = act.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val c = cm.getNetworkCapabilities(cm.activeNetwork)
            if (c == null) "no network" else listOfNotNull(
                if (c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) "VPN" else null,
                if (c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) "Wi-Fi" else null,
                if (c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) "mobile data" else null,
                if (c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "internet confirmed" else "internet not confirmed"
            ).joinToString(", ")
        } catch (e: Throwable) { "unknown" }
        Thread {
            val sb = StringBuilder("CHECK MADE BY THE APP (outside the page)\nNetwork: " + net + "\n")
            try {
                val t0 = System.currentTimeMillis()
                val all = java.net.InetAddress.getAllByName(host)
                sb.append("DNS for ").append(host).append(": ").append(all.joinToString(", ") { it.hostAddress ?: "?" }.take(200)).append(" (").append(System.currentTimeMillis() - t0).append(" ms)\n")
                for (a in all.sortedBy { if (it is java.net.Inet4Address) 0 else 1 }.take(3)) {
                    val t1 = System.currentTimeMillis()
                    try {
                        val raw = java.net.Socket()
                        raw.connect(java.net.InetSocketAddress(a, 443), 4000)
                        val c1 = System.currentTimeMillis() - t1
                        try {
                            val ss = (javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory).createSocket(raw, host, 443, true) as javax.net.ssl.SSLSocket
                            ss.soTimeout = 6000
                            ss.startHandshake()
                            sb.append("Connect ").append(a.hostAddress).append(": ok (").append(c1).append(" ms), secure handshake ok (").append(ss.session.protocol).append(", ").append(System.currentTimeMillis() - t1).append(" ms)\n")
                            ss.close()
                        } catch (e: Throwable) { sb.append("Connect ").append(a.hostAddress).append(": ok (").append(c1).append(" ms), secure handshake FAILED ").append(e.javaClass.simpleName).append(" ").append((e.message ?: "").take(80)).append('\n'); try { raw.close() } catch (x: Throwable) { } }
                    } catch (e: Throwable) { sb.append("Connect ").append(a.hostAddress).append(": ").append(e.javaClass.simpleName).append(" ").append((e.message ?: "").take(60)).append('\n') }
                }
            } catch (e: Throwable) { sb.append("DNS failed: ").append(e.javaClass.simpleName).append(" ").append((e.message ?: "").take(60)).append('\n') }
            // the same route the page takes: through the Shield proxy inside the app
            val pp = AdProxy.port()
            if (AdProxy.active() && pp > 0) {
                val t3 = System.currentTimeMillis()
                var step = "connecting to the proxy"
                try {
                    val raw = java.net.Socket()
                    raw.connect(java.net.InetSocketAddress("127.0.0.1", pp), 3000)
                    raw.soTimeout = 9000
                    step = "asking the proxy for a tunnel"
                    raw.getOutputStream().write(("CONNECT " + host + ":443 HTTP/1.1\r\nHost: " + host + ":443\r\n\r\n").toByteArray())
                    raw.getOutputStream().flush()
                    val ins = raw.getInputStream()
                    val head = StringBuilder()
                    while (head.length < 2000) { val b = ins.read(); if (b < 0) break; head.append(b.toChar()); if (head.endsWith("\r\n\r\n")) break }
                    val status = head.lines().firstOrNull().orEmpty().ifEmpty { "(closed with no answer)" }
                    sb.append("Through Shield proxy: tunnel answer '").append(status).append("' (").append(System.currentTimeMillis() - t3).append(" ms)\n")
                    if (status.contains(" 200")) {
                        step = "secure handshake through the tunnel"
                        val ss = (javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory).createSocket(raw, host, 443, true) as javax.net.ssl.SSLSocket
                        ss.soTimeout = 9000
                        ss.startHandshake()
                        step = "page request through the tunnel"
                        ss.outputStream.write(("GET / HTTP/1.1\r\nHost: " + host + "\r\nUser-Agent: " + wvUa + "\r\nConnection: close\r\n\r\n").toByteArray())
                        ss.outputStream.flush()
                        val first = ss.inputStream.bufferedReader().readLine() ?: "(closed with no answer)"
                        sb.append("Through Shield proxy: handshake ok, page answer '").append(first.take(60)).append("' (").append(System.currentTimeMillis() - t3).append(" ms)\n")
                        ss.close()
                    } else raw.close()
                } catch (e: Throwable) { sb.append("Through Shield proxy: FAILED while ").append(step).append(": ").append(e.javaClass.simpleName).append(" ").append((e.message ?: "").take(80)).append(" (").append(System.currentTimeMillis() - t3).append(" ms)\n") }
            } else sb.append("Through Shield proxy: not used (proxy off)\n")
            val out = java.util.concurrent.ConcurrentHashMap<Int, String>()
            fun get(n: Int, label: String, addr: String, agent: String) = Thread {
                val t2 = System.currentTimeMillis()
                val r = try {
                    val c = java.net.URL(addr).openConnection() as javax.net.ssl.HttpsURLConnection
                    c.connectTimeout = 6000; c.readTimeout = 8000; c.instanceFollowRedirects = false
                    c.setRequestProperty("User-Agent", agent)
                    val code = c.responseCode
                    val hd = listOf("Server", "CF-RAY", "Location", "Content-Type", "Retry-After").mapNotNull { k -> c.getHeaderField(k)?.let { k + ": " + it.take(80) } }.joinToString(" | ")
                    var body = ""
                    if (addr.contains("cdn-cgi/trace")) body = "\n    " + (try { c.inputStream.bufferedReader().readText().lines().filter { it.startsWith("ip=") || it.startsWith("colo=") || it.startsWith("loc=") || it.startsWith("http=") || it.startsWith("tls=") || it.startsWith("warp=") }.joinToString("  ") } catch (e: Throwable) { "" })
                    c.disconnect()
                    "HTTP " + code + " (" + (System.currentTimeMillis() - t2) + " ms)" + (if (hd.isNotEmpty()) "  " + hd else "") + body
                } catch (e: Throwable) { "FAILED " + e.javaClass.simpleName + " " + (e.message ?: "").take(80) + " (" + (System.currentTimeMillis() - t2) + " ms)" }
                out[n] = label + ": " + r
            }
            val jobs = listOf(
                get(1, "Front page as KlickDock", "https://" + host + "/", wvUa),
                get(2, "Front page as Firefox", "https://" + host + "/", ffUa),
                get(3, "Failed page as KlickDock", "https://" + host + path, wvUa),
                get(4, "Failed page as Firefox", "https://" + host + path, ffUa),
                get(5, "Site's own connection info", "https://" + host + "/cdn-cgi/trace", ffUa),
                get(6, "Control, Cloudflare", "https://www.cloudflare.com/cdn-cgi/trace", ffUa),
                get(7, "Control, BBC", "https://www.bbc.co.uk/", ffUa)
            )
            jobs.forEach { it.start() }
            jobs.forEach { try { it.join(16000) } catch (e: Throwable) { } }
            for (n in 1..7) sb.append(out[n] ?: "(no answer in time)").append('\n')
            val text = sb.toString().trim()
            lastProbe = text
            try { Thread.sleep(300) } catch (e: Throwable) { }
            view.post { try { view.evaluateJavascript("var e=document.getElementById('kdx');if(e)e.textContent=" + org.json.JSONObject.quote(text), null) } catch (e: Throwable) { } }
        }.start()
    }

    private fun errPal(): Map<String, String> = mapOf(
        "ink" to (if (light) "#181a20" else "#eef1f6"),
        "muted" to (if (light) "#5f6676" else "#98a1b3"),
        "bg" to (if (light) "#f5f3ef" else "#0f1115"),
        "card" to (if (light) "rgba(255,255,255,.86)" else "rgba(23,26,33,.84)"),
        "line" to (if (light) "#d8d2c4" else "#2a2f3a"),
        "edge" to (if (light) "#6f6753" else "#8a93a8"),
        "acc" to (if (light) "#c27800" else "#ffb224"),
        "orb" to (if (light) "0.45" else "0.3"))

    /** Switches an open error page to the current theme in place, so the orbs keep floating and the colours fade. */
    private fun errThemeJs() = "if(window.kdTheme)kdTheme({" + errPal().entries.joinToString(",") { "\"" + it.key + "\":\"" + it.value + "\"" } + "});"

    private fun errorPage(url: String, why: String, title: String = "Can\u2019t open this page", extra: String = "", auto: Int = 0, details: String = ""): String {
        val pal = errPal()
        val vars = pal.entries.joinToString(";") { "--" + it.key + ":" + it.value }
        val host = hostOf(url).removePrefix("www.").ifEmpty { url.take(40) }
        val letter = TextUtils.htmlEncode((host.firstOrNull { it.isLetterOrDigit() } ?: 'K').uppercase())
        val kicker = if (auto > 0) "Trying again" else if (title == "Can\u2019t open this page") "Couldn\u2019t open" else title
        val primary = if (auto > 0) "Try now" else "Try again"
        val retry = if (auto > 0) "kd://retry" else "kd://retry?m=1"
        val moreInfo = TextUtils.htmlEncode(url + (if (details.isNotEmpty()) "\n" + details else ""))
        val probeInfo = TextUtils.htmlEncode(if (lastProbe.isEmpty()) "Checking the site from the app…" else "Previous check:\n" + lastProbe)
        val script = if (auto > 0) "<script>var tm=setTimeout(function(){location.href='kd://retry'}," + (auto * 1000) + ");document.querySelector('details').addEventListener('toggle',function(){if(this.open){clearTimeout(tm);var b=document.querySelector('.bar');if(b)b.style.display='none';var k=document.querySelector('.k');if(k)k.textContent='Paused'}})</script>" else ""
        val bar = if (auto > 0) "<div class=\"bar\"><i style=\"animation-duration:" + auto + "s\"></i></div>" else ""
        return """<html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
:root{$vars}
body,.c,a,pre,p,.k,.bar,.o,details,summary{transition:color .35s,background-color .35s,border-color .35s,opacity .35s}
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html{overflow-x:hidden}body{margin:0;min-height:100vh;box-sizing:border-box;padding:20px;display:flex;font-family:sans-serif;color:var(--ink);background:var(--bg);overflow-x:hidden;overflow-y:auto}
.o{position:fixed;inset:-20%;z-index:0;pointer-events:none;opacity:var(--orb);animation:d 9s ease-in-out infinite alternate;background:radial-gradient(40% 35% at 20% 25%,rgba(255,170,30,.70),transparent 70%),radial-gradient(35% 40% at 80% 70%,rgba(255,110,50,.52),transparent 70%)}
.o.b{animation-duration:13s;animation-direction:alternate-reverse;background:radial-gradient(30% 30% at 60% 15%,rgba(160,90,255,.45),transparent 70%),radial-gradient(45% 30% at 30% 85%,rgba(255,200,70,.40),transparent 70%)}
@keyframes d{from{transform:translate3d(-4%,-3%,0) scale(1)}to{transform:translate3d(4%,3%,0) scale(1.08)}}
.c{position:relative;z-index:1;margin:auto;padding:26px 24px;max-width:430px;width:100%;border-radius:22px;border:1px solid var(--line);background:var(--card);box-shadow:0 20px 60px rgba(0,0,0,.35)}
.t{width:50px;height:50px;border-radius:15px;display:grid;place-items:center;font-weight:800;font-size:24px;color:#1b1204;background:linear-gradient(135deg,#ffb224,#ff7a45);box-shadow:0 6px 18px rgba(255,140,40,.35)}
.k{margin-top:14px;color:var(--acc);font-size:12px;font-weight:700;letter-spacing:.09em;text-transform:uppercase}
h1{font-size:1.6rem;margin:6px 0;overflow-wrap:anywhere}
p{color:var(--muted);line-height:1.5;margin:6px 0}
.bar{height:3px;border-radius:2px;background:var(--line);margin-top:16px;overflow:hidden}.bar i{display:block;height:100%;width:0;background:var(--acc);animation:f linear forwards}
@keyframes f{to{width:100%}}
.r{display:flex;gap:10px;margin-top:18px}
a{display:block;text-align:center;padding:12px;border-radius:13px;font-weight:700;text-decoration:none;color:var(--ink);border:1.5px solid var(--edge)}
.r a{flex:1}
.x a{color:var(--ink);border-color:var(--edge);font-weight:600}.x small{color:#e5484d;font-size:.75rem;font-weight:700;margin-left:8px;letter-spacing:.04em}
a.p{background:rgba(255,178,36,.16);color:var(--acc);border-color:var(--acc)}
.x a{margin-top:10px}
a.lg{display:inline-block;margin-top:12px;padding:9px 16px;border:1px solid var(--acc);border-radius:999px;color:var(--acc);font-size:.85rem;text-decoration:none}details{margin-top:14px;color:var(--muted);font-size:.85rem}summary{cursor:pointer;list-style:none}summary::-webkit-details-marker{display:none}
pre{white-space:pre-wrap;overflow-wrap:anywhere;margin:8px 0 0;padding:10px;border-radius:10px;border:1px solid var(--line);font:12px/1.5 monospace}
</style></head><body><i class="o"></i><i class="o b"></i><script>(function(){var o=document.querySelectorAll(".o"),t=Date.now()/1000;o[0].style.animationDelay=-(t%18)+"s";o[1].style.animationDelay=-(t%26)+"s"})();window.kdTheme=function(v){var s=document.documentElement.style;for(var k in v)s.setProperty("--"+k,v[k])}</script><div class="c"><div class="t">$letter</div><div class="k">${TextUtils.htmlEncode(kicker)}</div><h1>${TextUtils.htmlEncode(host)}</h1><p>${TextUtils.htmlEncode(why)}</p>$bar
<div class="r"><a class="p" href="$retry">$primary</a><a href="kd://external">Browser</a></div><div class="x">$extra</div>
<details ontoggle="this.firstChild.textContent=this.open?'Hide details ‹':'Show details ›'"><summary>Show details ›</summary><pre>$moreInfo</pre><pre id="kdx">$probeInfo</pre><a class="lg" href="kd://log">Download log</a></details></div>$script</body></html>"""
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

        override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
            if (icon == null) return
            t.icon = icon; t.iconHost = hostOf(view.url ?: t.url)
            if (t === current) updateNav()
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (title == null || title.startsWith("data:") || title.startsWith("about:") || t.errorShown) return
            if (t.title.isNotEmpty() && (title.startsWith("http") || title == hostOf(t.url))) return   // a page's own address used as a title is only a stop on the way
            // a title that changes again within a moment is only a stop on the way, so the chip waits for it to settle
            t.pendingTitle = title
            view.postDelayed({ if (t.pendingTitle == title && !t.closing && t.title != title) { t.title = title; redrawChips() } }, if (t.title.isEmpty()) 0 else 450)
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture || tabs.size >= maxTabs) return false
            val hit = try { view.hitTestResult.type } catch (e: Exception) { 0 }
            val link = hit == WebView.HitTestResult.SRC_ANCHOR_TYPE || hit == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            val href = try { view.hitTestResult.extra } catch (e: Exception) { null }
            val from = AdEngine.hostOf(t.url)
            val guard = adsOn && !siteOff(from, t.priv)
            val n = addTab("", !guard, WebView(act))
            n.loaded = true
            if (guard) {
                n.popupFrom = from
                n.popupLink = link
                n.popupHref = href
                n.popupOrigin = t
                n.popupAt = System.currentTimeMillis()
                n.chip?.visibility = View.GONE
                postDelayed({ popupTimeout(n) }, 5000)
            }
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

        override fun onPermissionRequest(request: PermissionRequest) {
            val want = request.resources.filter { it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }
            if (want.isEmpty()) { request.deny(); return }
            val host = request.origin?.host ?: ""
            val what = if (want.size == 2) "camera and microphone" else if (want[0] == PermissionRequest.RESOURCE_VIDEO_CAPTURE) "camera" else "microphone"
            val need = ArrayList<String>()
            if (want.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) need.add(android.Manifest.permission.CAMERA)
            if (want.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) need.add(android.Manifest.permission.RECORD_AUDIO)
            post {
                sitePermission(host, what, Shield.camMode) { ok ->
                    if (!ok) { request.deny(); return@sitePermission }
                    act.askAndroidPerms(need.toTypedArray()) { granted ->
                        try { if (granted) request.grant(want.toTypedArray()) else request.deny() } catch (e: Exception) { }
                    }
                }
            }
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
            val host = try { Uri.parse(origin).host ?: origin } catch (e: Exception) { origin }
            post {
                sitePermission(host, "location", Shield.locMode) { ok ->
                    if (!ok) { callback.invoke(origin, false, false); return@sitePermission }
                    act.askAndroidPerms(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) { granted ->
                        callback.invoke(origin, granted, false)
                    }
                }
            }
        }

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

    /** The Shield windows come up from the bottom edge of the screen: rounded on top, square at the bottom where they meet the edge. */
    private fun dockWindow(w: android.view.Window?, fill: Int, width: Int, height: Int) {
        if (w == null) return
        val r = dp(22).toFloat()
        val g = GradientDrawable()
        g.setColor(fill); g.setStroke(dp(1), lineC)
        g.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        w.setBackgroundDrawable(g)
        // the panel's colour runs on under the gesture bar, to the very bottom of the screen
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        if (android.os.Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false)
        w.navigationBarColor = fill
        if (android.os.Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        w.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        w.setWindowAnimations(R.style.ShieldWindowOut)   // closing slides it back down
        w.setLayout(width, height)
        // the window is placed above the system bar, so it is pushed down by the bar's height and its colour reaches the screen edge
        val inset = if (android.os.Build.VERSION.SDK_INT >= 30) (act.window.decorView.rootWindowInsets?.getInsets(android.view.WindowInsets.Type.navigationBars())?.bottom ?: 0) else 0
        w.attributes = w.attributes.also { it.y = -(if (inset > 0) inset else navH()) }
    }

    /** The window rises from the bottom edge, quick at first and settling gently. */
    /** Height of the system gesture or button bar, so buttons sit above it while the panel colour runs under it. */
    private fun navH(): Int {
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun slideIn(w: android.view.Window?) {
        val v = w?.decorView ?: return
        val far = (resources.displayMetrics.heightPixels * 0.9f)
        v.translationY = far
        v.post { v.animate().translationY(0f).setDuration(300).setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start() }
    }

    fun themeDialog(d: AlertDialog) {
        val bg = android.graphics.drawable.GradientDrawable().also { it.setColor(barC); it.cornerRadius = dp(22).toFloat(); it.setStroke(dp(1), lineC) }
        d.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(bg, dp(8)))
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL).forEach { d.getButton(it)?.setTextColor(accent) }
        d.findViewById<android.widget.TextView>(android.R.id.message)?.setTextColor(mutedC)
        d.findViewById<android.widget.TextView>(resources.getIdentifier("alertTitle", "id", "android"))?.setTextColor(inkC)
        d.findViewById<android.widget.TextView>(android.R.id.title)?.setTextColor(inkC)
    }

    // ---------- shield panel and clearing browsing data ----------

    private fun agoText(ms: Long): String {
        if (ms <= 0) return "not downloaded"
        val h = (System.currentTimeMillis() - ms) / 3600000L
        return "updated " + (if (h < 1) "just now" else if (h < 48) "${h}h ago" else "${h / 24}d ago")
    }

    private val pageThemeRes: Int get() = if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert
    private val okC = 0xFF3DD68C.toInt()
    private val badC = 0xFFFF6B6F.toInt()

    private fun tint(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a shl 24)
    private val fieldC: Int get() = if (priv) (if (light) 0xFFF3EEFB.toInt() else 0xFF211A36.toInt()) else if (light) 0xFFF4F0E6.toInt() else 0xFF11141A.toInt()
    private fun roundBg(fill: Int, r: Int, stroke: Int = 0): GradientDrawable = GradientDrawable().also { it.cornerRadius = dp(r).toFloat(); it.setColor(fill); if (stroke != 0) it.setStroke(dp(1), stroke) }
    private fun lineSoft(): Int = tint(lineC, 0x88)

    private fun card(ctx: Context, padV: Int = 14): LinearLayout {
        val c = LinearLayout(ctx); c.orientation = LinearLayout.VERTICAL
        c.background = roundBg(cardC, 16, lineSoft())
        c.setPadding(dp(16), dp(padV), dp(16), dp(padV))
        return c
    }
    private fun cardLp() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(10) }

    private fun txt(ctx: Context, t: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val v = TextView(ctx); v.text = t; v.textSize = size; v.setTextColor(color)
        if (bold) v.setTypeface(null, android.graphics.Typeface.BOLD)
        return v
    }

    private fun section(ctx: Context, t: String): TextView {
        val v = txt(ctx, t, 11.5f, mutedC); v.letterSpacing = 0.09f; v.setPadding(dp(2), dp(14), 0, dp(8)); return v
    }

    /** An amber grab handle on the right edge of a long scrolling window. Fingers still scroll the list as before, the handle can also be dragged to jump through it. It shows only when the list is long enough to need it. */
    private fun attachHandle(ctx: Context, box: FrameLayout, sc: android.widget.ScrollView, edge: Int = 8) {
        val pillW = dp(10).toFloat(); val pillH = dp(54).toFloat(); val gap = dp(6)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = accent }
        val grip = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = onAccent }
        val h = object : View(ctx) {
            override fun onDraw(c: Canvas) {
                val r = width.toFloat(); val l = r - pillW
                c.drawRoundRect(l, 0f, r, pillH, pillW / 2, pillW / 2, fill)
                val cx1 = l + pillW * 0.32f; val cx2 = l + pillW * 0.68f
                for (k in -1..1) { val cy = pillH / 2 + k * dp(7); c.drawCircle(cx1, cy, dp(1).toFloat() + 0.3f, grip); c.drawCircle(cx2, cy, dp(1).toFloat() + 0.3f, grip) }
            }
        }
        h.visibility = View.GONE
        box.addView(h, FrameLayout.LayoutParams(dp(26), pillH.toInt(), Gravity.END or Gravity.TOP).also { it.rightMargin = dp(edge) })
        fun range(): Int = ((sc.getChildAt(0)?.height ?: 0) - sc.height).coerceAtLeast(0)
        fun track(): Float = (box.height - 2 * gap - pillH).coerceAtLeast(1f)
        sc.viewTreeObserver.addOnPreDrawListener {
            val long = range() > maxOf(dp(200), sc.height / 2)
            val want = if (long) View.VISIBLE else View.GONE
            if (h.visibility != want) h.visibility = want
            if (long) h.translationY = gap + track() * (sc.scrollY.toFloat() / range()).coerceIn(0f, 1f)
            true
        }
        h.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.parent?.requestDisallowInterceptTouchEvent(true); true }
                MotionEvent.ACTION_MOVE -> {
                    val y = e.rawY - IntArray(2).also { box.getLocationOnScreen(it) }[1] - gap - pillH / 2
                    sc.scrollTo(0, (range() * (y / track()).coerceIn(0f, 1f)).toInt()); true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.parent?.requestDisallowInterceptTouchEvent(false); true }
                else -> false
            }
        }
    }

    private fun divider(ctx: Context): View { val v = View(ctx); v.setBackgroundColor(tint(lineC, 0x66)); return v }

    /** The accent colour for small text and outlines. In the light theme it is a deeper shade so it can be read on white. */
    /** Text and marks that sit on a filled accent colour: white on the violet of the private light look, near black on the others. */
    private val onAccent: Int get() = if (priv && light) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    private val accentInk: Int get() = if (light) (if (priv) 0xFF5B34D6.toInt() else 0xFFC27800.toInt()) else accent

    private fun pill(ctx: Context, label: String, filled: Boolean, small: Boolean = false, onClick: () -> Unit): TextView {
        val v = TextView(ctx)
        v.text = label; v.textSize = if (small) 13.5f else 15f; v.gravity = Gravity.CENTER
        v.setTypeface(null, android.graphics.Typeface.BOLD)
        if (small) v.setPadding(dp(14), dp(7), dp(14), dp(7)) else v.setPadding(dp(18), dp(10), dp(18), dp(10))
        v.background = GradientDrawable().also {
            it.cornerRadius = dp(22).toFloat()
            if (filled) it.setColor(accent) else { it.setColor(Color.TRANSPARENT); it.setStroke(dp(1), tint(accent, 0x8C)) }
        }
        v.setTextColor(if (filled) onAccent else accentInk)
        v.setOnClickListener { onClick() }
        fx(v, 22)
        return v
    }

    /** A rounded chip, used for the page tabs and the log filters. */
    private fun chip(ctx: Context, label: String, selected: Boolean, onClick: () -> Unit): TextView {
        val v = TextView(ctx)
        v.text = label; v.textSize = 13.5f; v.gravity = Gravity.CENTER
        v.setPadding(dp(14), dp(8), dp(14), dp(8))
        styleChip(v, selected)
        v.setOnClickListener { onClick() }
        fx(v, 20)
        return v
    }
    private fun styleChip(v: TextView, selected: Boolean) {
        v.background = if (selected) roundBg(accent, 20) else roundBg(cardC, 20, lineSoft())
        v.setTextColor(if (selected) onAccent else inkC)
        // the same size for every chip, the text in the orange one is extra bold so it reads clearly, the others stay as they were
        if (selected) { if (android.os.Build.VERSION.SDK_INT >= 28) v.typeface = android.graphics.Typeface.create(null, 800, false) else v.setTypeface(null, android.graphics.Typeface.BOLD) }
        else v.setTypeface(null, android.graphics.Typeface.NORMAL)
        v.textSize = 13.5f
    }

    private fun field(ctx: Context, hint: String, text: String = ""): EditText {
        val e = EditText(ctx)
        e.hint = hint; e.setText(text); e.setSingleLine(true)
        e.setTextColor(inkC); e.setHintTextColor(mutedC); e.textSize = 15f
        e.background = roundBg(fieldC, 14, lineSoft())
        e.setPadding(dp(14), dp(11), dp(14), dp(11))
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        return e
    }

    private fun avatar(ctx: Context, label: String, color: Int): TextView {
        val v = TextView(ctx)
        v.text = label; v.textSize = 13f; v.gravity = Gravity.CENTER; v.setTextColor(color)
        v.setTypeface(null, android.graphics.Typeface.BOLD)
        v.background = roundBg(tint(color, 0x2E), 10)
        v.layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).also { it.rightMargin = dp(12) }
        return v
    }

    private val LIST_COLORS = mapOf(
        "EasyList" to 0xFF6EA8FF, "EasyPrivacy" to 0xFF4DD2C6, "HaGeZi Light" to 0xFFB48CFF, "uBlock Origin filters" to 0xFFFF8A5C,
        "uBlock Origin privacy" to 0xFFE6E36A, "Peter Lowe's ad servers" to 0xFF7AD7FF, "HaGeZi Amazon trackers" to 0xFFFF7EB6,
        "Anti-adblock filters" to 0xFFC0C6D4, "uBlock Origin badware" to 0xFFFF6B6B, "uBlock Origin unbreak" to 0xFF9FE870,
        "uBlock Origin quick fixes" to 0xFFFFC9A0, "uBlock Origin annoyances" to 0xFFE36BFF, "uBlock Origin cookie notices" to 0xFF8C9BFF,
        "HaGeZi Xiaomi trackers" to 0xFFFF9F43, "HaGeZi Apple trackers" to 0xFF9DB4D0, "HaGeZi Oppo and Realme trackers" to 0xFF2FBF8F,
        "HaGeZi TikTok trackers" to 0xFFFF5C8A)
    private val SPARE_COLORS = longArrayOf(0xFF6EA8FF, 0xFF4DD2C6, 0xFFB48CFF, 0xFFFF8A5C, 0xFF7AD7FF, 0xFFFF7EB6)
    /** The colour of a list, the same everywhere: its bar and its chip. */
    private fun listTone(name: String): Int {
        if (name == "KlickDock") return accent
        if (name == "Your custom rules" || name == "Your rules") return okC
        if (name == "a general filter rule" || name == "General rule") return mutedC
        val c = (LIST_COLORS[name] ?: SPARE_COLORS[(name.hashCode() and 0x7fffffff) % SPARE_COLORS.size]).toInt()
        if (!light) return c
        val r = ((c shr 16) and 0xFF) * 7 / 10; val g = ((c shr 8) and 0xFF) * 7 / 10; val b = (c and 0xFF) * 7 / 10
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    /** "EasyList, HaGeZi Light +2" as its names and the "+2". */
    private fun splitSrc(sn: String): Pair<List<String>, String> {
        val m = Regex("^(.*?)( \\+\\d+)?$").find(sn)
        val names = (m?.groupValues?.get(1) ?: sn).split(", ").filter { it.isNotEmpty() }
        return Pair(names, (m?.groupValues?.get(2) ?: "").trim())
    }
    /** The colour to use for text and chips: as it is on dark, and darker on the light looks so it can be read. */
    private fun inkTone(c: Int): Int {
        if (!light) return c
        val r = ((c shr 16) and 0xFF) * 62 / 100; val g = ((c shr 8) and 0xFF) * 62 / 100; val b = (c and 0xFF) * 62 / 100
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    private fun tag(ctx: Context, label: String, color: Int): TextView {
        val v = txt(ctx, "\u25CF  " + label, 11f, inkTone(color), true)
        v.background = roundBg(tint(color, 0x24), 14)
        v.setPadding(dp(9), dp(3), dp(10), dp(3))
        return v
    }
    private fun tagRow(ctx: Context, box: LinearLayout, tags: List<Pair<String, Int>>) {
        box.removeAllViews()
        tags.forEach { (l, c) -> box.addView(tag(ctx, l, c), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(6) }) }
        box.visibility = if (tags.isEmpty()) View.GONE else View.VISIBLE
    }
    private fun leftBar(ctx: Context): View { val v = View(ctx); return v }
    private fun paintBar(v: View, color: Int) { v.background = GradientDrawable().also { it.setColor(color); val r = dp(4).toFloat(); it.cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f) } }
    /** One flat card that rows are added to with a divider between them, clipped so the left bars follow its rounded corners. */
    private fun listCard(ctx: Context): LinearLayout {
        val c = LinearLayout(ctx); c.orientation = LinearLayout.VERTICAL
        c.background = roundBg(cardC, 18, lineSoft())
        c.clipToOutline = true
        return c
    }
    /** A row with a colour bar on the left. Returns the row, the bar and the column for the text. */
    private fun barRow(ctx: Context): Triple<LinearLayout, View, LinearLayout> {
        val row = LinearLayout(ctx); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, 0, dp(12), 0)
        val bar = leftBar(ctx)
        row.addView(bar, LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT).also { it.rightMargin = dp(12) })
        val col = LinearLayout(ctx); col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(12), 0, dp(12))
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return Triple(row, bar, col)
    }
    /** The on/off toggle of the Shield lists: a pill track and a round knob, drawn by hand so it always shows whole. */
    private inner class PillToggle(ctx: Context) : View(ctx) {
        var checked = false
            set(v) { field = v; invalidate() }
        var onChange: ((Boolean) -> Unit)? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()
        init { setOnClickListener { checked = !checked; onChange?.invoke(checked) } }
        override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(dp(46), dp(28)) }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); (parent as? ViewGroup)?.clipChildren = false }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            paint.color = if (checked) accent else tint(mutedC, 0x55)
            box.set(0f, 0f, w, h)
            c.drawRoundRect(box, h / 2, h / 2, paint)
            val r = h / 2 - dp(4)
            paint.color = if (checked) (if (light) 0xFFFFFFFF.toInt() else onAccent) else (if (light) 0xFFFFFFFF.toInt() else 0xFFB8BFCC.toInt())
            c.drawCircle(if (checked) w - h / 2 else h / 2, h / 2, r, paint)
        }
    }
    private fun toggleBox(ctx: Context, sw: View, lbl: TextView): LinearLayout {
        lbl.gravity = Gravity.CENTER
        val b = LinearLayout(ctx); b.orientation = LinearLayout.VERTICAL; b.gravity = Gravity.CENTER_HORIZONTAL
        b.clipChildren = false; b.clipToPadding = false
        b.minimumWidth = dp(54)
        b.addView(sw, LinearLayout.LayoutParams(dp(46), dp(28)).also { it.gravity = Gravity.CENTER_HORIZONTAL })
        b.addView(lbl, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(2); it.gravity = Gravity.CENTER_HORIZONTAL })
        return b
    }

    private fun styleSwitch(sw: Switch) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.thumbTintList = android.content.res.ColorStateList(states, intArrayOf(accent, if (light) 0xFFFFFFFF.toInt() else 0xFFB8BFCC.toInt()))
        sw.trackTintList = android.content.res.ColorStateList(states, intArrayOf(tint(accent, 0x66), lineC))
    }

    private var shieldDlg: AlertDialog? = null
    private var flashFn: ((String) -> Unit)? = null
    /** A short message in the app's own colours. Inside the Shield filters window it shows at the bottom of that window, anywhere else it is a normal toast. */
    private fun flash(m: String) { act.runOnUiThread { val f = flashFn; if (f != null) f(m) else act.toast(m) } }

    /** Everything about the ad blocker in one window that opens over the Shield panel, with a tab for each part: statistics, filter lists, custom rules, query log and the check tool. */
    /** Height of the main Shield panel as it was last shown on a phone, so the Filters window can be exactly as tall. The key says which screen shape it was measured on. */
    private var panelH = 0
    private var panelHKey = 0L
    private fun screenKey(): Long { val d = resources.displayMetrics; return d.heightPixels.toLong() * 100000L + d.widthPixels }
    /** Height for the Filters window: the same as the main panel on phones, otherwise most of the screen. */
    private fun filtersHeight(): Int {
        val dm = resources.displayMetrics
        val phone = (maxOf(dm.widthPixels, 1) / dm.density) < 600
        return if (phone && panelH > 0 && panelHKey == screenKey()) panelH else minOf((dm.heightPixels * 0.9f).toInt(), dp(840))
    }
    private fun showShieldPage(start: Int, host: String = "", onClosed: () -> Unit = {}) {
        val ctx = ContextThemeWrapper(act, pageThemeRes)
        val dlg = android.app.Dialog(ctx, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar else android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
        val frame = FrameLayout(ctx)
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        frame.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // the same heading as the Shield panel, with the switch that turns ad blocking on and off
        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(20), dp(18), dp(20), dp(8))
        head.addView(txt(ctx, "\uD83D\uDEE1\uFE0F", 26f, inkC))
        val tcol = LinearLayout(ctx); tcol.orientation = LinearLayout.VERTICAL
        tcol.setPadding(dp(12), 0, dp(8), 0)
        val title = txt(ctx, "", 19f, inkC, true)
        val sub = txt(ctx, "", 12.5f, mutedC)
        tcol.addView(title); tcol.addView(sub)
        head.addView(tcol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        // a small label beside the switch so it is clear what it controls: "AD BLOCKING" over a bold On or Off
        val swLbl = LinearLayout(ctx); swLbl.orientation = LinearLayout.VERTICAL; swLbl.gravity = Gravity.END
        val swCap = txt(ctx, "AD BLOCKING", 10.5f, mutedC, true)
        swCap.letterSpacing = 0.08f
        val swState = txt(ctx, "", 15f, accentInk, true)
        swState.gravity = Gravity.END
        swLbl.addView(swCap); swLbl.addView(swState)
        head.addView(swLbl, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(10) })
        val sw = Switch(ctx)
        styleSwitch(sw)
        sw.isChecked = adsOn
        head.addView(sw)
        root.addView(head)
        fun refreshHead() {
            swState.text = if (adsOn) "On" else "Off"
            swState.setTextColor(if (adsOn) accentInk else mutedC)
            title.text = if (adsOn) "Shield is on" else "Shield is off"
            sub.text = if (adsOn) AdBlock.status() else "Ads and trackers are not blocked right now"
        }
        refreshHead()
        sw.setOnCheckedChangeListener { _, v -> setAdblock(v); refreshHead(); flash(if (v) "Shield is on" else "Shield is off") }
        val tabScroll = android.widget.HorizontalScrollView(ctx)
        tabScroll.isHorizontalScrollBarEnabled = false
        val tabs = LinearLayout(ctx); tabs.orientation = LinearLayout.HORIZONTAL
        tabs.setPadding(dp(if ((maxOf(resources.displayMetrics.widthPixels, 1) / resources.displayMetrics.density) < 600) 16 else 20), dp(6), dp(20), dp(12))
        tabScroll.addView(tabs)
        root.addView(tabScroll)
        root.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        // the bottom of the list fades into the window itself, so nothing is painted over the cards and no corner is left showing
        val scroll = object : android.widget.ScrollView(ctx) { override fun getTopFadingEdgeStrength(): Float = 0f }
        scroll.isVerticalScrollBarEnabled = false
        scroll.isVerticalFadingEdgeEnabled = true
        scroll.setFadingEdgeLength(dp(100))
        // the list runs down to the bottom of the window and fades out behind the Done button, with room left at its end so the last card can be scrolled clear
        val holder = FrameLayout(ctx)
        holder.setPadding(0, 0, 0, dp(70))   // padding on the scrolling content, not the scroll view, so the fade reaches the true bottom
        scroll.addView(holder)
        // the content fades out above the Done button instead of ending on a hard line
        val scrollBox = FrameLayout(ctx)
        scrollBox.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        attachHandle(ctx, scrollBox, scroll, 6)
        root.addView(scrollBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).also { it.bottomMargin = dp(16) + navH() })   // the list ends level with the bottom of the Done button
        // a Done bar so the window can always be closed
        val doneRow = LinearLayout(ctx)
        doneRow.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        doneRow.setPadding(dp(20), dp(4), dp(20), 0)
        doneRow.addView(pill(ctx, "Done", true) { dlg.dismiss() })
        scrollBox.addView(doneRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END))
        // message strip at the bottom
        val snack = txt(ctx, "", 14f, inkC, true)
        snack.background = roundBg(chipOnC, 14, accent)
        snack.setPadding(dp(16), dp(11), dp(16), dp(11))
        snack.visibility = View.GONE
        frame.addView(snack, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = dp(70) })
        val hide = Runnable { snack.visibility = View.GONE }
        flashFn = { m -> snack.text = m; snack.visibility = View.VISIBLE; snack.removeCallbacks(hide); snack.postDelayed(hide, 2400) }
        // phones get short names so all five tabs fit on one row without scrolling
        val shortNames = (maxOf(resources.displayMetrics.widthPixels, 1) / resources.displayMetrics.density) < 600
        val names = if (shortNames) arrayOf("Stats", "Filters", "Rules", "Logs", "Check") else arrayOf("Statistics", "Filter lists", "Custom rules", "Query log", "Check")
        fun select(i: Int, h: String) {
            holder.removeAllViews()
            val v: View = when (i) {
                0 -> statsView(ctx)
                1 -> listsView(ctx)
                2 -> rulesView(ctx)
                3 -> logView(ctx) { hh -> select(4, hh) }
                else -> checkView(ctx, h)
            }
            holder.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            scroll.scrollTo(0, 0)
            for (k in 0 until tabs.childCount) styleChip(tabs.getChildAt(k) as TextView, k == i)
        }
        names.forEachIndexed { i, n ->
            val c = chip(ctx, n, false) { select(i, "") }
            if (shortNames) c.setPadding(dp(11), dp(8), dp(11), dp(8))
            tabs.addView(c, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(if (shortNames) 6 else 8) })
        }
        select(start, host)
        dlg.setContentView(frame)
        dlg.show()
        followScreen(dlg) {
            val dm = resources.displayMetrics
            val winDp = (maxOf(dm.widthPixels, 1) / dm.density).toInt()
            val hgt = filtersHeight()
            dockWindow(dlg.window, sheetC, if (winDp >= 600) dp(minOf(winDp - 48, 520)) else dm.widthPixels, hgt)
        }
        val keepOnDismiss = resizers.last()
        dlg.setOnDismissListener { resizers.remove(keepOnDismiss); flashFn = null; onClosed() }
        dockWindow(dlg.window, sheetC, if ((maxOf(resources.displayMetrics.widthPixels, 1) / resources.displayMetrics.density) >= 600) dp(520) else resources.displayMetrics.widthPixels, filtersHeight())
        slideIn(dlg.window)
    }

    /** A small window over the Shield filters window, in the same cards-and-pills look. [onPrimary] gets the window and decides when to close it. */
    private fun sheet(ctx: Context, title: String, sub: String, body: View, primary: String?, tall: Boolean = false, narrow: Boolean = false, onPrimary: (android.app.Dialog) -> Unit = {}): android.app.Dialog {
        val dlg = android.app.Dialog(ctx, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar else android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(22), dp(22), dp(22), dp(18))
        root.addView(txt(ctx, title, 20f, inkC, true))
        if (sub.isNotEmpty()) root.addView(txt(ctx, sub, 13.5f, mutedC).also { it.setPadding(0, dp(4), 0, 0) })
        val sc = android.widget.ScrollView(ctx)
        sc.isVerticalScrollBarEnabled = false
        sc.addView(body)
        val lpBody = if (tall) LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpBody.topMargin = dp(14)
        val scBox = FrameLayout(ctx)
        scBox.addView(sc, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        attachHandle(ctx, scBox, sc)
        root.addView(scBox, lpBody)
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(16), 0, 0)
        row.addView(pill(ctx, if (primary == null) "Close" else "Cancel", false) { dlg.dismiss() })
        if (primary != null) row.addView(pill(ctx, primary, true) { onPrimary(dlg) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(10) })
        root.addView(row)
        dlg.setContentView(root)
        dlg.show()
        followScreen(dlg) {
            val dm = resources.displayMetrics
            val winDp = (maxOf(dm.widthPixels, 1) / dm.density).toInt()
            val w = if (winDp >= 600) dp(minOf(winDp - 64, if (narrow) 480 else 560)) else dm.widthPixels - dp(24)
            dlg.window?.setLayout(w, if (tall) minOf((dm.heightPixels * 0.86f).toInt(), dp(760)) else ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(roundBg(sheetC, 22, lineC), dp(4)))
        dlg.window?.setDimAmount(0.35f)
        return dlg
    }

    /** A big tappable choice for the sheets. */
    private fun choiceCard(ctx: Context, title: String, sub: String, onClick: () -> Unit): View {
        val c = card(ctx, 14)
        val row = LinearLayout(ctx); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
        val col = LinearLayout(ctx); col.orientation = LinearLayout.VERTICAL
        col.addView(txt(ctx, title, 16f, inkC, true)); col.addView(txt(ctx, sub, 13f, mutedC).also { it.setPadding(0, dp(2), 0, 0) })
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(txt(ctx, "\u203A", 26f, accentInk, true))
        c.addView(row)
        c.setOnClickListener { onClick() }
        fx(c, 16)
        return c
    }

    private fun initials(t: String): String {
        val w = t.split(' ', '-', '\'').filter { it.isNotEmpty() && it[0].isLetterOrDigit() }
        return when { w.isEmpty() -> "?"; w.size == 1 -> w[0].take(2).uppercase(); else -> (w[0].take(1) + w[1].take(1)).uppercase() }
    }

    /** Which filter lists are on, with the person's own added, like the blocklists page in AdGuard Home. */
    private fun listsView(ctx: Context): View {
        val outer = LinearLayout(ctx)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(20), dp(14), dp(20), dp(24))
        val builtBox = LinearLayout(ctx); builtBox.orientation = LinearLayout.VERTICAL
        val mineBox = LinearLayout(ctx); mineBox.orientation = LinearLayout.VERTICAL
        val countTv = txt(ctx, "", 12.5f, mutedC)
        fun fill() {
            builtBox.removeAllViews(); mineBox.removeAllViews()
            val all = AdBlock.infos(act)
            countTv.text = all.size.toString() + " lists"
            fun rows(target: LinearLayout, list: List<AdBlock.Info>, empty: String) {
                if (list.isEmpty()) {
                    val c = card(ctx, 4)
                    val e = txt(ctx, empty, 13.5f, mutedC); e.setPadding(0, dp(12), 0, dp(12)); c.addView(e)
                    target.addView(c, cardLp())
                }
                val lc = listCard(ctx)
                list.forEachIndexed { idx, inf ->
                    val (row, bar, col) = barRow(ctx)
                    // the bar and chip use the list's own colour, grey while it is off
                    val own = if (inf.def.id == "klickdock-lists") "KlickDock" else if (!inf.def.builtin) "Your custom rules" else inf.def.title
                    val tone = if (!inf.on) mutedC else listTone(own)
                    paintBar(bar, tone)
                    val t1 = txt(ctx, inf.def.title, 15.5f, inkC, true); t1.maxLines = 1; t1.ellipsize = TextUtils.TruncateAt.END
                    val meta = if (!inf.on) "off" else if (inf.failed && inf.updated == 0L) "couldn\u2019t download" else (if (inf.count > 0) String.format("%,d", inf.count) + " rules  \u00B7  " else "") + agoText(inf.updated)
                    val t3 = txt(ctx, meta, 12f, if (inf.failed) badC else mutedC)
                    val tags = LinearLayout(ctx); tags.orientation = LinearLayout.HORIZONTAL
                    tagRow(ctx, tags, listOf(Pair(if (inf.def.id == "klickdock-lists") "KlickDock" else if (!inf.def.builtin) "Added by you" else "Filter list", tone)))
                    col.addView(t1); col.addView(t3, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(2) })
                    col.addView(tags, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6) })
                    if (!inf.def.builtin) {
                        val rm = txt(ctx, "Remove", 13.5f, accentInk, true)
                        rm.setPadding(dp(10), dp(8), dp(10), dp(8))
                        fx(rm, 10)
                        rm.setOnClickListener {
                            val msg = txt(ctx, inf.def.title, 15f, inkC)
                            sheet(ctx, "Remove this list?", "It stops blocking and its file is deleted.", msg, "Remove") { d ->
                                AdBlock.remove(act, inf.def.id) { act.runOnUiThread { fill() } }
                                d.dismiss()
                            }
                        }
                        row.addView(rm)
                    }
                    val sw = PillToggle(ctx)
                    sw.checked = inf.on
                    sw.onChange = { on -> AdBlock.setOn(act, inf.def.id, on) { act.runOnUiThread { fill() } } }
                    row.addView(toggleBox(ctx, sw, txt(ctx, if (inf.on) "On" else "Off", 10.5f, mutedC)), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(6) })
                    lc.addView(row)
                    if (idx < list.size - 1) lc.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
                }
                if (list.isNotEmpty()) target.addView(lc, cardLp())
            }
            builtBox.addView(section(ctx, "BUILT IN"))
            rows(builtBox, all.filter { it.def.builtin }.sortedBy { it.def.title.lowercase() }, "")
            mineBox.addView(section(ctx, "YOURS"))
            rows(mineBox, all.filter { !it.def.builtin }, "Nothing added yet. Tap Add list to pick from the catalogue or add your own.")
        }
        fun addCustom() {
            val form = LinearLayout(ctx)
            form.orientation = LinearLayout.VERTICAL
            val name = field(ctx, "Name (optional)")
            name.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            val url = field(ctx, "https://example.com/list.txt")
            form.addView(name)
            form.addView(url, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(10) })
            form.addView(txt(ctx, "Adblock lists, hosts files and plain lists of domains all work.", 12.5f, mutedC).also { it.setPadding(dp(2), dp(10), 0, 0) })
            sheet(ctx, "Add a custom list", "Give it a name and the address of the list.", form, "Add", narrow = true) { d ->
                flash("Adding the list")
                AdBlock.add(act, name.text.toString(), url.text.toString()) { err -> act.runOnUiThread { if (err != null) flash(err) else { d.dismiss(); fill() } } }
            }
        }
        val btns = LinearLayout(ctx)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.gravity = Gravity.CENTER_VERTICAL
        btns.addView(pill(ctx, "+ Add list", true) {
            val choices = LinearLayout(ctx); choices.orientation = LinearLayout.VERTICAL
            var sh: android.app.Dialog? = null
            choices.addView(choiceCard(ctx, "Choose from the list", "Ready-made blocklists, the same ones AdGuard Home offers") { sh?.dismiss(); showCatalog { fill() } }, cardLp())
            choices.addView(choiceCard(ctx, "Add a custom list", "Type the address of a list of your own") { sh?.dismiss(); addCustom() }, cardLp())
            sh = sheet(ctx, "New filter list", "", choices, null)
        })
        btns.addView(pill(ctx, "Check for updates", false) {
            flash("Checking the lists")
            AdBlock.update(act) { ok, bad -> act.runOnUiThread { flash(if (bad == 0) "All lists are up to date" else "$ok updated, $bad couldn\u2019t be downloaded"); fill() } }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(10) })
        btns.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        btns.addView(countTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(16) })
        outer.addView(btns)
        fill()
        outer.addView(builtBox)
        outer.addView(mineBox)
        return outer
    }

    /** The blocklists from AdGuard's registry, grouped like in AdGuard Home. Ticking adds a list, unticking removes it. */
    private fun showCatalog(onDone: () -> Unit) {
        val ctx = ContextThemeWrapper(act, pageThemeRes)
        val have = AdBlock.infos(act).map { it.def.id }.toSet()
        val picked = HashSet<String>(have.filter { it.startsWith("g") })
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        box.addView(txt(ctx, "Big lists use more memory and make the start a little slower.", 12.5f, mutedC))
        AdCatalog.GROUPS.forEachIndexed { gi, g ->
            box.addView(txt(ctx, g.first, 16f, inkC, true).also { it.setPadding(dp(2), dp(16), 0, dp(2)) })
            box.addView(txt(ctx, g.second, 12.5f, mutedC).also { it.setPadding(dp(2), 0, 0, dp(8)) })
            val c = card(ctx, 2)
            val list = AdCatalog.ALL.filter { it.group == gi + 1 }
            list.forEachIndexed { idx, ct ->
                val cb = android.widget.CheckBox(ctx)
                cb.text = ct.name; cb.textSize = 15f; cb.setTextColor(inkC)
                cb.buttonTintList = android.content.res.ColorStateList.valueOf(accent)
                cb.isChecked = ct.id in picked
                cb.setPadding(dp(8), dp(12), 0, dp(12))
                cb.setOnCheckedChangeListener { _, on -> if (on) picked.add(ct.id) else picked.remove(ct.id) }
                c.addView(cb)
                if (idx < list.size - 1) c.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            }
            box.addView(c)
        }
        sheet(ctx, "Choose blocklists", "Tick the lists you want, then save.", box, "Save", true) { d ->
            val add = AdCatalog.ALL.filter { it.id in picked && it.id !in have }
            val rem = have.filter { it.startsWith("g") && it !in picked }
            if (add.isEmpty() && rem.isEmpty()) { d.dismiss(); return@sheet }
            flash("Updating the lists")
            AdBlock.applyCatalog(act, add, rem) { bad -> act.runOnUiThread { d.dismiss(); if (bad > 0) flash("$bad couldn\u2019t be downloaded"); onDone() } }
        }
    }

    /** The person's own rules in a text box, like "Custom filtering rules" in AdGuard Home. */
    private fun rulesView(ctx: Context): View {
        val outer = LinearLayout(ctx)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(20), dp(14), dp(20), dp(24))
        val cardsBox = LinearLayout(ctx); cardsBox.orientation = LinearLayout.VERTICAL
        val textBox = LinearLayout(ctx); textBox.orientation = LinearLayout.VERTICAL
        textBox.visibility = View.GONE
        var drawCards: () -> Unit = {}
        var addMode = 0   // 0 block, 1 allow
        val modeRow = LinearLayout(ctx); modeRow.orientation = LinearLayout.HORIZONTAL
        val input = field(ctx, "ads.example.com")
        val listBox = LinearLayout(ctx); listBox.orientation = LinearLayout.VERTICAL
        fun drawMode() {
            modeRow.removeAllViews()
            arrayOf("Block", "Allow").forEachIndexed { i, n ->
                modeRow.addView(chip(ctx, n, i == addMode) { addMode = i; drawMode() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(6) })
            }
        }
        drawMode()
        val addCard = card(ctx, 14)
        addCard.addView(txt(ctx, "Custom filtering rules", 17f, inkC, true))
        addCard.addView(txt(ctx, "Add a host to block, or allow one a list blocks.", 13f, mutedC).also { it.setPadding(0, dp(2), 0, dp(10)) })
        addCard.addView(modeRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(10) })
        val addRow = LinearLayout(ctx); addRow.orientation = LinearLayout.HORIZONTAL; addRow.gravity = Gravity.CENTER_VERTICAL
        addRow.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addRow.addView(pill(ctx, "Add", true) {
            val h = input.text.toString().trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore('?').substringBefore(':')
            if (h.isEmpty() || !h.contains('.')) { flash("Type a host name, like ads.example.com") }
            else AdBlock.userHost(act, h, addMode == 0) { act.runOnUiThread { input.setText(""); drawCards(); flash(if (addMode == 0) h + " is blocked now" else h + " is allowed now") } }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(10) })
        addCard.addView(addRow)
        cardsBox.addView(addCard, cardLp())
        cardsBox.addView(listBox)
        drawCards = {
            listBox.removeAllViews()
            val lines = AdBlock.userRules(act).split('\n').map { it.trimEnd('\r') }
            var shownAny = false
            val rulesCard = listCard(ctx)
            lines.forEach { raw ->
                val l = raw.trim()
                if (l.isEmpty() || l.startsWith("!") || l.startsWith("#")) return@forEach
                var kind = 2; var title = l; var sub = "Custom rule"
                fun hostOf(x: String): String { var i = 0; while (i < x.length && x[i] != '^' && x[i] != '$' && x[i] != '/' && x[i] != '*' && x[i] != '|' && x[i] != ':' && x[i] != ' ') i++; return x.substring(0, i) }
                val hosts = Regex("^(127\\.0\\.0\\.1|0\\.0\\.0\\.0)\\s+(\\S+)").find(l)
                if (l.startsWith("@@||")) { val h = hostOf(l.substring(4)); if (h.isNotEmpty()) { kind = 1; title = h; sub = "Allowed, with its subdomains" } }
                else if (l.startsWith("||")) { val h = hostOf(l.substring(2)); if (h.isNotEmpty()) { kind = 0; title = h; sub = "Blocked, with its subdomains" } }
                else if (hosts != null) { kind = 0; title = hosts.groupValues[2]; sub = "Blocked, this exact host only" }
                shownAny = true
                val tone = if (kind == 0) badC else if (kind == 1) okC else mutedC
                val (row, bar, col) = barRow(ctx)
                paintBar(bar, tone)
                val t1 = txt(ctx, title, 15.5f, inkC, true); t1.maxLines = 1; t1.ellipsize = TextUtils.TruncateAt.END
                if (kind == 2) t1.typeface = android.graphics.Typeface.MONOSPACE
                val tags = LinearLayout(ctx); tags.orientation = LinearLayout.HORIZONTAL
                tagRow(ctx, tags, listOf(Pair(if (kind == 0) "Block rule" else if (kind == 1) "Allow rule" else "Rule", tone)))
                col.addView(t1); col.addView(txt(ctx, sub, 12f, mutedC), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(2) })
                col.addView(tags, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6) })
                val rm = txt(ctx, "Remove", 13.5f, accentInk, true)
                rm.setPadding(dp(10), dp(8), dp(10), dp(8))
                fx(rm, 10)
                rm.setOnClickListener {
                    val keep = AdBlock.userRules(act).split('\n').map { it.trimEnd('\r') }.toMutableList()
                    val at = keep.indexOfFirst { it.trim() == l }
                    if (at >= 0) keep.removeAt(at)
                    AdBlock.setUserRules(act, keep.joinToString("\n")) { act.runOnUiThread { drawCards(); flash("Rule removed") } }
                }
                row.addView(rm)
                if (kind != 2) {
                    val sw = PillToggle(ctx)
                    sw.checked = kind == 0
                    sw.onChange = { on -> AdBlock.userHost(act, title, on) { act.runOnUiThread { drawCards(); flash(if (on) title + " is blocked now" else title + " is allowed now") } } }
                    row.addView(toggleBox(ctx, sw, txt(ctx, if (kind == 0) "Blocked" else "Allowed", 10.5f, mutedC)), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(6) })
                }
                if (rulesCard.childCount > 0) rulesCard.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
                rulesCard.addView(row)
            }
            if (rulesCard.childCount > 0) listBox.addView(rulesCard, cardLp())
            if (!shownAny) {
                val c = card(ctx, 4)
                c.addView(txt(ctx, "No rules yet. Add a host above, or use Edit as text for adblock rules.", 13.5f, mutedC).also { it.setPadding(0, dp(12), 0, dp(12)) })
                listBox.addView(c, cardLp())
            }
        }
        val c = card(ctx, 16)
        c.addView(txt(ctx, "Custom filtering rules", 17f, inkC, true))
        c.addView(txt(ctx, "One rule per line. Adblock rules and hosts file lines both work.", 13f, mutedC).also { it.setPadding(0, dp(2), 0, dp(12)) })
        val ed = EditText(ctx)
        ed.setText(AdBlock.userRules(act))
        ed.typeface = android.graphics.Typeface.MONOSPACE
        ed.textSize = 13.5f
        ed.setTextColor(inkC)
        ed.minLines = 8
        ed.gravity = Gravity.TOP or Gravity.START
        ed.background = roundBg(fieldC, 12, lineSoft())
        ed.setPadding(dp(14), dp(12), dp(14), dp(12))
        ed.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        ed.setHorizontallyScrolling(true)
        c.addView(ed, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        c.addView(pill(ctx, "Apply", true) {
            flash("Applying the rules")
            AdBlock.setUserRules(act, ed.text.toString()) { act.runOnUiThread { flash("Rules applied"); drawCards() } }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(14) })
        textBox.addView(c, cardLp())
        textBox.addView(section(ctx, "EXAMPLES"))
        val ex = card(ctx, 6)
        val items = listOf(
            Pair("||example.org^", "blocks example.org and all its subdomains"),
            Pair("@@||example.org^", "unblocks example.org and all its subdomains"),
            Pair("127.0.0.1 example.org", "blocks example.org (but not its subdomains)"),
            Pair("! Here goes a comment.", "just a comment"),
            Pair("# Also a comment.", "just a comment"),
            Pair("/REGEX/", "blocks addresses matching the regular expression"))
        items.forEachIndexed { i, ex1 ->
            val r = LinearLayout(ctx); r.orientation = LinearLayout.VERTICAL; r.setPadding(0, dp(10), 0, dp(10))
            val code = txt(ctx, ex1.first, 13f, accent, true); code.typeface = android.graphics.Typeface.MONOSPACE
            code.background = roundBg(fieldC, 6); code.setPadding(dp(8), dp(3), dp(8), dp(3))
            r.addView(code, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            r.addView(txt(ctx, ex1.second, 13f, mutedC).also { d -> d.setPadding(dp(2), dp(4), 0, 0) })
            ex.addView(r)
            if (i < items.size - 1) ex.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        }
        textBox.addView(ex, cardLp())
        val toggle = pill(ctx, "Edit as text", false, true) {}
        toggle.setOnClickListener {
            val toText = textBox.visibility == View.GONE
            if (toText) ed.setText(AdBlock.userRules(act)) else drawCards()
            textBox.visibility = if (toText) View.VISIBLE else View.GONE
            cardsBox.visibility = if (toText) View.GONE else View.VISIBLE
            toggle.text = if (toText) "Back to rule cards" else "Edit as text"
        }
        outer.addView(cardsBox)
        outer.addView(textBox)
        outer.addView(toggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = dp(6) })
        drawCards()
        return outer
    }

    /** "Check the filtering": type a host name and see if it is blocked and which list does it. */
    private fun checkView(ctx: Context, start: String): View {
        val outer = LinearLayout(ctx)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(20), dp(14), dp(20), dp(24))
        val c = card(ctx, 16)
        c.addView(txt(ctx, "Check the filtering", 17f, inkC, true))
        c.addView(txt(ctx, "Check if a host name is filtered.", 13f, mutedC).also { it.setPadding(0, dp(2), 0, dp(12)) })
        val row = LinearLayout(ctx); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
        val ed = field(ctx, "ads.example.com", start)
        row.addView(ed, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val resBox = LinearLayout(ctx); resBox.orientation = LinearLayout.VERTICAL
        var run2: () -> Unit = {}
        fun show(answer: String, host: String) {
            resBox.removeAllViews()
            val lines = answer.split('\n')
            val first = lines[0]
            val isBlocked = first.startsWith("Blocked")
            val isOk = first.startsWith("Not blocked")
            val rc = card(ctx, 14)
            if (isBlocked || isOk) {
                val col = if (isBlocked) badC else okC
                val head = LinearLayout(ctx); head.orientation = LinearLayout.HORIZONTAL; head.gravity = Gravity.CENTER_VERTICAL
                val av = TextView(ctx); av.text = if (isBlocked) "\u2715" else "\u2713"; av.textSize = 18f; av.gravity = Gravity.CENTER; av.setTextColor(col)
                av.background = roundBg(tint(col, 0x2E), 12)
                head.addView(av, LinearLayout.LayoutParams(dp(44), dp(44)).also { it.rightMargin = dp(12) })
                val tc = LinearLayout(ctx); tc.orientation = LinearLayout.VERTICAL
                tc.addView(txt(ctx, if (isBlocked) "Blocked" else "Not blocked", 18f, col, true))
                tc.addView(txt(ctx, host, 13f, mutedC))
                head.addView(tc)
                rc.addView(head)
                val note = first.substringAfter(". ", "")
                if (note.isNotEmpty()) rc.addView(txt(ctx, note, 13.5f, inkC).also { it.setPadding(0, dp(10), 0, 0) })
                val detail = lines.drop(1).filter { it.isNotBlank() }
                rc.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).also { it.topMargin = dp(12) })
                if (detail.isNotEmpty()) {
                    val label = detail[0].trimEnd(':')
                    rc.addView(section(ctx, label.uppercase()))
                    detail.drop(1).forEach { d ->
                        val parts = d.removePrefix("\u2022 ").split('\u0001')
                        rc.addView(txt(ctx, parts[0], 15f, inkC).also { it.setPadding(0, dp(3), 0, 0) })
                        if (parts.size > 1 && parts[1].isNotEmpty()) rc.addView(txt(ctx, parts[1], 12f, mutedC).also { it.typeface = android.graphics.Typeface.MONOSPACE; it.setPadding(0, 0, 0, dp(3)) })
                    }
                } else {
                    rc.addView(section(ctx, "WHY"))
                    rc.addView(txt(ctx, if (isBlocked) "A general filter pattern blocks it." else "No list has a rule for this host.", 14.5f, inkC).also { it.setPadding(0, dp(2), 0, 0) })
                }
                val hostOnly = host.substringBefore('?').substringBefore(':')
                rc.addView(pill(ctx, if (isBlocked) "Unblock this host" else "Block this host", true) {
                    AdBlock.userHost(act, hostOnly, !isBlocked) { act.runOnUiThread { flash(if (isBlocked) hostOnly + " is allowed now" else hostOnly + " is blocked now"); run2() } }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(12) })
                rc.background = roundBg(cardC, 16, tint(col, 0x80))
            } else rc.addView(txt(ctx, answer, 15f, inkC))
            resBox.addView(rc, cardLp())
        }
        fun run() {
            val h = ed.text.toString().trim()
            resBox.removeAllViews()
            resBox.addView(txt(ctx, "Checking\u2026", 14f, mutedC).also { it.setPadding(dp(4), dp(12), 0, 0) })
            AdBlock.check(act, h) { answer -> act.runOnUiThread { show(answer, h.lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/')) } }
        }
        run2 = { run() }
        row.addView(pill(ctx, "Check", true) { run() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(10) })
        c.addView(row)
        outer.addView(c, cardLp())
        if (!adsOn) outer.addView(txt(ctx, "Ad blocking is switched off, so nothing is blocked right now. This shows what the lists would do.", 12.5f, mutedC).also { it.setPadding(dp(4), 0, dp(4), dp(10)) })
        outer.addView(resBox)
        if (start.isNotEmpty()) run()
        return outer
    }

    /** The requests pages made, blocked or processed, with a button to block or unblock a host. Like the query log in AdGuard Home. */
    private fun logView(ctx: Context, openCheck: (String) -> Unit): View {
        val outer = LinearLayout(ctx)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(20), dp(14), dp(20), dp(24))
        var mode = 0   // 0 all, 1 blocked, 2 processed
        val search = field(ctx, "Search domains")
        outer.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(10) })
        val chips = LinearLayout(ctx)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.gravity = Gravity.CENTER_VERTICAL
        outer.addView(chips, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(10) })
        var refill: () -> Unit = {}
        var drawChipsRef: () -> Unit = {}
        val painters = HashMap<String, MutableList<() -> Unit>>()
        val srcMap = HashMap<String, String>()   // blocked host -> the lists that block it
        val listBox = LinearLayout(ctx)
        listBox.orientation = LinearLayout.VERTICAL
        val fmt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
        fun fill() {
            val q = search.text.toString().trim().lowercase()
            listBox.removeAllViews()
            val all = QueryLog.list().filter { (mode == 0 || (mode == 1) == it.blocked) && (q.isEmpty() || it.host.contains(q)) }
            val reqs = all.sumOf { it.count }
            val sum = txt(ctx, if (all.isEmpty()) "0 requests" else String.format("%,d", all.size) + " hosts, " + String.format("%,d", reqs) + " requests" + (if (all.size > 300) " (newest 300 shown)" else ""), 13f, mutedC)
            sum.setPadding(dp(2), 0, 0, dp(8)); listBox.addView(sum)
            if (all.isEmpty()) {
                val c = card(ctx, 4)
                val e = txt(ctx, if (QueryLog.list().isEmpty()) "Nothing yet. Open a page and what it asks for shows up here. Private tabs are not logged." else "No requests match", 14f, mutedC)
                e.setPadding(0, dp(16), 0, dp(16)); c.addView(e)
                listBox.addView(c, cardLp())
            }
            val shown = all.take(300)
            painters.clear()
            val logCard = listCard(ctx)
            shown.forEachIndexed { idx, en ->
                val (row, bar, col) = barRow(ctx)
                val line1 = LinearLayout(ctx); line1.orientation = LinearLayout.HORIZONTAL; line1.gravity = Gravity.CENTER_VERTICAL
                val h = txt(ctx, en.host, 15.5f, inkC, true); h.maxLines = 1; h.ellipsize = TextUtils.TruncateAt.END
                val badge = txt(ctx, "", 12f, inkTone(badC), true)
                badge.background = roundBg(tint(badC, 0x24), 14); badge.setPadding(dp(8), dp(2), dp(8), dp(2))
                h.maxWidth = dp(250)
                line1.addView(h, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                line1.addView(badge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(8) })
                val meta = txt(ctx, "", 12f, mutedC)
                meta.maxLines = 1; meta.ellipsize = TextUtils.TruncateAt.END
                val tags = LinearLayout(ctx); tags.orientation = LinearLayout.HORIZONTAL
                col.addView(line1)
                col.addView(meta, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(2) })
                col.addView(tags, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6) })
                col.setOnClickListener { openCheck(en.host) }
                fx(col, 8)
                val sw = PillToggle(ctx)
                val swLbl = txt(ctx, "", 10.5f, mutedC)
                val swBox = toggleBox(ctx, sw, swLbl)
                // Repaints this row from the entry, in place, so a tap shows at once and the list never jumps.
                val paint = {
                    val sn = if (en.blocked) srcMap[en.host] else null
                    val parts = if (sn != null) splitSrc(sn) else null
                    val tone = if (parts != null && parts.first.isNotEmpty()) listTone(parts.first[0]) else mutedC
                    paintBar(bar, tone)
                    badge.text = "\u00D7" + en.count
                    val sb = android.text.SpannableStringBuilder("\u21B3 ")
                    val pg = if (en.page.isNotEmpty() && en.page != en.host) en.page.removePrefix("www.") else if (en.blocked) "" else "opened as a page"
                    if (pg.isNotEmpty()) sb.append(pg + "  \u00B7  ")
                    sb.append(fmt.format(java.util.Date(en.time)))
                    meta.text = sb
                    val tl = ArrayList<Pair<String, Int>>()
                    if (!en.blocked) tl.add(Pair("Processed", mutedC))
                    else if (parts != null) {
                        parts.first.take(2).forEach { n -> tl.add(Pair(if (n == "Your custom rules") "Your rules" else if (n == "a general filter rule") "General rule" else n, listTone(n))) }
                        val more = (parts.first.size - 2).coerceAtLeast(0)
                        if (parts.second.isNotEmpty()) tl.add(Pair(parts.second, mutedC)) else if (more > 0) tl.add(Pair("+$more", mutedC))
                    }
                    tagRow(ctx, tags, tl)
                    sw.checked = en.blocked
                    swLbl.text = if (en.blocked) "Blocked" else "Allowed"
                    sw.onChange = { on ->
                        QueryLog.setBlockedFor(en.host, on)
                        if (on) srcMap[en.host] = "Your custom rules" else srcMap.remove(en.host)
                        painters[en.host]?.forEach { it() }
                        drawChipsRef()
                        flash(if (on) en.host + " is blocked now" else en.host + " is allowed now")
                        AdBlock.userHost(act, en.host, on) {}
                    }
                }
                paint()
                painters.getOrPut(en.host) { ArrayList() }.add(paint)
                row.addView(swBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(8) })
                logCard.addView(row)
                if (idx < shown.size - 1) logCard.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            }
            if (shown.isNotEmpty()) listBox.addView(logCard, cardLp())
            val ask = shown.filter { it.blocked }.map { it.host }.distinct().filter { !srcMap.containsKey(it) }
            if (ask.isNotEmpty()) AdBlock.sourcesFor(act, ask) { m -> act.runOnUiThread { srcMap.putAll(m); painters.values.forEach { l -> l.forEach { it() } } } }
        }
        refill = { fill() }
        fun drawChips() {
            chips.removeAllViews()
            val every = QueryLog.list()
            val counts = intArrayOf(every.size, every.count { it.blocked }, every.count { !it.blocked })
            arrayOf("All", "Blocked", "Processed").forEachIndexed { i, name ->
                chips.addView(chip(ctx, name + " " + String.format("%,d", counts[i]), i == mode) { mode = i; drawChips(); fill() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(6) })
            }
            chips.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            chips.addView(pill(ctx, "\u21BB", false, true) { drawChips(); fill() })
            chips.addView(pill(ctx, "Clear", false, true) { QueryLog.clear(); drawChips(); fill() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(6); it.rightMargin = dp(16) })
        }
        drawChipsRef = { drawChips() }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) { fill() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        drawChips(); fill()
        outer.addView(listBox)
        return outer
    }

    /** Totals for the last 24 hours and the busiest hosts, like the dashboard in AdGuard Home. */
    private fun statsView(ctx: Context): View {
        val outer = LinearLayout(ctx)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(20), dp(14), dp(20), dp(24))
        var range = 0       // 0 = 24 hours, 1 = 7 days
        var listMode = 0    // 0 = most blocked, 1 = most requested
        val segRow = LinearLayout(ctx); segRow.orientation = LinearLayout.HORIZONTAL
        val body = LinearLayout(ctx); body.orientation = LinearLayout.VERTICAL
        outer.addView(segRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(10) })
        outer.addView(body)
        fun num(n: Long) = String.format("%,d", n)
        fun draw() {
            segRow.removeAllViews(); body.removeAllViews()
            arrayOf("24 hours", "7 days").forEachIndexed { i, n ->
                segRow.addView(chip(ctx, n, i == range) { range = i; draw() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(6) })
            }
            val hours = if (range == 0) 24 else 24 * 7
            val st = QueryLog.stats(hours)
            // buckets for the chart: one per hour, or one per calendar day for the week
            val nb = if (range == 0) 24 else 7
            val bt = LongArray(nb); val bb = LongArray(nb)
            val nowH = System.currentTimeMillis() / 3600000L
            if (range == 0) { for (k in 0 until 24) { bt[k] = st.perHourTotal[k]; bb[k] = st.perHourBlocked[k] } }
            else {
                val off = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3600000L
                val today = (nowH + off) / 24
                for (k in 0 until hours) {
                    val h = nowH - (hours - 1 - k)
                    val di = (today - (h + off) / 24).toInt()
                    if (di in 0..6) { bt[6 - di] += st.perHourTotal[k]; bb[6 - di] += st.perHourBlocked[k] }
                }
            }
            val total = bt.sum(); val blocked = bb.sum()
            val pct = if (total > 0) String.format("%.1f%%", blocked * 100.0 / total) else "0%"
            // the big card
            val big = card(ctx, 14)
            val cap = txt(ctx, "BLOCKED", 11f, mutedC); cap.letterSpacing = 0.08f
            big.addView(cap)
            val bn = txt(ctx, num(blocked), 44f, accentInk, true)
            big.addView(bn)
            big.addView(txt(ctx, "of " + num(total) + " requests  \u00B7  " + pct, 13.5f, mutedC))
            val mx = (bt.maxOrNull() ?: 0L).coerceAtLeast(1L)
            val bars = LinearLayout(ctx); bars.orientation = LinearLayout.HORIZONTAL; bars.gravity = Gravity.BOTTOM
            bars.setPadding(0, dp(14), 0, 0)
            for (k in 0 until nb) {
                val col = LinearLayout(ctx); col.orientation = LinearLayout.VERTICAL; col.gravity = Gravity.BOTTOM
                val tall = (bt[k].toFloat() / mx * dp(70)).toInt()
                val bl = if (bt[k] > 0) (bb[k].toFloat() / bt[k] * tall).toInt() else 0
                val rest = View(ctx); rest.background = roundBg(tint(mutedC, 0x66), 2)
                val hit = View(ctx); hit.background = roundBg(accent, 2)
                col.addView(rest, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(tall - bl, dp(2))))
                if (bl > 0) col.addView(hit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, bl))
                val gap = if (range == 0) 2 else 5
                bars.addView(col, LinearLayout.LayoutParams(0, dp(72), 1f).also { it.leftMargin = dp(gap); it.rightMargin = dp(gap) })
            }
            big.addView(bars)
            val ax = LinearLayout(ctx); ax.orientation = LinearLayout.HORIZONTAL; ax.setPadding(0, dp(6), 0, 0)
            if (range == 0) {
                ax.addView(txt(ctx, "24h ago", 11f, mutedC), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                ax.addView(txt(ctx, "now", 11f, mutedC))
            } else {
                val dayFmt = java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())
                for (k in 0 until 7) {
                    val t = txt(ctx, dayFmt.format(java.util.Date(System.currentTimeMillis() - (6 - k) * 86400000L)).take(3), 11f, mutedC)
                    t.gravity = Gravity.CENTER
                    ax.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
            big.addView(ax)
            body.addView(big, cardLp())
            // three tiles
            var bi = 0
            for (k in 1 until nb) if (bt[k] > bt[bi]) bi = k
            val busiest = if (total == 0L) "-" else if (range == 0) java.text.SimpleDateFormat("HH:00", java.util.Locale.getDefault()).format(java.util.Date((nowH - (23 - bi)) * 3600000L)) else java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(java.util.Date(System.currentTimeMillis() - (6 - bi) * 86400000L))
            fun tile(label: String, value: String, color: Int): LinearLayout {
                val c = card(ctx, 10)
                val l = txt(ctx, label, 10.5f, mutedC); l.letterSpacing = 0.06f
                c.addView(l); c.addView(txt(ctx, value, 21f, color, true))
                return c
            }
            val tiles = LinearLayout(ctx); tiles.orientation = LinearLayout.HORIZONTAL
            fun lp(first: Boolean) = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { if (!first) it.leftMargin = dp(8) }
            tiles.addView(tile("REQUESTS", num(total), inkC), lp(true))
            tiles.addView(tile("ALLOWED", num(total - blocked), inkTone(okC)), lp(false))
            tiles.addView(tile(if (range == 0) "BUSIEST HOUR" else "BUSIEST DAY", busiest, inkC), lp(false))
            body.addView(tiles, cardLp())
            // the chips and the list
            val chipRow = LinearLayout(ctx); chipRow.orientation = LinearLayout.HORIZONTAL
            arrayOf("Most blocked", "Most requested").forEachIndexed { i, n ->
                chipRow.addView(chip(ctx, n, i == listMode) { listMode = i; draw() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(6) })
            }
            body.addView(chipRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(4); it.bottomMargin = dp(10) })
            val rows = if (listMode == 0) QueryLog.topBlocked(10, hours) else QueryLog.topAll(10, hours)
            if (rows.isEmpty()) {
                val c = card(ctx, 4)
                c.addView(txt(ctx, "Nothing yet", 14f, mutedC).also { it.setPadding(0, dp(12), 0, dp(12)) })
                body.addView(c, cardLp())
            }
            val top = (rows.firstOrNull()?.second ?: 1).coerceAtLeast(1)
            val subs = HashMap<String, Pair<View, LinearLayout>>()
            val topCard = listCard(ctx)
            rows.forEachIndexed { idx, r ->
                val fr = FrameLayout(ctx)
                val (row, bar, col) = barRow(ctx)
                paintBar(bar, mutedC)
                val h = txt(ctx, r.first, 15.5f, inkC, true); h.maxLines = 1; h.ellipsize = TextUtils.TruncateAt.END
                val tags = LinearLayout(ctx); tags.orientation = LinearLayout.HORIZONTAL
                tags.visibility = View.GONE
                col.addView(h)
                col.addView(txt(ctx, if (listMode == 0) "blocked" else "requests", 12f, mutedC), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(2) })
                val track = FrameLayout(ctx); track.background = roundBg(lineC, 2)
                val meter = View(ctx); meter.background = roundBg(if (listMode == 0) accent else mutedC, 2)
                track.addView(meter, FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT))
                col.addView(track, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4)).also { it.topMargin = dp(8); it.rightMargin = dp(12) })
                track.post { val lpm = meter.layoutParams; lpm.width = (track.width * r.second.toFloat() / top).toInt().coerceAtLeast(dp(4)); meter.layoutParams = lpm }
                col.addView(tags, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6) })
                if (listMode == 0) subs[r.first] = Pair(bar, tags)
                row.addView(txt(ctx, num(r.second.toLong()), 15f, if (listMode == 0) accentInk else inkC, true))
                fr.addView(row)
                topCard.addView(fr)
                if (idx < rows.size - 1) topCard.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
            }
            if (rows.isNotEmpty()) body.addView(topCard, cardLp())
            if (listMode == 0 && rows.isNotEmpty()) AdBlock.sourcesFor(act, rows.map { it.first }) { m ->
                act.runOnUiThread {
                    m.forEach { (host, src) ->
                        val t = subs[host] ?: return@forEach
                        val parts = splitSrc(src)
                        if (parts.first.isNotEmpty()) paintBar(t.first, listTone(parts.first[0]))
                        val tl = ArrayList<Pair<String, Int>>()
                        parts.first.take(2).forEach { n -> tl.add(Pair(if (n == "Your custom rules") "Your rules" else if (n == "a general filter rule") "General rule" else n, listTone(n))) }
                        val more = (parts.first.size - 2).coerceAtLeast(0)
                        if (parts.second.isNotEmpty()) tl.add(Pair(parts.second, mutedC)) else if (more > 0) tl.add(Pair("+$more", mutedC))
                        tagRow(ctx, t.second, tl)
                    }
                }
            }
        }
        draw()
        return outer
    }

    private fun showShield(t: Tab) {
        Shield.flush()
        val ctx = ContextThemeWrapper(act, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert)
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(24), dp(20), dp(24), 0)
        fun text(s: String, size: Float, color: Int, bold: Boolean = false): TextView {
            val v = TextView(ctx)
            v.text = s; v.textSize = size; v.setTextColor(color)
            if (bold) v.setTypeface(null, android.graphics.Typeface.BOLD)
            return v
        }
        fun rounded(c: Int, r: Int = 3) = GradientDrawable().also { it.cornerRadius = dp(r).toFloat(); it.setColor(c) }
        val on = adsOn
        // header: shield, "Shield is on" and the date counting started
        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val ic = text("\uD83D\uDEE1\uFE0F", 22f, inkC)
        head.addView(ic)
        val ht = text(if (on) "Shield is on" else "Shield is off", 18f, inkC, true)
        ht.setPadding(dp(10), 0, 0, 0)
        head.addView(ht, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        // the switch that turns ad blocking on and off. Only the title and the status line change, so the panel is not drawn again.
        val mainSw = Switch(ctx)
        styleSwitch(mainSw)
        mainSw.isChecked = on
        // "AD BLOCKING" over a bold On or Off beside the switch, same as in the filters window
        val swLbl = LinearLayout(ctx); swLbl.orientation = LinearLayout.VERTICAL; swLbl.gravity = Gravity.END
        val swCap = text("AD BLOCKING", 10.5f, mutedC, true); swCap.letterSpacing = 0.08f
        val swState = text("", 15f, accentInk, true); swState.gravity = Gravity.END
        swLbl.addView(swCap); swLbl.addView(swState)
        fun showState(v: Boolean) { swState.text = if (v) "On" else "Off"; swState.setTextColor(if (v) accentInk else mutedC) }
        showState(on)
        head.addView(swLbl, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(10) })
        head.addView(mainSw)
        box.addView(head)
        val since = Shield.since()
        if (since.isNotEmpty()) { val sn = text("Counting since $since", 12f, mutedC); sn.setPadding(0, dp(4), 0, 0); box.addView(sn) }
        val st = text(AdBlock.status(), 12f, mutedC); st.setPadding(0, dp(2), 0, 0)
        st.visibility = if (on) View.VISIBLE else View.INVISIBLE
        box.addView(st)
        var syncing = false
        fun applyOn(v: Boolean) {
            ht.text = if (v) "Shield is on" else "Shield is off"
            showState(v)
            st.text = AdBlock.status()
            st.visibility = if (v) View.VISIBLE else View.INVISIBLE
        }
        mainSw.setOnCheckedChangeListener { _, v -> if (!syncing) { setAdblock(v); applyOn(v) } }
        val ml = text("Filters, rules and logs  \u203A", 13.5f, accent, true)
        ml.setPadding(0, dp(8), 0, dp(4))
        fx(ml, 8)
        ml.setOnClickListener {
            // the panel drops away while the filters window rises, and when the filters window closes they swap back
            val pv = shieldDlg?.window?.decorView
            pv?.animate()?.translationY(resources.displayMetrics.heightPixels * 0.9f)?.setDuration(230)?.setInterpolator(android.view.animation.AccelerateInterpolator(1.6f))?.start()
            showShieldPage(0) {
                if (adsOn != mainSw.isChecked) { syncing = true; mainSw.isChecked = adsOn; syncing = false; applyOn(adsOn) }
                pv?.animate()?.translationY(0f)?.setDuration(300)?.setInterpolator(android.view.animation.DecelerateInterpolator(2f))?.start()
            }
        }
        box.addView(ml)
        // big number and the week as seven bars
        val hero = LinearLayout(ctx)
        hero.orientation = LinearLayout.HORIZONTAL
        hero.gravity = Gravity.TOP
        hero.setPadding(0, dp(16), 0, dp(4))
        val numCol = LinearLayout(ctx); numCol.orientation = LinearLayout.VERTICAL
        numCol.addView(text(Shield.week().toString(), 44f, accent, true))
        numCol.addView(text("blocked this week", 14f, mutedC))
        hero.addView(numCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val d = Shield.days()
        val mx = (d.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val bars = LinearLayout(ctx)
        bars.orientation = LinearLayout.HORIZONTAL
        bars.gravity = Gravity.BOTTOM
        for (k in 0..6) {
            val h = dp(6) + ((d[k].toFloat() / mx) * dp(36)).toInt()
            val bar = View(ctx)
            bar.background = rounded(if (k == 6) accent else lineC, 2)
            bars.addView(bar, LinearLayout.LayoutParams(dp(8), h).also { it.leftMargin = dp(4) })
        }
        // the graph sits level with the big number and Show stats level with the line under it
        val bshow = text("Show stats  ▾", 13f, accent, true)
        val rightCol = LinearLayout(ctx); rightCol.orientation = LinearLayout.VERTICAL; rightCol.gravity = Gravity.END
        rightCol.addView(bars, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)).also { it.gravity = Gravity.END })
        bshow.gravity = Gravity.END; bshow.setPadding(dp(8), dp(4), 0, dp(4))
        rightCol.addView(bshow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.gravity = Gravity.END; it.topMargin = dp(10) })
        hero.addView(rightCol)
        box.addView(hero)
        // what was blocked, each with its own colour dot
        val cats = listOf(
            Triple("Ads and trackers", Shield.total(Shield.ADS), accent),
            Triple("Tracking parameters", Shield.total(Shield.PARAMS), 0xFF4F8CFF.toInt()),
            Triple("Pop-ups", Shield.total(Shield.POPUPS), 0xFF4CC38A.toInt()),
            Triple("Moved to HTTPS", Shield.total(Shield.HTTPS), 0xFFE5484D.toInt()),
            Triple("Permission requests", Shield.total(Shield.PERMS), 0xFF9B7BFF.toInt())
        )
        val bhead = LinearLayout(ctx)
        bhead.orientation = LinearLayout.HORIZONTAL
        bhead.gravity = Gravity.CENTER_VERTICAL
        bhead.setPadding(0, dp(4), 0, dp(2))
        val bh = text("BLOCKED", 11f, mutedC)
        bh.letterSpacing = 0.08f
        bhead.addView(bh, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(bhead)
        val blockedBox = LinearLayout(ctx)
        blockedBox.orientation = LinearLayout.VERTICAL
        blockedBox.visibility = View.GONE
        box.addView(blockedBox)
        val toggleStats = View.OnClickListener {
            val open = blockedBox.visibility != View.VISIBLE
            blockedBox.visibility = if (open) View.VISIBLE else View.GONE
            bshow.text = if (open) "Hide stats  ▴" else "Show stats  ▾"
        }
        bhead.setOnClickListener(toggleStats)
        bshow.setOnClickListener(toggleStats)
        fun row(label: String, value: String, dot: Int) {
            val r = LinearLayout(ctx)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(0, dp(7), 0, dp(7))
            val dv = View(ctx); dv.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(dot) }
            r.addView(dv, LinearLayout.LayoutParams(dp(9), dp(9)).also { it.rightMargin = dp(10) })
            r.addView(text(label, 15f, inkC), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(text(value, 15f, mutedC, true))
            blockedBox.addView(r)
        }
        row("On this page", t.blocked.toString(), mutedC)
        cats.forEach { row(it.first, it.second.toString(), it.third) }
        val sec = text("PROTECTION", 11f, mutedC)
        sec.letterSpacing = 0.08f
        sec.setPadding(0, dp(16), 0, dp(2))
        box.addView(sec)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        // columns for the protection settings: read the real window size, and treat any sideways screen as wide
        val dm = act.resources.displayMetrics
        val winDp = (maxOf(dm.widthPixels, 1) / dm.density).toInt()
        val sideways = act.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val cols = if (winDp >= 560 || sideways) 2 else 1
        val wide = cols > 1
        val items = ArrayList<View>()   // the protection settings, laid out in two columns on wide screens so nothing needs scrolling
        fun toggle(label: String, caption: String, isOn: Boolean, change: (Boolean) -> Unit) {
            val r = LinearLayout(ctx)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(0, dp(7), 0, dp(7))
            val col = LinearLayout(ctx); col.orientation = LinearLayout.VERTICAL
            col.addView(text(label, 15f, inkC))
            col.addView(text(caption, 12f, mutedC))
            r.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val sw = Switch(ctx)
            sw.isChecked = isOn
            sw.thumbTintList = android.content.res.ColorStateList(states, intArrayOf(accent, if (light) 0xFFFFFFFF.toInt() else 0xFFB8BFCC.toInt()))
            sw.trackTintList = android.content.res.ColorStateList(states, intArrayOf((accent and 0x00FFFFFF) or 0x66000000, lineC))
            sw.setOnCheckedChangeListener { _, v -> change(v) }
            r.addView(sw)
            fx(r, 12)
            r.setOnClickListener { sw.toggle() }
            items.add(r)
        }
        toggle("HTTPS-only mode", "Opens sites securely", Shield.httpsOn) { Shield.httpsOn = it }
        toggle("Remove tracking parameters", "Cleans links you open and share", Shield.stripOn) { Shield.stripOn = it }
        toggle("Send Do Not Track", "Asks sites not to follow you", Shield.dntOn) { Shield.dntOn = it }
        toggle("Block third-party cookies", "May break some sign-ins", Shield.thirdOff) { Shield.thirdOff = it; applyShield() }
        toggle("Reduce fingerprinting", "Gives sites a generic device", Shield.fpOn) { Shield.fpOn = it }
        toggle("Warn about dangerous sites", "Android safe browsing", Shield.safeOn) { Shield.safeOn = it; applyShield() }
        fun choice(label: String, caption: String, cur: String, change: (String) -> Unit) {
            val col = LinearLayout(ctx); col.orientation = LinearLayout.VERTICAL
            col.setPadding(0, dp(7), 0, dp(7))
            col.addView(text(label, 15f, inkC))
            col.addView(text(caption, 12f, mutedC))
            val seg = LinearLayout(ctx); seg.orientation = LinearLayout.HORIZONTAL
            seg.setPadding(0, dp(8), 0, 0)
            val opts = listOf("ask" to "Ask", "always" to "Always", "off" to "Off")
            val views = ArrayList<TextView>()
            fun paint(sel: String) {
                views.forEachIndexed { i, v ->
                    val on = opts[i].first == sel
                    v.setTextColor(if (on) (if (light) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()) else inkC)
                    v.background = rounded(if (on) accent else lineC, 14)
                }
            }
            opts.forEach { (k, n) ->
                val v = text(n, 14f, inkC, true)
                v.gravity = Gravity.CENTER
                v.setPadding(dp(18), dp(7), dp(18), dp(7))
                v.setOnClickListener { change(k); paint(k) }
                fx(v, 14)
                views.add(v)
                seg.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(8) })
            }
            paint(cur)
            col.addView(seg)
            items.add(col)
        }
        choice("Camera and microphone", "What to do when a site asks", Shield.camMode) { Shield.camMode = it }
        choice("Location", "What to do when a site asks", Shield.locMode) { Shield.locMode = it }
        if (wide) {
            var k = 0
            while (k < items.size) {
                val rowL = LinearLayout(ctx); rowL.orientation = LinearLayout.HORIZONTAL
                for (c in 0 until cols) {
                    val v = items.getOrNull(k + c)
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    if (c > 0) lp.leftMargin = dp(12)
                    if (c < cols - 1) lp.rightMargin = dp(12)
                    rowL.addView(v ?: View(ctx), lp)
                }
                box.addView(rowL)
                k += cols
            }
        } else items.forEach { box.addView(it) }
        val note = text("Fingerprinting and cookie changes apply to pages you open next.", 12f, mutedC)
        note.setPadding(0, dp(10), 0, dp(8)); box.addView(note)
        // the list runs down behind the buttons and fades out, gone by the bottom of the Done button, like the filters window
        note.setPadding(0, dp(10), 0, dp(8))
        box.setPadding(dp(24), dp(20), dp(24), dp(44))
        val sc = android.widget.ScrollView(ctx)
        sc.isVerticalScrollBarEnabled = false
        sc.isVerticalFadingEdgeEnabled = true
        sc.setFadingEdgeLength(dp(100))
        sc.addView(box)
        var dl: AlertDialog? = null
        val frame = FrameLayout(ctx)
        frame.addView(sc, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(32) })   // the list ends just inside the top of the buttons, so the fade is fully gone there and nothing shows through Clear data or Done
        val btnRow = LinearLayout(ctx)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.gravity = Gravity.CENTER_VERTICAL
        btnRow.setPadding(dp(20), 0, dp(20), 0)
        btnRow.addView(pill(ctx, "Clear data", false) { showClearData() })
        btnRow.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        btnRow.addView(pill(ctx, "Done", true) { dl?.dismiss() })
        frame.addView(btnRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        val outer = LinearLayout(ctx)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(0, 0, 0, dp(16) + navH())
        outer.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        AlertDialog.Builder(ctx).setView(outer)
            .create().also {
                dl = it
                shieldDlg = it
                it.show(); themeDialog(it)
                run { val dm0 = act.resources.displayMetrics; val wd = (maxOf(dm0.widthPixels, 1) / dm0.density).toInt(); dockWindow(it.window, barC, if (wd >= 600) dp(520) else dm0.widthPixels, ViewGroup.LayoutParams.WRAP_CONTENT); slideIn(it.window); it.window?.decorView?.post { val h = it.window?.decorView?.height ?: 0; if (h > 0) { panelH = h; panelHKey = screenKey() } } }
                // the columns depend on the screen shape, so a rotation builds the panel again
                val sz = { if (flashFn == null) { resizers.clear(); it.window?.setWindowAnimations(0); it.dismiss(); showShield(t) } }
                resizers.add(sz)
                it.setOnDismissListener { resizers.remove(sz) }
            }
    }

    // sites the person allowed during this session, so a call doesn't ask again at every reload
    private val sitePermOk = HashSet<String>()

    /** Applies the Shield setting for camera, microphone or location. Off blocks, Always allows and Ask shows a box. */
    private fun sitePermission(host: String, what: String, mode: String, done: (Boolean) -> Unit) {
        if (mode == "off") { Shield.count(Shield.PERMS); act.toast("Blocked a $what request"); done(false); return }
        if (mode == "always" || sitePermOk.contains("$host/$what")) { done(true); return }
        val ctx = ContextThemeWrapper(act, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert)
        var answered = false
        val name = if (host.isEmpty()) "This page" else host
        AlertDialog.Builder(ctx).setTitle("Use your $what?")
            .setMessage("$name wants to use your $what.")
            .setPositiveButton("Allow") { _, _ -> answered = true; sitePermOk.add("$host/$what"); done(true) }
            .setNegativeButton("Block") { _, _ -> answered = true; Shield.count(Shield.PERMS); done(false) }
            .setOnDismissListener { if (!answered) { Shield.count(Shield.PERMS); done(false) } }
            .create().also { it.show(); themeDialog(it) }
    }

    /** The app's theme setting, sent by the library: "system", "light" or "dark". */
    // ---------- password autofill (the vault is in the library page, see web/js/06-vault.js) ----------
    // The page may only say "a login field was tapped" and "a login form was sent". Passwords never travel to the page through a bridge:
    // the app puts them in with evaluateJavascript after the person taps the chip, and only on the site the logins were saved for.
    private var afOn = prefs.getBoolean("autofill", true)
    private var afChip: View? = null
    private var afHideRun: Runnable? = null
    private var lastSubmit = 0L

    fun setAutofill(on: Boolean) { afOn = on; prefs.edit().putBoolean("autofill", on).apply(); if (!on) hideAf() }
    fun autofillOn(): Boolean = afOn

    // The vault's autofill choices, sent by the library page: copy the one-time code, ask to save, how sites match, and sites to leave alone.
    private var afTotp = true
    private var afAsk = true
    private var afMatch = "base"
    fun setAfOpts(json: String) {
        try {
            val o = JSONObject(json)
            afTotp = o.optBoolean("totp", true); afAsk = o.optBoolean("ask", true); afMatch = o.optString("match", "base")
            val b = o.optJSONArray("block"); val set = HashSet<String>()
            if (b != null) for (i in 0 until b.length()) set.add(b.getString(i))
            prefs.edit().putStringSet("pwnever", set).apply()
        } catch (e: Exception) { }
    }
    private fun afBlocked(host: String) = (prefs.getStringSet("pwnever", emptySet()) ?: emptySet()).any { x -> host.removePrefix("www.").let { it == x || it.endsWith(".$x") } }
    fun vaultLocked() { hideAf() }

    private val AF_JS = """(function(){try{
if(window.top!==window||!window.kdpw)return;
function vis(e){try{var r=e.getBoundingClientRect();if(r.width<2||r.height<2)return false;var s=getComputedStyle(e);return s.visibility!=='hidden'&&s.display!=='none'}catch(x){return false}}
function ty(e){return (e.type||'text').toLowerCase()}
function isPw(e){return !!e&&e.tagName==='INPUT'&&ty(e)==='password'}
function isUser(e){if(!e||e.tagName!=='INPUT')return false;var t=ty(e);if(t!=='text'&&t!=='email'&&t!=='tel')return false;var ac=(e.autocomplete||'').toLowerCase();if(ac.indexOf('username')>=0||ac.indexOf('email')>=0)return true;var s=((e.name||'')+' '+(e.id||'')+' '+(e.placeholder||'')+' '+(e.getAttribute('aria-label')||'')).toLowerCase();return /user|login|e-?mail|account|phone/.test(s)}
function isOtp(e){if(!e||e.tagName!=='INPUT')return false;var t=ty(e),ac=(e.autocomplete||'').toLowerCase();if(ac.indexOf('one-time-code')>=0)return true;if(t!=='text'&&t!=='tel'&&t!=='number')return false;if(ac.indexOf('cc-')===0||ac.indexOf('username')>=0)return false;var s=((e.name||'')+' '+(e.id||'')+' '+(e.placeholder||'')+' '+(e.getAttribute('aria-label')||'')).toLowerCase();if(/card|cvv|cvc|csc/.test(s))return false;if(e.maxLength===1){var sb=e.parentNode?e.parentNode.querySelectorAll('input'):[],n=0,i;for(i=0;i<sb.length;i++)if(sb[i].maxLength===1)n++;if(n>=4&&n<=8)return true}return /otp|totp|one.?time|2fa|two.?factor|mfa|verification.?code|verify.?code|auth(entication|enticator)?.?code|security.?code|passcode|6.?digit/.test(s)}
function pwFields(){return [].filter.call(document.querySelectorAll('input[type=password]'),vis)}
function userFor(p){var all=[].slice.call((p&&p.form?p.form:document).querySelectorAll('input')),i=all.indexOf(p),k,t;for(k=i-1;k>=0;k--){t=ty(all[k]);if((t==='text'||t==='email'||t==='tel')&&vis(all[k]))return all[k]}return null}
document.addEventListener('focusin',function(ev){var e=ev.target;if(isOtp(e)){kdpw.focus('otp')}else if(isPw(e)){kdpw.focus((e.autocomplete||'').toLowerCase()==='new-password'||(e.form?e.form.querySelectorAll('input[type=password]').length:pwFields().length)>1?'newpw':'pw')}else if(isUser(e)){kdpw.focus('user')}},true);
function grab(form){var fs=form&&form.querySelectorAll?[].slice.call(form.querySelectorAll('input[type=password]')):pwFields(),p=null,i;for(i=0;i<fs.length;i++){if(fs[i].value){p=fs[i];break}}if(!p)return;var u=userFor(p);kdpw.submit(u?u.value:'',p.value)}
document.addEventListener('submit',function(ev){try{grab(ev.target)}catch(x){}},true);
document.addEventListener('click',function(ev){try{var b=ev.target.closest&&ev.target.closest('button,input[type=submit],input[type=button],[role=button]');if(!b)return;var tx=(b.innerText||b.value||'');if(b.type==='submit'||/log|sign|continue|submit|register|create|join|enter|next/i.test(tx))grab(b.form||null)}catch(x){}},true);
document.addEventListener('keydown',function(ev){try{if(ev.key==='Enter'&&isPw(ev.target)&&ev.target.value)grab(ev.target.form||null)}catch(x){}},true);
}catch(e){}})();"""

    /** Puts a login (or, with strong = true, a new password in every password box) into the page. */
    private fun fillJs(user: String, pass: String, strong: Boolean): String = """(function(u,p,all){try{
function vis(e){try{var r=e.getBoundingClientRect();if(r.width<2||r.height<2)return false;var s=getComputedStyle(e);return s.visibility!=='hidden'&&s.display!=='none'}catch(x){return false}}
function setv(e,v){var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');d.set.call(e,v);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))}
var pws=[].filter.call(document.querySelectorAll('input[type=password]'),vis),ae=document.activeElement;
var pw=(ae&&ae.tagName==='INPUT'&&ae.type==='password')?ae:pws[0];
if(u){var us=null,t=ae&&ae.tagName==='INPUT'?(ae.type||'text').toLowerCase():'';
if(t==='text'||t==='email'||t==='tel')us=ae;
else{var ins=[].slice.call(((pw&&pw.form)||document).querySelectorAll('input')),i=pw?ins.indexOf(pw)-1:ins.length-1,k;
for(k=i;k>=0;k--){var tt=(ins[k].type||'text').toLowerCase();if((tt==='text'||tt==='email'||tt==='tel')&&vis(ins[k])){us=ins[k];break}}
if(!us&&!pw){for(k=0;k<ins.length;k++){var t2=(ins[k].type||'text').toLowerCase();if((t2==='text'||t2==='email'||t2==='tel')&&vis(ins[k])){us=ins[k];break}}}}
if(us)setv(us,u)}
if(p){if(all){pws.forEach(function(e){setv(e,p)})}else if(pw){setv(pw,p)}}
}catch(e){}})(${JSONObject.quote(user)},${JSONObject.quote(pass)},$strong);"""

    /** Puts a one-time code into the box that has focus. Boxes that take one digit each (six small boxes in a row) get a digit apiece. */
    private fun fillOtpJs(code: String): String = """(function(c){try{
function vis(e){try{var r=e.getBoundingClientRect();if(r.width<2||r.height<2)return false;var s=getComputedStyle(e);return s.visibility!=='hidden'&&s.display!=='none'}catch(x){return false}}
function setv(e,v){var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');d.set.call(e,v);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))}
var ae=document.activeElement;if(!ae||ae.tagName!=='INPUT')return;
if(ae.maxLength===1){var all=[].filter.call(document.querySelectorAll('input'),function(x){return vis(x)&&x.maxLength===1}),i=all.indexOf(ae);
while(i>0&&all[i-1].parentNode&&(all[i-1].parentNode===ae.parentNode||all[i-1].parentNode.parentNode===ae.parentNode.parentNode))i--;
for(var k=0;k<c.length&&i+k<all.length;k++)setv(all[i+k],c.charAt(k));
var last=all[Math.min(i+c.length,all.length)-1];if(last)last.focus();}
else setv(ae,c);
}catch(e){}})(${JSONObject.quote(code)});"""

    private fun hideAf() {
        afHideRun?.let { removeCallbacks(it) }; afHideRun = null
        afChip?.let { (it.parent as? ViewGroup)?.removeView(it) }
        afChip = null
    }

    private fun showAfChip(label: String, ms: Long = 25000L, onTap: (View) -> Unit) {
        hideAf()
        val v = pill(context, label, true, true) { }
        v.setOnClickListener { onTap(v) }
        v.elevation = dp(6).toFloat()
        content.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = dp(14) })
        afChip = v
        val r = Runnable { hideAf() }
        afHideRun = r
        postDelayed(r, ms)
    }

    private fun afHost(t: Tab): String? {
        val u = Uri.parse(t.web.url ?: return null)
        return if (u.scheme == "https") u.host else null   // never offered on plain http
    }

    private fun onFormFocus(t: Tab, kind: String) {
        if (!afOn || t !== current || !isOpen) return
        val host = afHost(t) ?: return
        if (!Vault.exists(act) || afBlocked(host)) return
        if (!Vault.open) { showAfChip("Unlock passwords") { askUnlock { onFormFocus(t, kind) } }; return }
        if (kind == "otp") {
            val withCode = Vault.match(host, afMatch).filter { it.totp.isNotEmpty() && Totp.parse(it.totp) != null }
            if (withCode.isEmpty()) return
            val say = if (withCode.size == 1) "Fill code" else "Fill code (" + withCode.size + ")"
            showAfChip(say) { v ->
                if (withCode.size == 1) { fillCode(t, withCode[0]); return@showAfChip }
                val items = ArrayList<MItem>()
                withCode.forEach { l -> items.add(MItem(l.user.ifEmpty { l.name }, sub = if (l.user.isNotEmpty()) l.name else null) { fillCode(t, l) }) }
                showThemedMenu(v, false, items, keepFocus = true)
            }
            return
        }
        val m = Vault.match(host, afMatch)
        val strong = kind == "newpw"
        if (m.isEmpty() && !strong) return
        val label = if (m.size == 1 && !strong) "Fill " + m[0].user.ifEmpty { m[0].name } else if (m.isEmpty()) "Suggest a strong password" else "Passwords (" + m.size + ")"
        showAfChip(label) { v ->
            if (m.size == 1 && !strong) { fillLogin(t, m[0]); return@showAfChip }
            val items = ArrayList<MItem>()
            m.forEach { l -> items.add(MItem(l.user.ifEmpty { l.name }, sub = if (l.user.isNotEmpty()) l.name else null) { fillLogin(t, l) }) }
            if (strong) items.add(MItem("Use a strong password") { fillStrong(t) })
            showThemedMenu(v, false, items, keepFocus = true)
        }
    }

    private fun fillLogin(t: Tab, l: Vault.Login) {
        val host = afHost(t) ?: return
        if (Vault.match(host, afMatch).none { it.id == l.id }) return   // the page changed under the chip
        t.web.evaluateJavascript(fillJs(l.user, l.pass, false), null)
        if (afTotp) act.evalJs("(function(){try{KD.vaultTotp(" + JSONObject.quote(l.id) + ")}catch(e){}})()") { }
        hideAf()
    }

    private fun fillCode(t: Tab, l: Vault.Login) {
        val host = afHost(t) ?: return
        if (Vault.match(host, afMatch).none { it.id == l.id }) return
        val code = Totp.parse(l.totp)?.code() ?: return
        t.web.evaluateJavascript(fillOtpJs(code), null)
        hideAf()
    }

    private fun fillStrong(t: Tab) {
        if (afHost(t) == null) return
        t.web.evaluateJavascript(fillJs("", Vault.generate(20), true), null)
        hideAf()
        act.toast("Strong password filled in")
    }

    private fun onFormSubmit(t: Tab, user: String, pass: String) {
        val nowMs = System.currentTimeMillis()
        if (!afOn || !afAsk || t.priv || pass.isEmpty() || nowMs - lastSubmit < 3000L || t !== current) return
        val host = afHost(t) ?: return
        if (!Vault.exists(act)) return
        if (afBlocked(host)) return
        if (Vault.open && Vault.match(host, afMatch).any { it.user.equals(user, true) && it.pass == pass }) return
        lastSubmit = nowMs
        val url = t.web.url ?: return
        postDelayed({
            if (t === current && isOpen && normalTabs.contains(t)) {
                showAfChip("Save password?", 40000L) { v ->
                    showThemedMenu(v, false, listOf(
                        MItem("Save to Passwords", sub = if (user.isNotEmpty()) user else host) { saveLogin(url, user, pass) },
                        MItem("Not now") { hideAf() },
                        MItem("Never for this site") { neverSave(host); hideAf() }
                    ), keepFocus = true)
                }
            }
        }, 1200L)
    }

    private fun neverSave(host: String) {
        val set = HashSet(prefs.getStringSet("pwnever", emptySet()) ?: emptySet())
        set.add(host.removePrefix("www."))
        prefs.edit().putStringSet("pwnever", set).apply()
        act.evalJs("(function(){try{KD.vaultBlockAdd(" + JSONObject.quote(host) + ")}catch(e){}})()") { }
        act.toast("Won’t ask again for this site")
    }

    private fun saveLogin(url: String, user: String, pass: String) {
        hideAf()
        val go = {
            act.evalJs("(function(){try{return KD.vaultSaveLogin(" + JSONObject.quote(url) + "," + JSONObject.quote(user) + "," + JSONObject.quote(pass) + ")}catch(e){return 'bad'}})()") { r ->
                act.toast(when (r) { "added" -> "Password saved"; "updated" -> "Password updated"; "same" -> "Already saved"; else -> "Couldn’t save it" })
            }
        }
        if (Vault.open) go() else askUnlock { go() }
    }

    /** Opens the vault from the browser: with the phone's lock if that is on, otherwise with a box for the master password. */
    private fun askUnlock(done: () -> Unit) {
        hideAf()
        if (Vault.quickOn(act)) {
            val id = "q" + System.nanoTime()
            Vault.wait(id) { ok -> if (ok) done() else unlockSheet(done) }
            act.js("try{KD.vaultUnlockQuick(" + JSONObject.quote(id) + ")}catch(e){}")
            return
        }
        unlockSheet(done)
    }

    private fun unlockSheet(done: () -> Unit) {
        val ctx: Context = act
        val box = LinearLayout(ctx); box.orientation = LinearLayout.VERTICAL
        val f = field(ctx, "Master password")
        f.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val err = txt(ctx, "That isn’t the master password.", 13f, badC)
        err.visibility = View.GONE
        err.setPadding(dp(4), dp(8), 0, 0)
        box.addView(f); box.addView(err)
        sheet(ctx, "Unlock passwords", "Type your master password.", box, "Unlock") { d ->
            val pw = f.text.toString()
            if (pw.isEmpty()) return@sheet
            val id = "p" + System.nanoTime()
            Vault.wait(id) { ok -> if (ok) { d.dismiss(); done() } else { err.visibility = View.VISIBLE } }
            act.js("try{KD.vaultUnlockPw(" + JSONObject.quote(pw) + "," + JSONObject.quote(id) + ")}catch(e){}")
        }
    }

    var themeMode = "system"

    private fun showClearData() {
        val ctx = ContextThemeWrapper(act, if (light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert)
        val items = arrayOf("Cookies and site data", "Cache", "Back and forward history", "Shield statistics", "Query log")
        val on = booleanArrayOf(true, true, false, false, false)
        AlertDialog.Builder(ctx).setTitle("Clear browsing data")
            .setMultiChoiceItems(items, on) { _, i, v -> on[i] = v }
            .setPositiveButton("Clear") { _, _ ->
                if (on[0]) {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                }
                if (on[1]) (normalTabs + privateTabs).forEach { try { it.web.clearCache(true) } catch (e: Exception) { } }
                if (on[2]) { (normalTabs + privateTabs).forEach { try { it.web.clearHistory(); it.web.clearFormData() } catch (e: Exception) { } }; suggest.clearVisited(); prefs.edit().remove("visited").apply() }
                if (on[3]) { Shield.resetStats(); QueryLog.resetStats() }
                if (on[4]) QueryLog.clear()
                act.toast("Browsing data cleared")
            }
            .setNegativeButton("Cancel", null)
            .create().also { it.show(); themeDialog(it) }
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
        refreshStar()   // the link may have been changed or deleted in the library meanwhile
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
                // the app always starts on the library. The tabs are kept but not loaded until the browser is opened, so nothing loads before the filter lists are ready
                prefs.edit().putBoolean("open", false).apply()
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
