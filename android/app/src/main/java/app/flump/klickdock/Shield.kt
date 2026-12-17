package app.flump.klickdock

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The privacy extras of the built-in browser: counters for what was blocked, tracking parameters taken out of
 * addresses and the HTTPS-only setting. Only numbers are kept, never what sites or pages they were for.
 */
object Shield {
    const val ADS = 0
    const val POPUPS = 1
    const val PARAMS = 2
    const val HTTPS = 3
    const val PERMS = 4

    private val NAMES = arrayOf("ads", "popups", "params", "https", "perms")
    private lateinit var prefs: SharedPreferences
    private val pending = LongArray(5)
    private val handler = Handler(Looper.getMainLooper())
    private var flushQueued = false
    private val httpOk = HashSet<String>()

    fun init(c: Context) {
        if (::prefs.isInitialized) return
        prefs = c.getSharedPreferences("shield", Context.MODE_PRIVATE)
        if (!prefs.contains("since")) prefs.edit().putString("since", day(0)).apply()
    }

    private fun day(back: Int): String {
        val f = SimpleDateFormat("yyyyMMdd", Locale.US)
        return f.format(Date(System.currentTimeMillis() - back * 86400000L))
    }

    // ---------- settings ----------

    var httpsOn: Boolean
        get() = ::prefs.isInitialized && prefs.getBoolean("https", true)
        set(v) { if (::prefs.isInitialized) prefs.edit().putBoolean("https", v).apply() }

    var stripOn: Boolean
        get() = ::prefs.isInitialized && prefs.getBoolean("strip", true)
        set(v) { if (::prefs.isInitialized) prefs.edit().putBoolean("strip", v).apply() }

    /** Browser identity. Default "rwonly" (the engine's own identity without the X-Requested-With header). Test values: "chrome" (looks like Chrome), "linux" (copies Chrome on a tablet, Linux desktop form), "nometa" (without the client hint changes), "uaonly" (only the custom user agent text), "rwonly" (only the X-Requested-With header removed), "plain" (the engine's own identity). Read when the app starts. */
    var idMode: String
        get() = if (::prefs.isInitialized) (prefs.getString("idmode", "rwonly") ?: "rwonly") else "rwonly"
        set(v) { if (::prefs.isInitialized) prefs.edit().putString("idmode", v).apply() }

    var dntOn: Boolean
        get() = !::prefs.isInitialized || prefs.getBoolean("dnt", true)
        set(v) { if (::prefs.isInitialized) prefs.edit().putBoolean("dnt", v).apply() }

    var thirdOff: Boolean
        get() = ::prefs.isInitialized && prefs.getBoolean("third", false)
        set(v) { if (::prefs.isInitialized) prefs.edit().putBoolean("third", v).apply() }

    var fpOn: Boolean
        get() = ::prefs.isInitialized && prefs.getBoolean("fp", false)
        set(v) { if (::prefs.isInitialized) prefs.edit().putBoolean("fp", v).apply() }

    var safeOn: Boolean
        get() = !::prefs.isInitialized || prefs.getBoolean("safe", true)
        set(v) { if (::prefs.isInitialized) prefs.edit().putBoolean("safe", v).apply() }

    /** What to do when a site asks for the camera and microphone, or for the location: "ask", "always" or "off". */
    var camMode: String
        get() = if (::prefs.isInitialized) prefs.getString("cam", "ask") ?: "ask" else "ask"
        set(v) { if (::prefs.isInitialized) prefs.edit().putString("cam", v).apply() }

    var locMode: String
        get() = if (::prefs.isInitialized) prefs.getString("loc", "ask") ?: "ask" else "ask"
        set(v) { if (::prefs.isInitialized) prefs.edit().putString("loc", v).apply() }

    // ---------- counters ----------

    @Synchronized fun count(kind: Int) {
        pending[kind]++
        if (!flushQueued) { flushQueued = true; handler.postDelayed({ flush() }, 4000) }
    }

