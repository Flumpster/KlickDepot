package app.flump.klickdepot

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * In-app updates. The page asks for the new APK from this project's GitHub release, shows a progress bar by polling status(),
 * then asks for it to be installed. Android shows its own "Install" screen, and an APK signed with a different key is refused by Android itself.
 * The download is checked against the SHA-256 fingerprint the release publishes before it is ever offered for install.
 */
class Updater(private val act: Activity) {
    @Volatile private var phase = "idle"      // idle, downloading, done, installing, prompt, installed, error
    @Volatile private var received = 0L
    @Volatile private var total = 0L
    @Volatile private var error = ""
    @Volatile private var cancel = false
    @Volatile private var file: File? = null
    private val pool = Executors.newSingleThreadExecutor()
    private val installAction = act.packageName + ".INSTALL_RESULT"
    private var receiver: BroadcastReceiver? = null

    // Only https addresses on GitHub (and the servers GitHub hands release files out from).
    fun hostOk(u: String): Boolean {
        return try {
            val uri = java.net.URI(u)
            val h = (uri.host ?: "").lowercase()
            uri.scheme == "https" && uri.userInfo == null && (h == "github.com" || h.endsWith(".github.com") || h.endsWith(".githubusercontent.com"))
        } catch (e: Exception) {
            false
        }
    }

    // GET with the redirects followed by hand, so every hop is checked.
    private fun openUrl(url: String): HttpURLConnection {
        var u = url
        for (i in 0 until 6) {
            if (!hostOk(u)) throw IOException("The download address isn’t allowed.")
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.setRequestProperty("User-Agent", "KlickDepot")
            // A private repository: the token goes only to GitHub's API address, never on to the file servers it redirects to.
            if (BuildConfig.UPDATE_TOKEN.isNotEmpty() && u.startsWith("https://api.github.com/")) {
                c.setRequestProperty("Authorization", "Bearer " + BuildConfig.UPDATE_TOKEN)
                c.setRequestProperty("Accept", "application/octet-stream")
            }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc == null) throw IOException("The download address sent us in a circle.")
                u = URL(URL(u), loc).toString()
                continue
            }
            if (code != 200) {
                c.disconnect()
                throw IOException("The server answered $code.")
            }
            return c
        }
        throw IOException("The download address sent us in a circle.")
    }

    private fun download(url: String, sumsUrl: String, name: String) {
        try {
            val dir = File(act.cacheDir, "update")
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val dest = File(dir, name)
            val conn = openUrl(url)
            total = if (conn.contentLengthLong > 0) conn.contentLengthLong else 0L
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(65536)
                    while (true) {
                        if (cancel) throw InterruptedException("cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        received += n
                    }
                }
            }
            conn.disconnect()
            // The release lists each file's fingerprint; make sure the file arrived whole and is the one that was published.
            if (sumsUrl.isNotEmpty()) {
                val c = openUrl(sumsUrl)
                val text = c.inputStream.use { String(it.readBytes().take(65536).toByteArray(), Charsets.UTF_8) }
                c.disconnect()
                val want = text.lines().mapNotNull { line ->
                    val p = line.trim().split(Regex("\\s+"))
                    if (p.size >= 2 && p[0].length == 64 && p[1].trimStart('*') == name) p[0].lowercase() else null
                }.firstOrNull() ?: throw IOException("The release doesn’t list a fingerprint for this file.")
                val md = MessageDigest.getInstance("SHA-256")
                dest.inputStream().use { input ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n)
                    }
                }
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (got != want) {
                    dest.delete()
                    throw IOException("The downloaded file didn’t match its fingerprint, so it was thrown away.")
                }
            }
            file = dest
            phase = "done"
        } catch (e: InterruptedException) {
            phase = "idle"
        } catch (e: Exception) {
            error = e.message ?: "The download didn’t work."
            phase = "error"
        }
    }

    fun start(url: String, sumsUrl: String, fileName: String) {
        if (!hostOk(url) || (sumsUrl.isNotEmpty() && !hostOk(sumsUrl))) {
            error = "The download address isn’t allowed."
            phase = "error"
            return
        }
        val name = (if (fileName.isNotEmpty()) fileName else (Uri.parse(url).lastPathSegment ?: "")).filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
        if (name.isEmpty()) {
            error = "The download address has no file name."
            phase = "error"
            return
        }
        // Android 13 and later: ask now for the right to post "tap to open it again", so it is allowed when the update finishes
        if (Build.VERSION.SDK_INT >= 33 && act.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            act.runOnUiThread { act.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 4345) }
        }
        synchronized(this) {
            if (phase == "downloading" || phase == "installing") return
            phase = "downloading"
            error = ""
            received = 0L
            total = 0L
            cancel = false
            file = null
        }
        pool.execute { download(url, sumsUrl, name) }
    }

    fun status(): String = JSONObject().put("phase", phase).put("received", received).put("total", total).put("error", error).toString()

    fun cancel() { cancel = true }

    /** "started", "permission" (Android first needs "install unknown apps" switched on for this app) or "none". */
    fun install(): String {
        val f = file
        if (f == null || !f.exists() || phase == "installing" || phase == "prompt") return "none"
        if (Build.VERSION.SDK_INT >= 26 && !act.packageManager.canRequestPackageInstalls()) {
            act.runOnUiThread {
                try {
                    act.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + act.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    // no such settings screen
                }
            }
            return "permission"
        }
        pool.execute { installNow(f) }
        return "started"
    }

    private fun registerReceiver() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        phase = "prompt"
                        @Suppress("DEPRECATION")
                        val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                                      else intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                        try {
                            if (confirm != null) act.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Exception) {
                            error = "Android didn’t open its install screen."
                            phase = "error"
                        }
                    }
                    PackageInstaller.STATUS_SUCCESS -> phase = "installed"
                    PackageInstaller.STATUS_FAILURE_ABORTED -> { error = ""; phase = "done" }   // the install screen was cancelled: try again any time
                    else -> {
                        error = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Android couldn’t install the update."
                        phase = "error"
                    }
                }
            }
        }
        val filter = IntentFilter(installAction)
        if (Build.VERSION.SDK_INT >= 33) act.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED) else act.registerReceiver(r, filter)
        receiver = r
    }

    private fun installNow(f: File) {
        phase = "installing"
        try {
            val installer = act.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(act.packageName)
            val id = installer.createSession(params)
            val session = installer.openSession(id)
            try {
                f.inputStream().use { input ->
                    session.openWrite("KlickDepot.apk", 0, f.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                registerReceiver()
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(act, id, Intent(installAction).setPackage(act.packageName), flags)
                session.commit(pending.intentSender)
            } finally {
                session.close()
            }
        } catch (e: Exception) {
            error = e.message ?: "Android couldn’t install the update."
            phase = "error"
        }
    }

    fun destroy() {
        receiver?.let { try { act.unregisterReceiver(it) } catch (e: Exception) { } }
        receiver = null
    }
}
