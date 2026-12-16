package app.flump.klickdock

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Keeps the filter lists on the device, loads them into the blocker and refreshes them every few days.
object AdBlock {
    private val LISTS = listOf(
        "ubo-filters" to "https://ublockorigin.github.io/uAssets/filters/filters.min.txt",
        "ubo-badware" to "https://ublockorigin.github.io/uAssets/filters/badware.min.txt",
        "ubo-privacy" to "https://ublockorigin.github.io/uAssets/filters/privacy.min.txt",
        "ubo-unbreak" to "https://ublockorigin.github.io/uAssets/filters/unbreak.min.txt",
        "ubo-quick-fixes" to "https://ublockorigin.github.io/uAssets/filters/quick-fixes.min.txt",
        "easylist" to "https://easylist.to/easylist/easylist.txt",
        "easyprivacy" to "https://easylist.to/easylist/easyprivacy.txt",
        "ubo-annoyances" to "https://ublockorigin.github.io/uAssets/filters/annoyances-others.txt",
        "ubo-cookies" to "https://ublockorigin.github.io/uAssets/filters/annoyances-cookies.txt",
        "antiadblock" to "https://easylist-downloads.adblockplus.org/antiadblockfilters.txt",
        "peterlowe" to "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext"
    )
    private const val MAX_AGE = 3L * 24 * 3600 * 1000

    @Volatile private var engine: AdEngine? = null
    @Volatile private var running = false

    fun ready() = engine != null

    fun shouldBlock(url: String, pageHost: String, type: Int): Boolean {
        val e = engine ?: return false
        return try { e.shouldBlock(url, pageHost, type) } catch (x: Throwable) { false }
    }

    fun js(host: String): String {
        val e = engine ?: return "[]"
        return try { e.scriptlets(host) } catch (x: Throwable) { "[]" }
    }

    fun proc(host: String): String {
        val e = engine ?: return "[]"
        return try { e.proc(host) } catch (x: Throwable) { "[]" }
    }

    fun css(host: String): String {
        val e = engine ?: return ""
        return try { e.css(host) } catch (x: Throwable) { "" }
    }

    // loads what is saved, then fetches fresh lists when they are old or missing
    fun start(ctx: Context) {
        if (running) return
        running = true
        val app = ctx.applicationContext
        Thread {
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                val dir = File(app.filesDir, "adlists").also { it.mkdirs() }
                if (engine == null) build(dir)
                val stamp = File(dir, "stamp")
                val last = try { stamp.readText().trim().toLong() } catch (e: Exception) { 0L }
                if (System.currentTimeMillis() - last > MAX_AGE) {
                    var got = 0
                    for ((name, url) in LISTS) if (download(url, File(dir, "$name.txt"))) got++
                    if (got > 0) { stamp.writeText(System.currentTimeMillis().toString()); build(dir) }
                }
            } catch (e: Throwable) {
            } finally { running = false }
        }.start()
    }

    private fun build(dir: File) {
        val e = AdEngine()
        for ((name, _) in LISTS) {
            val f = File(dir, "$name.txt")
            if (f.exists()) try { e.addList(f.readText()) } catch (x: Exception) { }
        }
        if (!e.isEmpty()) engine = e
    }

    private fun download(url: String, dest: File): Boolean {
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 30000
            c.setRequestProperty("User-Agent", "KlickDock")
            if (c.responseCode != 200) { c.disconnect(); return false }
            val tmp = File(dest.path + ".tmp")
            var total = 0L
            c.inputStream.use { ins -> tmp.outputStream().use { out ->
                val buf = ByteArray(32768)
                while (true) { val n = ins.read(buf); if (n < 0) break; total += n; if (total > 25_000_000L) throw Exception("too big"); out.write(buf, 0, n) }
            } }
            c.disconnect()
            if (total < 200) { tmp.delete(); return false }
            tmp.renameTo(dest)
        } catch (e: Exception) { false }
    }
}
