package app.flump.klickdock

import android.text.Html
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Network jobs the page can't do itself because of cross-site limits: reading a page's title and icon, and checking a link. */
object Net {
    const val UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    class Reply(val conn: HttpURLConnection, val url: String, val code: Int)

    /** Opens the address and follows redirects by hand (up to 6), so every hop stays http or https. */
    fun open(url: String, method: String, timeoutMs: Int, ua: String = UA, cookie: String? = null): Reply {
        var u = url
        for (i in 0 until 6) {
            val scheme = URI(u).scheme?.lowercase()
            if (scheme != "http" && scheme != "https") throw IOException("Unsupported address")
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.requestMethod = method
            c.setRequestProperty("User-Agent", ua)
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            c.setRequestProperty("Accept-Language", "en")
            if (cookie != null) c.setRequestProperty("Cookie", cookie)
            val code = c.responseCode
            if (code in 301..308 && code != 304) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc == null) throw IOException("Redirect without a place to go")
                u = URL(URL(u), loc).toString()
                continue
            }
            return Reply(c, u, code)
        }
        throw IOException("Too many redirects")
    }

    /** The exposed password check (Have I Been Pwned range service). The 5 characters are all that is sent, padded replies hide how many match. */
    fun pwned(prefix: String): String {
        val o = JSONObject()
        try {
            val c = URL("https://api.pwnedpasswords.com/range/$prefix").openConnection() as HttpURLConnection
            c.connectTimeout = 12000; c.readTimeout = 12000
            c.setRequestProperty("User-Agent", "KlickDock")
            c.setRequestProperty("Add-Padding", "true")
            if (c.responseCode != 200) { c.disconnect(); return o.put("err", "code").toString() }
            val t = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            o.put("t", t)
        } catch (e: Exception) { o.put("err", e.javaClass.simpleName) }
        return o.toString()
    }

    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa") || (!h.contains(".") && !h.contains(":"))) return true
        val p = h.split(".").mapNotNull { it.toIntOrNull() }
        if (p.size != 4 || p.any { it !in 0..255 }) return false
        return p[0] == 10 || p[0] == 127 || (p[0] == 172 && p[1] in 16..31) || (p[0] == 192 && p[1] == 168) ||
            (p[0] == 100 && p[1] in 64..127) || (p[0] == 169 && p[1] == 254)
    }

    /** {"code":200,"ms":120,"final":"https://..."} or {"code":0,"err":"..."} */
    fun check(url: String): String {
        val t0 = System.currentTimeMillis()
        val o = JSONObject()
        try {
            var r = open(url, "HEAD", 9000)
            // some servers refuse HEAD, so a refusal gets a second look with GET
            if (r.code >= 400 || r.code == 0) {
                r.conn.disconnect()
                r = open(url, "GET", 9000)
            }
            o.put("code", r.code).put("final", r.url).put("ms", System.currentTimeMillis() - t0)
            r.conn.disconnect()
        } catch (e: SSLException) {
            o.put("code", 0).put("cert", true).put("err", "Certificate problem")
        } catch (e: UnknownHostException) {
            o.put("code", 0).put("err", "No such site")
        } catch (e: SocketTimeoutException) {
            o.put("code", 0).put("err", "Timed out")
        } catch (e: IOException) {
            o.put("code", 0).put("err", e.message?.take(80) ?: "Couldn’t connect")
        } catch (e: Exception) {
            o.put("code", 0).put("err", "Couldn’t check it")
        }
        return o.toString()
    }

    private fun attr(tag: String, name: String): String? {
        val m = Regex("""\b$name\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE).find(tag) ?: return null
        return m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }
    }

    private fun clean(s: String?): String {
        if (s == null) return ""
        val t = if (Regex("[&<]").containsMatchIn(s)) Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString() else s
        return t.replace(Regex("\\s+"), " ").trim()
    }

    private fun abs(base: String, ref: String?): String {
        if (ref.isNullOrBlank()) return ""
        return try {
            val r = URL(URL(base), ref.trim()).toString()
            if (r.startsWith("http://")) "https://" + r.removePrefix("http://") else r
        } catch (e: Exception) {
            ""
        }
    }

    /** {"data":"data:image/...;base64,..."} or {"err":"..."}. Lets the page crop a remote picture without cross-site limits. */
    fun image(url: String): String {
        val o = JSONObject()
        try {
            val r = open(url, "GET", 12000)
            if (r.code !in 200..299) { r.conn.disconnect(); return o.put("err", "Answered ${r.code}").toString() }
            val type = (r.conn.contentType ?: "").substringBefore(";").trim().lowercase()
            if (!type.startsWith("image/") || type.contains("svg")) { r.conn.disconnect(); return o.put("err", "Not a picture").toString() }
            val raw = r.conn.inputStream.use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16384)
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    buf.write(chunk, 0, n)
                    if (buf.size() > 6_000_000) throw IOException("Picture too big")
                }
                buf.toByteArray()
            }
            r.conn.disconnect()
            o.put("data", "data:" + type + ";base64," + android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP))
        } catch (e: Exception) {
            o.put("err", e.message?.take(80) ?: "Couldn’t load it")
        }
        return o.toString()
    }

    /** {"title":"...","desc":"...","img":"...","icon":"...","final":"..."} (empty fields when the page doesn't have them) */
    fun meta(url: String): String {
        val o = JSONObject()
        try {
            val r = open(url, "GET", 10000)
            if (r.code !in 200..299) { r.conn.disconnect(); return o.put("err", "Answered ${r.code}").toString() }
            val type = r.conn.contentType ?: ""
            if (type.isNotEmpty() && !type.contains("html", true) && !type.contains("xml", true)) {
                r.conn.disconnect()
                return o.put("final", r.url).put("icon", abs(r.url, "/favicon.ico")).toString()
            }
            val raw = r.conn.inputStream.use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (buf.size() < 300_000) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    buf.write(chunk, 0, n)
                }
                buf.toByteArray()
            }
            r.conn.disconnect()
            val head0 = String(raw, 0, minOf(raw.size, 4096), Charsets.ISO_8859_1)
            val cs = (Regex("""charset\s*=\s*["']?([\w-]+)""", RegexOption.IGNORE_CASE).find(type)?.groupValues?.get(1)
                ?: Regex("""<meta[^>]+charset\s*=\s*["']?([\w-]+)""", RegexOption.IGNORE_CASE).find(head0)?.groupValues?.get(1))
                ?.let { try { java.nio.charset.Charset.forName(it) } catch (e: Exception) { null } } ?: Charsets.UTF_8
            val html = String(raw, cs)
            val metas = Regex("<meta\\s[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()
            fun metaOf(vararg keys: String): String? {
                for (k in keys) for (m in metas) {
                    val key = attr(m, "property") ?: attr(m, "name") ?: continue
                    if (key.equals(k, true)) { val v = attr(m, "content"); if (!v.isNullOrBlank()) return v }
                }
                return null
            }
            val title = clean(metaOf("og:title", "twitter:title")
                ?: Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)?.groupValues?.get(1))
            val desc = clean(metaOf("og:description", "description", "twitter:description"))
            val img = abs(r.url, metaOf("og:image:secure_url", "og:image", "twitter:image", "twitter:image:src"))
            var icon = ""
            val links = Regex("<link\\s[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()
            val rels = links.mapNotNull { l -> val rel = attr(l, "rel")?.lowercase() ?: return@mapNotNull null; val href = attr(l, "href") ?: return@mapNotNull null; Pair(rel, href) }
            icon = abs(r.url, (rels.firstOrNull { it.first.contains("apple-touch-icon") }
                ?: rels.firstOrNull { it.first.split(" ").contains("icon") || it.first.contains("shortcut icon") })?.second)
            if (icon.isEmpty()) icon = abs(r.url, "/favicon.ico")
            o.put("title", title.take(300)).put("desc", desc.take(600)).put("img", img).put("icon", icon).put("final", r.url)
        } catch (e: Exception) {
            o.put("err", e.message ?: "failed")
        }
        return o.toString()
    }
}
