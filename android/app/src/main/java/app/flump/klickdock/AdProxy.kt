package app.flump.klickdock

import android.content.Context
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * A tiny proxy that lives inside the app. WebView can't cancel a request, so blocked hosts are sent here and the connection is dropped.
 * The page then gets a real network error, like with uBlock Origin. Everything else is passed straight through, HTTPS stays end to end.
 * The ad blocker marks a host when it has decided the whole host is blocked. Opening a host as a page clears its mark.
 */
object AdProxy {
    private val marks = ConcurrentHashMap<String, Long>()
    private val pool = Executors.newCachedThreadPool()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var installed = false
    private const val HOLD = 5L * 60 * 1000

    fun active() = installed
    fun port(): Int = server?.localPort ?: 0

    /** What the proxy last did to a host, kept for a minute so an error page can say if the proxy was involved. */
    private val notes = ConcurrentHashMap<String, Pair<Long, String>>()
    private fun note(host: String, what: String) { notes[host.lowercase()] = Pair(System.currentTimeMillis(), what) }
    fun noteFor(host: String): String {
        val n = notes[host.lowercase()] ?: return "Shield proxy: no problem seen for this site"
        return if (System.currentTimeMillis() - n.first < 60000) "Shield proxy: " + n.second else "Shield proxy: no problem seen for this site"
    }

    /** Hosts a tab has just opened as a page. The proxy never refuses these, so another tab's request can't block a page being opened. */
    private val pages = ConcurrentHashMap<String, Long>()
    private const val PAGE_HOLD = 3L * 60 * 1000
    private fun isPage(h: String): Boolean {
        val t = pages[h] ?: return false
        if (t < System.currentTimeMillis()) { pages.remove(h); return false }
        return true
    }
    fun page(host: String) { val h = host.lowercase(); pages[h] = System.currentTimeMillis() + PAGE_HOLD; marks.remove(h) }

    /** Returns false when the host is being opened as a page, so the caller blocks the request another way. */
    fun mark(host: String): Boolean { val h = host.lowercase(); if (isPage(h)) return false; marks[h] = System.currentTimeMillis() + HOLD; return true }
    /** For a host the person blocked on purpose. */
    fun markHard(host: String) { marks[host.lowercase()] = System.currentTimeMillis() + HOLD; pages.remove(host.lowercase()) }
    fun unmark(host: String) { marks.remove(host.lowercase()) }
    fun clearMarks() { marks.clear() }

    private fun refused(host: String): Boolean {
        val h = host.lowercase()
        if (isPage(h)) return false
        val t = marks[h] ?: return false
        if (t < System.currentTimeMillis()) { marks.remove(h); return false }
        return true
    }