    @Synchronized fun flush() {
        flushQueued = false
        if (!::prefs.isInitialized) return
        val e = prefs.edit()
        var sum = 0L
        for (i in 0..4) {
            if (pending[i] > 0) {
                e.putLong("t_" + NAMES[i], prefs.getLong("t_" + NAMES[i], 0L) + pending[i])
                sum += pending[i]
                pending[i] = 0L
            }
        }
        if (sum > 0) { val k = "d_" + day(0); e.putLong(k, prefs.getLong(k, 0L) + sum) }
        // days older than two weeks are not needed
        val keep = HashSet<String>().also { s -> for (i in 0..13) s.add("d_" + day(i)) }
        for (k in prefs.all.keys) if (k.startsWith("d_") && k !in keep) e.remove(k)
        e.apply()
    }

    @Synchronized fun total(kind: Int): Long = if (!::prefs.isInitialized) 0L else prefs.getLong("t_" + NAMES[kind], 0L) + pending[kind]

    @Synchronized fun week(): Long {
        if (!::prefs.isInitialized) return 0L
        var n = pending.sum()
        for (i in 0..6) n += prefs.getLong("d_" + day(i), 0L)
        return n
    }

    /** The counts for the last seven days, oldest first. Today is the last one. */
    @Synchronized fun days(): LongArray {
        val out = LongArray(7)
        if (!::prefs.isInitialized) return out
        for (i in 0..6) out[6 - i] = prefs.getLong("d_" + day(i), 0L)
        out[6] += pending.sum()
        return out
    }

    /** Wipes the totals and the daily counts and starts counting again from today. The Shield settings are left alone. */
    @Synchronized fun resetStats() {
        for (i in 0..4) pending[i] = 0L
        if (!::prefs.isInitialized) return
        val e = prefs.edit()
        for (k in prefs.all.keys) if (k.startsWith("t_") || k.startsWith("d_")) e.remove(k)
        e.putString("since", day(0))
        e.apply()
    }

    fun since(): String {
        if (!::prefs.isInitialized) return ""
        return try {
            val d = SimpleDateFormat("yyyyMMdd", Locale.US).parse(prefs.getString("since", day(0)) ?: day(0))
            SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(d!!)
        } catch (e: Exception) { "" }
    }

    // ---------- tracking parameters ----------

    private val TRACKING = setOf(
        "fbclid", "gclid", "gbraid", "wbraid", "dclid", "msclkid", "mc_eid", "mc_cid", "igshid", "yclid",
        "twclid", "ttclid", "_hsenc", "_hsmi", "mkt_tok", "vero_id", "oly_anon_id", "oly_enc_id", "ref_src"
    )

    /** The address without its tracking parameters, or null when there was nothing to take out. */
    fun stripTracking(url: String): String? {
        if (!url.startsWith("http")) return null
        return try {
            val u = Uri.parse(url)
            val q = u.encodedQuery ?: return null
            val parts = q.split('&')
            val kept = parts.filter { p ->
                val k = Uri.decode(p.substringBefore('=')).lowercase()
                !(k.startsWith("utm_") || k in TRACKING)
            }
            if (kept.size == parts.size) null
            else u.buildUpon().encodedQuery(if (kept.isEmpty()) null else kept.joinToString("&")).build().toString()
        } catch (e: Exception) { null }
    }

    // ---------- HTTPS-only ----------

    /** The https twin of a plain http address, or null when it should stay as it is (home network, odd ports, https already). */
    fun upgrade(url: String): String? {
        if (!url.startsWith("http://", true)) return null
        return try {
            val u = Uri.parse(url)
            val host = u.host ?: return null
            if (Net.isPrivateHost(host) || httpAllowed(host)) return null
            if (u.port != -1) return null
            "https://" + url.substring(7)
        } catch (e: Exception) { null }
    }

    @Synchronized fun allowHttp(host: String) { httpOk.add(host.lowercase().removePrefix("www.")) }
    @Synchronized fun httpAllowed(host: String): Boolean = httpOk.contains(host.lowercase().removePrefix("www."))
}
