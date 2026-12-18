package app.flump.klickdock

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.util.concurrent.Executors

/**
 * The library (the web interface in the web/ folder) runs in a WebView. This class is the bridge it talks to: opening links in the
 * built-in browser or another browser, reading page titles and icons, checking links, saving backups, and updating the app.
 */
@SuppressLint("SetJavaScriptEnabled")
class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var browser: BrowserView
    private lateinit var updater: Updater
    private val pool = Executors.newFixedThreadPool(6)
    private var dark = true
    private var pageReady = false
    private var pendingShare: String? = null
    /** The address bar's search page, with %s where the words go. The library sends it. */
    @Volatile var searchUrl = "https://duckduckgo.com/?q=%s"

    /** The browser's engine button: uses it now and tells the library so the Settings choice follows. */
    fun chooseEngine(key: String, url: String) {
        searchUrl = url
        js("try{KD.setEngine('" + key + "')}catch(e){}")
    }

    private val bgDark = 0xFF0F1115.toInt()
    private val bgLight = 0xFFE8E4DA.toInt()
    private val appUrl = "https://appassets.androidplatform.net/app/index.html"

    // ---------- local network access (Android 17 and later ask for it) ----------
    private val localNetPerm = "android.permission.ACCESS_LOCAL_NETWORK"
    private val localNetReq = 4344

    private fun localNetOk(): Boolean =
        Build.VERSION.SDK_INT < 37 || checkSelfPermission(localNetPerm) == PackageManager.PERMISSION_GRANTED

    /** Asks for home network access the first time a link points at a device on it. */
    fun ensureLocalNet(url: String) {
        val host = try { Uri.parse(url).host ?: "" } catch (e: Exception) { "" }
        if (host.isEmpty() || !Net.isPrivateHost(host) || localNetOk()) return
        runOnUiThread { requestPermissions(arrayOf(localNetPerm), localNetReq) }
    }

    // ---------- start-up ----------

    private val assetLoader: WebViewAssetLoader by lazy {
        WebViewAssetLoader.Builder()
            .setDomain("appassets.androidplatform.net")
            .addPathHandler("/app/", WebViewAssetLoader.PathHandler { path -> appPage(path) })
            .build()
    }

    // Serves the interface files (index.html, style.css and the js/ folder) from the app's assets.
    private fun appPage(path: String): WebResourceResponse? {
        if (!Regex("^[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*\\.(html|css|js|mp3)$").matches(path)) return null
        val mime = when (path.substringAfterLast('.')) { "html" -> "text/html"; "css" -> "text/css"; "mp3" -> "audio/mpeg"; else -> "text/javascript" }
        val stream = try { assets.open(path) } catch (e: java.io.IOException) { return null }
        val r = WebResourceResponse(mime, if (mime == "audio/mpeg") null else "utf-8", stream)
        r.responseHeaders = mapOf("Cache-Control" to "no-cache")
        return r
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Reset.finishIfPending(this)   // after "Reset everything" the fresh start wipes the old data before anything is read
        super.onCreate(savedInstanceState)
        window.statusBarColor = bgDark
        window.navigationBarColor = bgDark
        updater = Updater(this)

        web = WebView(this)
        web.isVerticalScrollBarEnabled = false
        web.isHorizontalScrollBarEnabled = false
        web.setBackgroundColor(bgDark)
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false   // the launch jingle plays without a tap
        s.allowFileAccess = false
        s.allowContentAccess = false
        // link previews and icons come from all over the web, some of them over plain http
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(webView: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean =
                chooseFile(callback, params)
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                assetLoader.shouldInterceptRequest(request.url)

            // The library never navigates away. Any web link that gets here goes to the other browser.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.host == "appassets.androidplatform.net") return false
                val scheme = request.url.scheme
                if (scheme == "http" || scheme == "https") openExternal(request.url.toString(), false)
                return true
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                // the page's process died: start over with a fresh page rather than a blank screen
                pageReady = false
                web.loadUrl(appUrl)
                return true
            }
        }
        web.addJavascriptInterface(Bridge(), "Android")

        root = FrameLayout(this)
        root.addView(web, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        browser = BrowserView(this)
        root.addView(browser, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)
        browser.restore()
        web.postDelayed({ try { browser.prewarm() } catch (e: Exception) { } }, 1500)
        if (browser.isOpen && intent?.action == Intent.ACTION_SEND) browser.hide()   // started by a share: show the library so the add box is seen
        handleIntent(intent)
        web.loadUrl(appUrl)
    }

    // ---------- shared links ----------

    private fun handleIntent(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        val text = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val url = Regex("https?://[^\\s]+").find(text)?.value ?: return
        val title = i.getStringExtra(Intent.EXTRA_SUBJECT) ?: i.getStringExtra(Intent.EXTRA_TITLE) ?: ""
        pendingShare = JSONObject().put("url", url).put("title", title).toString()
        i.action = null   // handled
        if (pageReady) js("window.__shared&&window.__shared()")
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (browser.isOpen && intent?.action == Intent.ACTION_SEND) browser.hide()   // only a shared link takes you back to the library
        handleIntent(intent)
    }

    // ---------- helpers other classes call ----------

    fun js(code: String) { runOnUiThread { web.evaluateJavascript(code, null) } }

    /** Runs a script in the library page and gives back what it returned, without the quotes. */
    fun evalJs(code: String, cb: (String) -> Unit) { runOnUiThread { web.evaluateJavascript(code) { r -> cb(r?.trim('"') ?: "") } } }

    fun toast(msg: String) { runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() } }

    fun tabsChanged(n: Int) { js("window.__tabs&&window.__tabs($n)") }

    /** From the browser's save toast: show the library and open that link's edit page. */
    fun editLinkFromBrowser(id: String) {
        if (browser.isOpen) browser.hide()
        js("try{KD.editLink(" + JSONObject.quote(id) + ")}catch(e){}")
    }

    fun browserHidden() { web.requestFocus() }

    /** Asks the library whether an address is already saved, on the main thread. */
    /** "none", "saved" or "later" (saved and on the reading list). */
    fun saveState(url: String, cb: (String) -> Unit) {
        web.evaluateJavascript("(function(){try{return KD.saveState(" + JSONObject.quote(url) + ")}catch(e){return 'none'}})()") { r -> cb(r?.trim('"') ?: "none") }
    }

    fun removeLater(url: String) {
        web.evaluateJavascript("(function(){try{return KD.removeLater(" + JSONObject.quote(url) + ")}catch(e){return 'bad'}})()") { r ->
            toast(if (r?.trim('"') == "ok") "Removed from your reading list" else "Couldn’t change that link")
        }
    }

    fun saveToDock(url: String, title: String, later: Boolean = false) {
        web.evaluateJavascript("(function(){try{return KD.saveFromBrowser(" + JSONObject.quote(url) + "," + JSONObject.quote(title) + "," + later + ")}catch(e){return 'bad'}})()") { r ->
            val v = r?.trim('"') ?: "bad"
            val kind = v.substringBefore(":")
            val id = v.substringAfter(":", "")
            when (kind) {
                "added" -> runOnUiThread { browser.editToast("Saved to KlickDock", id) }
                "later" -> runOnUiThread { browser.editToast("Added to your reading list", id) }
                "exists" -> toast("Already in KlickDock")
                else -> toast("Couldn’t save that link")
            }
        }
    }

    /** Set by the library's "Pick the external browser each time" switch. */
    @Volatile var chooserOn = false
    /** The library's own "full screen" switch (the system bars hide). Video full screen goes through setFullscreen as before. */
    @Volatile var libFull = false

    fun openExternal(url: String, chooser: Boolean, usePref: Boolean = true) {
        val uri = Uri.parse(url)
        if (uri.scheme != "http" && uri.scheme != "https") return
        runOnUiThread {
            try {
                if (chooser || (usePref && chooserOn)) pickBrowser(uri)
                else startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                toast("No browser found")
            }
        }
        ensureLocalNet(url)
    }

    /** Lists the browsers on the device ourselves. Android 12 and later only show the default browser in its own "Open with" list. */
    private fun pickBrowser(uri: Uri) {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.w3.org/")).addCategory(Intent.CATEGORY_BROWSABLE)
        val found = packageManager.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        if (found.isEmpty()) { toast("No browser found"); return }
        val ctx = android.view.ContextThemeWrapper(this, if (dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
        val dp = resources.displayMetrics.density
        val adapter = object : android.widget.BaseAdapter() {
            override fun getCount() = found.size
            override fun getItem(i: Int) = found[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: android.view.ViewGroup?): View {
                val row = android.widget.LinearLayout(ctx)
                row.orientation = android.widget.LinearLayout.HORIZONTAL
                row.gravity = android.view.Gravity.CENTER_VERTICAL
                row.setPadding((20 * dp).toInt(), (10 * dp).toInt(), (20 * dp).toInt(), (10 * dp).toInt())
                val ic = android.widget.ImageView(ctx)
                ic.setImageDrawable(found[i].loadIcon(packageManager))
                row.addView(ic, android.widget.LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()))
                val tv = android.widget.TextView(ctx)
                tv.text = found[i].loadLabel(packageManager)
                tv.textSize = 16f
                tv.setPadding((16 * dp).toInt(), 0, 0, 0)
                tv.setTextColor(if (dark) 0xFFEEF1F6.toInt() else 0xFF181A20.toInt())
                row.addView(tv)
                return row
            }
        }
        val dlg = android.app.AlertDialog.Builder(ctx).setTitle("Open with")
            .setAdapter(adapter) { _, i ->
                val ai = found[i].activityInfo
                try { startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).setClassName(ai.packageName, ai.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (e: Exception) { toast("Couldn’t open that browser") }
            }
            .setNegativeButton("Cancel", null).create()
        dlg.show()
    }

    fun copyText(text: String) {
        runOnUiThread {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("link", text))
            if (Build.VERSION.SDK_INT < 33) toast("Link copied")
        }
    }

    fun shareText(url: String, title: String) {
        runOnUiThread {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
            if (title.isNotEmpty()) send.putExtra(Intent.EXTRA_SUBJECT, title)
            try { startActivity(Intent.createChooser(send, "Share link")) } catch (e: Exception) { toast("Nothing to share with") }
        }
    }

    /** The full screen switch from the browser menu. It is the same switch as in the library, so the library setting follows it. */
    fun toggleLibFull() {
        libFull = !libFull
        setFullscreen(false)
        js("try{__setFull(" + libFull + ")}catch(e){}")
    }

    @Suppress("DEPRECATION")
    fun setFullscreen(on: Boolean) {
        runOnUiThread {
            var f = window.decorView.systemUiVisibility
            val bits = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            f = if (on || libFull) f or bits else f and bits.inv()
            window.decorView.systemUiVisibility = f
            if (Build.VERSION.SDK_INT >= 28) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode = if (on || libFull) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                window.attributes = lp
            }
            requestedOrientation = if (on) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    @Suppress("DEPRECATION")
    private fun applyTheme(isDark: Boolean) {
        dark = isDark
        val c = barColour()
        window.statusBarColor = statusOverride ?: c
        window.navigationBarColor = navOverride ?: c
        var flags = window.decorView.systemUiVisibility
        flags = if (!dark) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        if (Build.VERSION.SDK_INT >= 26) {
            flags = if (!dark) flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }
        window.decorView.systemUiVisibility = flags
        web.setBackgroundColor(c)
        browser.setLight(!dark)
    }

    private var privBars = false
    /** The phone's own top and bottom bars: the app's normal colour, or violet while private mode is on, in light and dark. */
    private fun barColour(): Int = if (privBars) (if (dark) 0xFF1D1630.toInt() else 0xFFE4DCF3.toInt()) else if (dark) bgDark else bgLight

    fun setPrivateBars(on: Boolean) {
        if (privBars == on) return
        privBars = on
        val c = barColour()
        window.statusBarColor = statusOverride ?: c
        window.navigationBarColor = navOverride ?: c
        web.setBackgroundColor(c)
    }

    private var statusOverride: Int? = null
    /** While the browser is open the phone's top bar takes the colour of the bar under it, so there is no pale or white band above it. */
    fun setStatusBar(c: Int?) {
        if (statusOverride == c) return
        statusOverride = c
        window.statusBarColor = c ?: barColour()
    }

    private var navOverride: Int? = null
    /** With the tab rail on the left the rail runs to the bottom of the screen, so the phone's bottom bar takes the rail's colour. */
    fun setNavBar(c: Int?) {
        if (navOverride == c) return
        navOverride = c
        window.navigationBarColor = c ?: barColour()
    }

    // ---------- back, pause, resume ----------

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (browser.isOpen) { browser.handleBack(); return }
        // The library gets the first go: it closes a dialog, the selection or a search. Otherwise the app goes to the background.
        web.evaluateJavascript("(function(){try{return window.__onBack?window.__onBack():false}catch(e){return false}})()") { r ->
            if (r != "true") moveTaskToBack(true)
        }
    }

    override fun onPause() {
        leftAt = System.currentTimeMillis()
        web.onPause()
        browser.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        browser.onResume()
        // the private areas lock again when the app was away for a while
        val limit = if (lockPolicy == "always") 5_000L else 180_000L
        val away = leftAt != 0L && System.currentTimeMillis() - leftAt > limit
        if (!unlocking && lockPolicy != "restart" && away) {
            unlockedAt = 0L
            if (pageReady) js("window.__lock&&window.__lock()")
            browser.lockPrivate()
        }
        // clear the app's waiting notifications, so the launcher icon's dot goes away
        try { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll() } catch (e: Exception) { }
        if (pageReady) web.postDelayed({ js("window.__resumed&&window.__resumed()") }, 300)
    }

    override fun onDestroy() {
        updater.destroy()
        browser.destroy()
        root.removeAllViews()
        web.destroy()
        super.onDestroy()
    }

    private val sitePermReq = 4350
    private var sitePermDone: ((Boolean) -> Unit)? = null

    /** Asks Android for the permissions a site needs (camera, microphone, location). done(true) when every one is granted. */
    fun askAndroidPerms(perms: Array<String>, done: (Boolean) -> Unit) {
        val need = perms.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) { done(true); return }
        sitePermDone?.invoke(false)
        sitePermDone = done
        requestPermissions(need.toTypedArray(), sitePermReq)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == sitePermReq) {
            val cb = sitePermDone; sitePermDone = null
            cb?.invoke(grantResults.isNotEmpty() && grantResults.all { it == android.content.pm.PackageManager.PERMISSION_GRANTED })
        }
    }

    // ---------- file choosers, saving files and downloads ----------

    private var fileCb: ValueCallback<Array<Uri>>? = null
    // ---------- lock for the private areas ----------
    private var lockPolicy = "away"
    private var unlockedAt = 0L
    private var leftAt = 0L
    private var unlocking = false
    private val reqLock = 4303
    private var lockOk: (() -> Unit)? = null
    private var lockNo: (() -> Unit)? = null

    private fun needsUnlock(): Boolean = lockPolicy == "always" || unlockedAt == 0L

    /** Runs ok() at once when the lock isn't due or the device has no screen lock, otherwise asks for the fingerprint, face or PIN first. */
    fun requireUnlock(ok: () -> Unit, no: () -> Unit = {}) {
        if (!needsUnlock()) { ok(); return }
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        if (km == null || !km.isDeviceSecure) {
            toast("Set a screen lock on your device to lock the private areas")
            unlockedAt = System.currentTimeMillis(); ok(); return
        }
        @Suppress("DEPRECATION")
        val i = km.createConfirmDeviceCredentialIntent("KlickDock", "Unlock the private areas")
        if (i == null) { unlockedAt = System.currentTimeMillis(); ok(); return }
        lockOk = ok; lockNo = no; unlocking = true
        try { startActivityForResult(i, reqLock) } catch (e: Exception) { unlocking = false; lockOk = null; lockNo = null; no() }
    }

    /** Always asks for the phone's lock, even when it was confirmed a minute ago. The vault's Keystore key needs a fresh confirmation. */
    fun forceAuth(ok: () -> Unit, no: () -> Unit = {}) {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        if (km == null || !km.isDeviceSecure) { toast("Set a screen lock on your device first"); no(); return }
        @Suppress("DEPRECATION")
        val i = km.createConfirmDeviceCredentialIntent("KlickDock", "Unlock your passwords")
        if (i == null) { no(); return }
        lockOk = ok; lockNo = no; unlocking = true
        try { startActivityForResult(i, reqLock) } catch (e: Exception) { unlocking = false; lockOk = null; lockNo = null; no() }
    }

    /** Hides the app's content from screenshots and the recent apps list while a private area is open. */
    private var secureOn = false
    private var capOff = false
    fun setSecure(on: Boolean) { secureOn = on; applySecure() }
    /** The vault setting "Allow screen capture". */
    fun setCapture(allow: Boolean) { capOff = !allow; applySecure() }
    private fun applySecure() {
        val on = secureOn || capOff
        runOnUiThread {
            if (on) window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
            else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** A link saved from a private tab: the private folder or the normal library. */
    fun savePrivateLink(url: String, title: String) {
        runOnUiThread {
            val ctx = android.view.ContextThemeWrapper(this, browser.dialogThemeRes)
            val d = AlertDialog.Builder(ctx).setTitle("Save this link to").setMessage(Uri.parse(url).host ?: url).create()
            val dp = resources.displayMetrics.density
            fun btn(label: String, go: () -> Unit) = android.widget.TextView(ctx).apply {
                text = label; textSize = 14f; isAllCaps = false
                setTextColor(browser.accent)
                setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
                val tv = android.util.TypedValue()
                if (ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) setBackgroundResource(tv.resourceId)
                setOnClickListener { d.dismiss(); go() }
            }
            val row = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), (8 * dp).toInt())
            }
            row.addView(btn("Private folder") {
                web.evaluateJavascript("(function(){try{return KD.savePrivate(" + JSONObject.quote(url) + "," + JSONObject.quote(title) + ")}catch(e){return 'bad'}})()") { r ->
                    when (r?.trim('"')) {
                        "added" -> toast("Saved to your private folder")
                        "exists" -> toast("Already in KlickDock")
                        else -> toast("Couldn’t save that link")
                    }
                }
            })
            row.addView(btn("Library") { saveToDock(url, title) })
            row.addView(android.view.View(ctx), android.widget.LinearLayout.LayoutParams(0, 1, 1f))
            row.addView(btn("Cancel") { })
            d.setView(row)
            d.show(); browser.themeDialog(d)
        }
    }

    private val reqVoice = 4304
    private val reqScan = 4305
    private var scanDone: ((String?) -> Unit)? = null

    /** The camera screen from the password vault. kind is "qr" or "card". Gives back JSON text, or null if the person backed out. */
    fun scan(kind: String, done: (String?) -> Unit) {
        askAndroidPerms(arrayOf(android.Manifest.permission.CAMERA)) { ok ->
            if (!ok) { toast("Allow the camera to scan"); done(null); return@askAndroidPerms }
            scanDone = done
            try {
                startActivityForResult(Intent(this, ScanActivity::class.java).putExtra("kind", kind).putExtra("dark", !browser.isLight).putExtra("accent", browser.accent), reqScan)
            } catch (e: Exception) { scanDone = null; toast("The camera isn’t available"); done(null) }
        }
    }
    private val reqFile = 4301
    private val reqSave = 4302

    fun chooseFile(cb: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams?): Boolean {
        fileCb?.onReceiveValue(null)
        fileCb = cb
        val i = try { params?.createIntent() } catch (e: Exception) { null }
            ?: Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        return try {
            startActivityForResult(i, reqFile)
            true
        } catch (e: Exception) {
            fileCb = null
            cb.onReceiveValue(null)
            false
        }
    }

    private class SaveJob(var name: String, val mime: String, val write: (OutputStream) -> Unit, val start: () -> Unit, val done: (String?, Boolean) -> Unit)

    private val saveQueue = java.util.ArrayDeque<SaveJob>()
    private var saving: SaveJob? = null

    /** Asks where to save (Android's own picker, with an editable name), then writes the file there. Nothing is saved anywhere unasked. */
    /** Saves a plain text file through the same Save box as backups. Used for the error log. */
    fun saveTextFile(name: String, text: String) {
        runOnUiThread {
            askSave(SaveJob(name, "text/plain",
                write = { out -> out.write(text.toByteArray(Charsets.UTF_8)) },
                start = { },
                done = { saved, cancelled -> if (saved != null) toast("Saved " + saved) else if (!cancelled) toast("Couldn\u2019t save the log") }))
        }
    }

    private fun askSave(job: SaveJob) {
        saveQueue.add(job)
        nextSave()
    }

    private fun nextSave() {
        if (saving != null) return
        val j = saveQueue.poll() ?: return
        saving = j
        askName(j)
    }

    /** A box in the app's colours: edit the name, save straight to Downloads/KlickDock, or open Android's picker to choose another folder. */
    private fun askName(j: SaveJob) {
        val ctx = android.view.ContextThemeWrapper(this, browser.dialogThemeRes)
        val input = android.widget.EditText(ctx)
        input.setText(j.name); input.setSingleLine(true)
        input.post { input.requestFocus(); input.setSelection(0, j.name.substringBeforeLast('.', j.name).length) }
        val box = FrameLayout(ctx)
        val pad = (22 * resources.displayMetrics.density).toInt()
        box.setPadding(pad, 0, pad, 0)
        box.addView(input)
        val direct = Build.VERSION.SDK_INT >= 29
        var handled = false
        val finish = { cancelled: Boolean -> if (!handled) { handled = true; saving = null; j.done(null, cancelled); nextSave() } }
        val chosen = { input.text.toString().trim().ifEmpty { j.name }.replace(Regex("[\\/:*?\"<>|]"), "_") }
        val b = AlertDialog.Builder(ctx).setTitle("Save file").setView(box)
            .setPositiveButton(if (direct) "Save" else "Choose folder") { _, _ ->
                handled = true; j.name = chosen()
                if (direct) saveToDownloads(j) else pickFolder(j)
            }
            .setNegativeButton("Cancel") { _, _ -> finish(true) }
            .setOnCancelListener { finish(true) }
        if (direct) b.setNeutralButton("Choose folder…") { _, _ -> handled = true; j.name = chosen(); pickFolder(j) }
        if (direct) b.setMessage("Saves to Downloads/KlickDock")
        val d = b.create()
        d.show(); browser.themeDialog(d)
        input.setTextColor(if (dark) 0xFFEEF1F6.toInt() else 0xFF181A20.toInt())
    }

    private fun pickFolder(j: SaveJob) {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(j.mime).putExtra(Intent.EXTRA_TITLE, j.name)
        try {
            startActivityForResult(i, reqSave)
        } catch (e: Exception) {
            saving = null
            j.done(null, false)
            nextSave()
        }
    }

    @android.annotation.TargetApi(29)
    private fun saveToDownloads(j: SaveJob) {
        val uri = try {
            val v = android.content.ContentValues()
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, j.name)
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, j.mime)
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/KlickDock")
            contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
        } catch (e: Exception) { null }
        if (uri == null) { saving = null; j.done(null, false); nextSave(); return }
        saving = null
        writeJob(j, uri)
        nextSave()
    }

    private fun writeJob(j: SaveJob, uri: Uri) {
        j.start()
        pool.execute {
            var ok = true
            try {
                contentResolver.openOutputStream(uri, "wt")?.use { j.write(it) } ?: throw java.io.IOException("No file")
            } catch (e: Exception) {
                ok = false
                try { android.provider.DocumentsContract.deleteDocument(contentResolver, uri) } catch (x: Exception) { try { contentResolver.delete(uri, null, null) } catch (y: Exception) { } }
            }
            val name = displayName(uri, j.name)
            runOnUiThread { j.done(if (ok) name else null, false) }
        }
    }

    /** Voice search from the browser's address bar, through the phone's speech recogniser. */
    fun listen() {
        askAndroidPerms(arrayOf(android.Manifest.permission.RECORD_AUDIO)) { ok ->
            if (!ok) { toast("Allow the microphone to use voice search"); return@askAndroidPerms }
            val shown = try { VoiceBox(this, browser.isLight, browser.accent) { browser.voiceResult(it) }.show() } catch (e: Exception) { false }
            if (!shown) listenSystem()
        }
    }

    /** The phone's own voice window, used only if KlickDock's box can't start. */
    private fun listenSystem() {
        try {
            val i = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Search or type an address")
            @Suppress("DEPRECATION") startActivityForResult(i, reqVoice)
        } catch (e: Exception) { toast("Voice search isn’t available on this device") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqLock) {
            unlocking = false
            leftAt = 0L   // the unlock screen itself is not time spent away
            val ok = lockOk; val no = lockNo
            lockOk = null; lockNo = null
            if (resultCode == RESULT_OK) { unlockedAt = System.currentTimeMillis(); ok?.invoke() } else no?.invoke()
            return
        }
        if (requestCode == reqScan) {
            val cb = scanDone; scanDone = null
            cb?.invoke(if (resultCode == RESULT_OK) data?.getStringExtra("json") else null)
            return
        }
        if (requestCode == reqVoice) {
            if (resultCode == RESULT_OK) data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { browser.voiceResult(it) }
            return
        }
        if (requestCode == reqFile) {
            val cb = fileCb
            fileCb = null
            cb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
        } else if (requestCode == reqSave) {
            val j = saving
            saving = null
            val uri = data?.data
            if (j == null) { nextSave(); return }
            if (resultCode != RESULT_OK || uri == null) {
                j.done(null, true)
                nextSave()
                return
            }
            writeJob(j, uri)
            nextSave()
        }
    }

    private fun displayName(uri: Uri, fallback: String): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: fallback
            }
        } catch (e: Exception) { }
        return fallback
    }

    /** A download from the built-in browser: asks where to save it first. */
    fun handleDownload(url: String, ua: String?, cd: String?, mime: String?) {
        val scheme = Uri.parse(url).scheme
        if (scheme != "http" && scheme != "https") {
            toast("This kind of download can’t be saved here")
            return
        }
        val name = URLUtil.guessFileName(url, cd, mime)
        val cookie = android.webkit.CookieManager.getInstance().getCookie(url)
        askSave(SaveJob(name, if (mime.isNullOrEmpty()) "application/octet-stream" else mime,
            write = { out ->
                val r = Net.open(url, "GET", 30000, ua ?: Net.UA, cookie)
                if (r.code != 200) throw java.io.IOException("Answered ${r.code}")
                r.conn.inputStream.use { it.copyTo(out) }
                r.conn.disconnect()
            },
            start = { toast("Downloading…") },
            done = { saved, cancelled -> if (saved != null) toast("Saved $saved") else if (!cancelled) toast("The download failed") }))
    }

    private fun reply(id: String, json: String) {
        js("window.__kdReply(" + JSONObject.quote(id) + "," + JSONObject.quote(json) + ")")
    }

    // ---------- what the page can ask for ----------

    inner class Bridge {
        @JavascriptInterface
        fun pageReady() {
            pageReady = true
            runOnUiThread { tabsChanged(browser.tabCount) }
        }

        /** A second copy of the library as a plain file in the app's own folder, outside the WebView storage, so a storage reset can't take everything. Written safely: temp file first, the old copy kept as lib.prev.json. */
        @JavascriptInterface
        fun saveMirror(json: String, allowEmpty: Boolean): Boolean {
            return try {
                val dir = java.io.File(filesDir, "library"); dir.mkdirs()
                val cur = java.io.File(dir, "lib.json"); val prev = java.io.File(dir, "lib.prev.json"); val tmp = java.io.File(dir, "lib.tmp")
                if (!allowEmpty && !json.contains("\"links\":[{")) return false   // never replace a copy with an empty library unless it was asked for
                tmp.outputStream().use { it.write(json.toByteArray(Charsets.UTF_8)); it.fd.sync() }
                if (cur.exists() && cur.length() > 0) { prev.delete(); cur.renameTo(prev) }
                if (!tmp.renameTo(cur)) { tmp.delete(); return false }
                if (allowEmpty) prev.delete()
                true
            } catch (e: Exception) { false }
        }

        /** The saved file copy, or an empty string. Falls back to the previous copy if the latest can't be read. */
        @JavascriptInterface
        fun loadMirror(): String {
            val dir = java.io.File(filesDir, "library")
            for (n in arrayOf("lib.json", "lib.prev.json")) {
                try { val f = java.io.File(dir, n); if (f.exists() && f.length() > 0) { val t = f.readText(Charsets.UTF_8); org.json.JSONObject(t); return t } } catch (e: Exception) { }
            }
            return ""
        }

        @JavascriptInterface
        fun openInternal(url: String, title: String) {
            val u = Uri.parse(url)
            if (u.scheme != "http" && u.scheme != "https") return
            ensureLocalNet(url)
            runOnUiThread { browser.open(url) }
        }

        @JavascriptInterface
        fun openInternalMany(json: String) {
            val list = ArrayList<String>()
            try {
                val arr = JSONArray(json)
                for (i in 0 until minOf(arr.length(), 40)) {
                    val u = arr.getJSONObject(i).optString("url")
                    if (u.startsWith("http://") || u.startsWith("https://")) list.add(u)
                }
            } catch (e: Exception) { }
            if (list.isNotEmpty()) runOnUiThread { browser.openMany(list) }
        }

        @JavascriptInterface
        fun openExternalMany(json: String) {
            val list = ArrayList<String>()
            try {
                val arr = JSONArray(json)
                for (i in 0 until minOf(arr.length(), 10)) {
                    val u = arr.getJSONObject(i).optString("url")
                    if (u.startsWith("http://") || u.startsWith("https://")) list.add(u)
                }
            } catch (e: Exception) { }
            // a short gap between each, so the other browser takes them one by one
            runOnUiThread { list.forEachIndexed { i, u -> Handler(Looper.getMainLooper()).postDelayed({ this@MainActivity.openExternal(u, false, false) }, i * 600L) } }
        }

        /** "Delete everything": a full factory reset. Android wipes all of the app's data (library, private folder, tabs, Shield rules, settings, cookies) and closes the app. The next start is like a fresh install. */
        @JavascriptInterface
        fun factoryReset(): Boolean {
            return try {
                runOnUiThread { try { browser.wipeTabs() } catch (e: Exception) { } }
                Reset.begin(this@MainActivity)
            } catch (e: Exception) { false }
        }

        @JavascriptInterface
        fun showBrowser() { runOnUiThread { browser.show() } }

        /** The library asks the browser to step aside (its tabs stay) so a box it wants to show, like the update prompt, is seen. */
        @JavascriptInterface
        fun hideBrowser() { runOnUiThread { if (browser.isOpen) browser.hide() } }

        @JavascriptInterface
        fun openExternal(url: String, chooser: Boolean) { this@MainActivity.openExternal(url, chooser) }

        @JavascriptInterface
        fun copyText(text: String) { this@MainActivity.copyText(text) }

        @JavascriptInterface
        fun shareText(url: String, title: String) { this@MainActivity.shareText(url, title) }

        @JavascriptInterface
        fun clipboard(): String {
            return try {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString()?.take(2000) ?: ""
            } catch (e: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun pendingShare(): String {
            val p = pendingShare ?: return ""
            pendingShare = null
            return p
        }

        @JavascriptInterface
        fun fetchMeta(id: String, url: String) {
            ensureLocalNet(url)
            pool.execute { reply(id, Net.meta(url)) }
        }

        /** The exposed password check: the list of leaked password hashes that start with these 5 characters. Answers {"t":"..."} or {"err":"..."}. */
        @JavascriptInterface
        fun pwnedRange(id: String, prefix: String) {
            if (!Regex("^[0-9A-Fa-f]{5}$").matches(prefix)) { reply(id, "{\"err\":\"bad\"}"); return }
            pool.execute { reply(id, Net.pwned(prefix.uppercase())) }
        }

        /** Opens the camera screen. Answers {"text":...} (QR), {"number":...,"month":...,"year":...} (card) or {"cancelled":true}. */
        @JavascriptInterface
        fun scan(id: String, kind: String) {
            runOnUiThread { this@MainActivity.scan(if (kind == "card") "card" else "qr") { r -> reply(id, r ?: "{\"cancelled\":true}") } }
        }

        @JavascriptInterface
        fun fetchImage(id: String, url: String) {
            ensureLocalNet(url)
            pool.execute { reply(id, Net.image(url)) }
        }

        @JavascriptInterface
        fun setLock(policy: String) { lockPolicy = if (policy == "always" || policy == "restart") policy else "away" }

        @JavascriptInterface
        fun setSecure(on: Boolean) { this@MainActivity.setSecure(on) }

        /** Asks for the fingerprint, face or PIN. Answers {"ok":true} or {"cancelled":true}. */
        @JavascriptInterface
        fun unlock(id: String) {
            runOnUiThread {
                requireUnlock({ reply(id, "{\"ok\":true}") }, { reply(id, "{\"cancelled\":true}") })
            }
        }

        // ---- password vault (the vault itself lives in the page, see web/js/06-vault.js) ----
        @JavascriptInterface
        fun vaultMirror(json: String) { Vault.mirror(this@MainActivity, json) }

        @JavascriptInterface
        fun vaultLoad(): String = Vault.load(this@MainActivity)

        /** The open vault's logins, kept in memory only so the browser can fill them. */
        @JavascriptInterface
        fun vaultPush(json: String) { Vault.set(json) }

        @JavascriptInterface
        fun vaultClear() { Vault.clear(); runOnUiThread { browser.vaultLocked() } }

        @JavascriptInterface
        fun vaultResult(id: String, ok: Boolean) { runOnUiThread { Vault.result(id, ok) } }

        @JavascriptInterface
        fun vaultOpts(json: String) { browser.setAfOpts(json); runOnUiThread { setCapture(try { org.json.JSONObject(json).optBoolean("cap", true) } catch (e: Exception) { true }) } }

        @JavascriptInterface
        fun setAutofill(on: Boolean) { browser.setAutofill(on) }

        @JavascriptInterface
        fun autofillOn(): Boolean = browser.autofillOn()

        /** Turns on unlocking with the phone's lock. Asks for it, then answers {"blob":...}. */
        @JavascriptInterface
        fun vaultQuickSet(id: String, rawB64: String) {
            runOnUiThread {
                forceAuth({
                    pool.execute {
                        val r = try {
                            val blob = Vault.wrap(android.util.Base64.decode(rawB64, android.util.Base64.NO_WRAP))
                            if (blob != null) JSONObject().put("blob", blob) else JSONObject().put("err", "nokey")
                        } catch (e: Exception) { JSONObject().put("err", e.javaClass.simpleName) }
                        reply(id, r.toString())
                    }
                }, { reply(id, "{\"cancelled\":true}") })
            }
        }

        /** Unlocks the vault key with the phone's lock. Answers {"raw":...} or {"cancelled":true}. */
        @JavascriptInterface
        fun vaultQuickGet(id: String, blob: String) {
            runOnUiThread {
                forceAuth({
                    pool.execute {
                        val r = try {
                            val raw = Vault.unwrap(blob)
                            if (raw != null) JSONObject().put("raw", android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP)) else JSONObject().put("err", "nokey")
                        } catch (e: Exception) { JSONObject().put("err", e.javaClass.simpleName) }
                        reply(id, r.toString())
                    }
                }, { reply(id, "{\"cancelled\":true}") })
            }
        }

        @JavascriptInterface
        fun vaultQuickClear() { Vault.dropKey() }

        /** The Private folder's saved links, locked with a key the phone keeps. An empty answer means "couldn't", and the page keeps working with plain text. */
        @JavascriptInterface
        fun privSeal(plain: String): String = PrivBox.seal(plain)

        @JavascriptInterface
        fun privOpen(blob: String): String = PrivBox.open(blob)

        @JavascriptInterface
        fun checkLink(id: String, url: String) {
            ensureLocalNet(url)
            pool.execute { reply(id, Net.check(url)) }
        }

        // Backups and exports: asks where to save (editable name), then answers {"ok":true,"name":...} or {"cancelled":true}.
        @JavascriptInterface
        fun saveFile(id: String, name: String, mime: String, text: String) {
            runOnUiThread {
                askSave(SaveJob(name, mime,
                    write = { out -> out.write(text.toByteArray(Charsets.UTF_8)) },
                    start = { },
                    done = { saved, cancelled ->
                        reply(id, if (saved != null) JSONObject().put("ok", true).put("name", saved).toString()
                                  else JSONObject().put(if (cancelled) "cancelled" else "err", true).toString())
                    }))
            }
        }

        // Sends a file through Android's share list (Google Drive, Dropbox, OneDrive and so on). Answers {"ok":true} once the list opens.
        @JavascriptInterface
        fun shareFile(id: String, name: String, mime: String, text: String) {
            runOnUiThread {
                try {
                    val dir = ShareProvider.dir(this@MainActivity)
                    dir.listFiles()?.forEach { it.delete() }
                    val safe = name.replace(Regex("[\\/:*?\"<>|]"), "_")
                    java.io.File(dir, safe).writeText(text, Charsets.UTF_8)
                    val uri = ShareProvider.uriFor(safe)
                    val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, safe)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    send.clipData = android.content.ClipData.newRawUri(safe, uri)
                    startActivity(Intent.createChooser(send, "Send backup to"))
                    reply(id, JSONObject().put("ok", true).toString())
                } catch (e: Exception) {
                    reply(id, JSONObject().put("err", true).toString())
                }
            }
        }

        @JavascriptInterface
        fun setThemeMode(mode: String) { runOnUiThread { browser.themeMode = mode } }

        @JavascriptInterface
        fun setTheme(theme: String) { runOnUiThread { applyTheme(theme != "light") } }

        @JavascriptInterface
        fun setHues(json: String) { runOnUiThread { browser.setHues(json) } }
        @JavascriptInterface
        fun setSuggest(json: String) { runOnUiThread { browser.setSuggest(json) } }

        @JavascriptInterface
        fun setStart(json: String) { runOnUiThread { browser.setStart(json) } }

        @JavascriptInterface
        fun setDesktop(on: Boolean) { runOnUiThread { browser.setDesktopDefault(on) } }

        @JavascriptInterface
        fun adblockOn(): Boolean = browser.adblockOn()

        @JavascriptInterface
        fun setAdblock(on: Boolean) { runOnUiThread { browser.setAdblock(on) } }

        @JavascriptInterface
        fun setChooser(on: Boolean) { chooserOn = on }

        @JavascriptInterface
        fun setLibFull(on: Boolean) { libFull = on; setFullscreen(false) }

        @JavascriptInterface
        fun setStartPriv(json: String) { runOnUiThread { browser.setStartPriv(json) } }

        @JavascriptInterface
        fun setEngine(template: String) {
            if (template.startsWith("https://") && template.contains("%s")) searchUrl = template
        }

        // The version the build put in the app (the release tag), for the settings screen and the update check.
        @JavascriptInterface
        fun appVersion(): String {
            return try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        }

        // ---- updates (see Updater) ----
        @JavascriptInterface
        fun updateStart(url: String, sumsUrl: String, fileName: String) { updater.start(url, sumsUrl, fileName) }

        @JavascriptInterface
        fun updateStatus(): String = updater.status()

        @JavascriptInterface
        fun updateCancel() { updater.cancel() }

        @JavascriptInterface
        fun updateInstall(): String = updater.install()
    }
}