    @Synchronized
    fun start(ctx: Context) {
        if (server != null) return
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
            val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            server = ss
            val t = Thread {
                try {
                    while (true) {
                        val c = ss.accept()
                        pool.execute { handle(c) }
                    }
                } catch (e: Throwable) {
                    // the proxy is gone, so WebView must not keep pointing at it
                    stopInternal()
                }
            }
            t.isDaemon = true
            t.start()
            val cfg = ProxyConfig.Builder().addProxyRule("127.0.0.1:" + ss.localPort).build()
            ProxyController.getInstance().setProxyOverride(cfg, Executor { r -> r.run() }, Runnable { installed = true })
        } catch (e: Throwable) {
            stopInternal()
        }
    }

    @Synchronized
    fun stop() { stopInternal() }

    private fun stopInternal() {
        installed = false
        try { if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) ProxyController.getInstance().clearProxyOverride(Executor { r -> r.run() }, Runnable { }) } catch (e: Throwable) { }
        try { server?.close() } catch (e: Throwable) { }
        server = null
        marks.clear()
    }

    /** Tries every address a site has, IPv4 first, a few seconds each. A VPN often has no IPv6 route or drops one address of a busy site, and a single try would fail the whole page. */
    private fun openUpstream(host: String, port: Int): Socket {
        val all = try { InetAddress.getAllByName(host).toList() } catch (e: Throwable) { note(host, "could not look the site up (" + e.javaClass.simpleName + ")"); throw e }
        val list = all.sortedBy { if (it is java.net.Inet4Address) 0 else 1 }
        var last: Throwable? = null
        for ((i, a) in list.withIndex()) {
            val s = Socket()
            try {
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(a, port), if (i == list.lastIndex) 12000 else 4000)
                return s
            } catch (e: Throwable) { last = e; try { s.close() } catch (x: Throwable) { } }
        }
        note(host, "could not connect (" + (last?.javaClass?.simpleName ?: "unknown") + ")")
        throw last ?: java.io.IOException("no address")
    }

    private fun readHead(ins: InputStream): String? {
        val sb = StringBuilder()
        var last4 = 0
        while (sb.length < 65536) {
            val b = ins.read()
            if (b < 0) return null
            sb.append(b.toChar())
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) return sb.toString()
        }
        return null
    }

    private fun handle(c: Socket) {
        var up: Socket? = null
        try {
            c.soTimeout = 0
            c.tcpNoDelay = true
            val cin = c.getInputStream()
            val cout = c.getOutputStream()
            val head = readHead(cin) ?: run { c.close(); return }
            val lines = head.split("\r\n")
            val parts = lines[0].split(" ")
            if (parts.size < 3) { c.close(); return }
            val method = parts[0]
            val target = parts[1]
            val ver = parts[2]
            val host: String
            val port: Int
            var path = ""
            val tunnel = method.equals("CONNECT", ignoreCase = true)
            if (tunnel) {
                val i = target.lastIndexOf(':')
                host = if (i > 0) target.substring(0, i) else target
                port = if (i > 0) (target.substring(i + 1).toIntOrNull() ?: 443) else 443
            } else {
                val u = java.net.URI(target)
                host = u.host ?: run { c.close(); return }
                port = if (u.port > 0) u.port else 80
                path = (u.rawPath ?: "").ifEmpty { "/" } + (if (u.rawQuery != null) "?" + u.rawQuery else "")
            }
            if (refused(host)) {
                note(host, "refused the connection (blocked host)")
                // blocked: for a tunnel say yes and drop it so the connection fails, for plain http just drop it
                if (tunnel) { cout.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray()); cout.flush() }
                c.close()
                return
            }
            val s = openUpstream(host, port)
            up = s
            val uin = s.getInputStream()
            val uout = s.getOutputStream()
            if (tunnel) {
                cout.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                cout.flush()
            } else {
                val sb = StringBuilder()
                sb.append(method).append(' ').append(path).append(' ').append(ver).append("\r\n")
                for (k in 1 until lines.size) {
                    val l = lines[k]
                    if (l.isEmpty()) continue
                    val low = l.lowercase()
                    if (low.startsWith("proxy-connection:") || low.startsWith("connection:") || low.startsWith("proxy-authorization:")) continue
                    sb.append(l).append("\r\n")
                }
                sb.append("Connection: close\r\n\r\n")
                uout.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                uout.flush()
            }
            val upSock = s
            pool.execute {
                try { pipe(cin, uout) } catch (e: Throwable) { } finally { try { upSock.close() } catch (e: Throwable) { }; try { c.close() } catch (e: Throwable) { } }
            }
            try { pipe(uin, cout) } catch (e: Throwable) { } finally { try { s.close() } catch (e: Throwable) { }; try { c.close() } catch (e: Throwable) { } }
        } catch (e: Throwable) {
            try { up?.close() } catch (x: Throwable) { }
            try { c.close() } catch (x: Throwable) { }
        }
    }

    private fun pipe(from: InputStream, to: java.io.OutputStream) {
        val buf = ByteArray(16384)
        while (true) {
            val n = from.read(buf)
            if (n < 0) break
            to.write(buf, 0, n)
            to.flush()
        }
    }
}
