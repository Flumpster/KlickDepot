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
        "hagezi-light" to "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/light.txt",
        "hagezi-xiaomi" to "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/native.xiaomi.txt",
        "hagezi-apple" to "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/native.apple.txt",
        "hagezi-oppo" to "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/native.oppo-realme.txt",
        "hagezi-amazon" to "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/native.amazon.txt",
        "hagezi-tiktok" to "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/native.tiktok.txt",
        "peterlowe" to "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext"
    )
    private const val MAX_AGE = 3L * 24 * 3600 * 1000

    @Volatile private var engine: AdEngine? = null
    @Volatile private var running = false

    fun ready() = engine != null

    // a short plain line for the Shield panel, so a low score can be traced to the lists
    @Volatile private var note = ""
    @Volatile private var failed = ""
    @Volatile private var updated = 0L
    fun status(): String {
        val e = engine
        if (e != null) {
            val age = if (updated > 0) ((System.currentTimeMillis() - updated) / 3600000L).let { if (it < 1) "just now" else if (it < 48) "${it}h ago" else "${it / 24}d ago" } else "unknown"
            return "Filter lists: " + e.ruleCount + " rules loaded, updated " + age + (if (failed.isNotEmpty()) ". Not downloaded: $failed" else "")
        }
        return "Filter lists not loaded" + (if (note.isNotEmpty()) ": $note" else " yet") + (if (failed.isNotEmpty()) ". Not downloaded: $failed" else "")
    }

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
                updated = last
                if (System.currentTimeMillis() - last > MAX_AGE || engine == null || LISTS.any { !File(dir, it.first + ".txt").exists() }) {
                    var got = 0
                    val bad = ArrayList<String>()
                    note = "downloading"
                    for ((name, url) in LISTS) if (download(url, File(dir, "$name.txt"))) got++ else bad.add(name)
                    failed = bad.joinToString(", ")
                    if (got > 0) { val now = System.currentTimeMillis(); stamp.writeText(now.toString()); updated = now; build(dir) } else note = "no list could be downloaded"
                }
            } catch (e: Throwable) {
                note = e.javaClass.simpleName + (e.message?.let { " " + it.take(60) } ?: "")
            } finally { running = false }
        }.start()
    }

    private fun build(dir: File) {
        val e = AdEngine()
        for ((name, _) in LISTS) {
            val f = File(dir, "$name.txt")
            if (f.exists()) try { e.addList(f.readText()) } catch (x: Exception) { }
        }
        if (!e.isEmpty()) engine = e else note = "the saved lists are empty"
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
