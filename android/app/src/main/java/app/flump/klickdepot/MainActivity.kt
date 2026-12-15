package app.flump.klickdepot

import android.annotation.SuppressLint
import android.app.Activity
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

    private val bgDark = 0xFF0F1115.toInt()
    private val bgLight = 0xFFF5F3EF.toInt()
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
        if (!Regex("^[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*\\.(html|css|js)$").matches(path)) return null
        val mime = when (path.substringAfterLast('.')) { "html" -> "text/html"; "css" -> "text/css"; else -> "text/javascript" }
        val stream = try { assets.open(path) } catch (e: java.io.IOException) { return null }
        val r = WebResourceResponse(mime, "utf-8", stream)
        r.responseHeaders = mapOf("Cache-Control" to "no-cache")
        return r
    }

    override fun onCreate(savedInstanceState: Bundle?) {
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

    fun toast(msg: String) { runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() } }

    fun tabsChanged(n: Int) { js("window.__tabs&&window.__tabs($n)") }

    fun browserHidden() { web.requestFocus() }

    /** Asks the library whether an address is already saved, on the main thread. */
    fun isSaved(url: String, cb: (Boolean) -> Unit) {
        web.evaluateJavascript("(function(){try{return !!KD.isSaved(" + JSONObject.quote(url) + ")}catch(e){return false}})()") { r -> cb(r == "true") }
    }

    fun saveToDepot(url: String, title: String, later: Boolean = false) {
        web.evaluateJavascript("(function(){try{return KD.saveFromBrowser(" + JSONObject.quote(url) + "," + JSONObject.quote(title) + "," + later + ")}catch(e){return 'bad'}})()") { r ->
            when (r?.trim('"')) {
                "added" -> toast("Saved to KlickDepot")
                "later" -> toast("Added to your reading list")
                "exists" -> toast("Already in KlickDepot")
                else -> toast("Couldn’t save that link")
            }
        }
    }

    fun openExternal(url: String, chooser: Boolean) {
        val uri = Uri.parse(url)
        if (uri.scheme != "http" && uri.scheme != "https") return
        runOnUiThread {
            try {
                val view = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
                if (chooser) startActivity(Intent.createChooser(view, "Open with"))
                else startActivity(view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                toast("No browser found")
            }
        }
        ensureLocalNet(url)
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

    @Suppress("DEPRECATION")
    fun setFullscreen(on: Boolean) {
        runOnUiThread {
            var f = window.decorView.systemUiVisibility
            val bits = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            f = if (on) f or bits else f and bits.inv()
            window.decorView.systemUiVisibility = f
            requestedOrientation = if (on) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    @Suppress("DEPRECATION")
    private fun applyTheme(isDark: Boolean) {
        dark = isDark
        val c = if (dark) bgDark else bgLight
        window.statusBarColor = c
        window.navigationBarColor = c
        var flags = window.decorView.systemUiVisibility
        flags = if (!dark) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        if (Build.VERSION.SDK_INT >= 26) {
            flags = if (!dark) flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }
        window.decorView.systemUiVisibility = flags
        web.setBackgroundColor(c)
        browser.setLight(!dark)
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
        web.onPause()
        browser.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        browser.onResume()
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    // ---------- file choosers, saving files and downloads ----------

    private var fileCb: ValueCallback<Array<Uri>>? = null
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

    private class SaveJob(val name: String, val mime: String, val write: (OutputStream) -> Unit, val start: () -> Unit, val done: (String?, Boolean) -> Unit)

    private val saveQueue = java.util.ArrayDeque<SaveJob>()
    private var saving: SaveJob? = null

    /** Asks where to save (Android's own picker, with an editable name), then writes the file there. Nothing is saved anywhere unasked. */
    private fun askSave(job: SaveJob) {
        saveQueue.add(job)
        nextSave()
    }

    private fun nextSave() {
        if (saving != null) return
        val j = saveQueue.poll() ?: return
        saving = j
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(j.mime).putExtra(Intent.EXTRA_TITLE, j.name)
        try {
            startActivityForResult(i, reqSave)
        } catch (e: Exception) {
            saving = null
            j.done(null, false)
            nextSave()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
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
            j.start()
            pool.execute {
                var ok = true
                try {
                    contentResolver.openOutputStream(uri, "wt")?.use { j.write(it) } ?: throw java.io.IOException("No file")
                } catch (e: Exception) {
                    ok = false
                    try { android.provider.DocumentsContract.deleteDocument(contentResolver, uri) } catch (x: Exception) { }
                }
                val name = displayName(uri, j.name)
                runOnUiThread { j.done(if (ok) name else null, false) }
            }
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
            runOnUiThread { list.forEachIndexed { i, u -> Handler(Looper.getMainLooper()).postDelayed({ this@MainActivity.openExternal(u, false) }, i * 600L) } }
        }

        @JavascriptInterface
        fun showBrowser() { runOnUiThread { browser.show() } }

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

        @JavascriptInterface
        fun fetchImage(id: String, url: String) {
            ensureLocalNet(url)
            pool.execute { reply(id, Net.image(url)) }
        }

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

        @JavascriptInterface
        fun setTheme(theme: String) { runOnUiThread { applyTheme(theme != "light") } }

        @JavascriptInterface
        fun setHues(json: String) { runOnUiThread { browser.setHues(json) } }

        @JavascriptInterface
        fun setDesktop(on: Boolean) { runOnUiThread { browser.setDesktopDefault(on) } }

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
