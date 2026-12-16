package app.flump.klickdock

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper

/**
 * The browser's own "query log": the hosts that pages asked for while ad blocking was on, and whether each was blocked.
 * The list lives in memory only and is gone when the app closes. Private tabs are never added.
 * The hourly totals behind the statistics are kept as plain numbers, for the last day.
 */
object QueryLog {
    class Entry(val host: String, val page: String, val blocked: Boolean, var time: Long, var count: Int)
    class Stats(val total: Long, val blocked: Long, val perHourTotal: LongArray, val perHourBlocked: LongArray)

    private const val MAX = 1000
    private val items = ArrayDeque<Entry>()
    private val topAll = HashMap<String, Int>()
    private val topBlocked = HashMap<String, Int>()
    private lateinit var prefs: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private var flushQueued = false
    private var pendTotal = 0L
    private var pendBlocked = 0L
    private var pendHour = 0L

    fun init(c: Context) { if (!::prefs.isInitialized) prefs = c.applicationContext.getSharedPreferences("querylog", Context.MODE_PRIVATE) }

    private fun hourNow() = System.currentTimeMillis() / 3600000L

    @Synchronized fun add(host: String, page: String, blocked: Boolean) {
        if (host.isEmpty()) return
        val now = System.currentTimeMillis()
        var found: Entry? = null
        var i = 0
        for (e in items) { if (i++ >= 25) break; if (e.blocked == blocked && e.host == host && e.page == page) { found = e; break } }
        if (found != null) { found.count++; found.time = now; items.remove(found); items.addFirst(found) }
        else { items.addFirst(Entry(host, page, blocked, now, 1)); while (items.size > MAX) items.removeLast() }
        topAll[host] = (topAll[host] ?: 0) + 1
        if (blocked) topBlocked[host] = (topBlocked[host] ?: 0) + 1
        if (topAll.size > 3000) { topAll.clear(); topBlocked.clear() }
        val h = hourNow()
        if (pendHour != h) { flushNow(); pendHour = h }
        pendTotal++
        if (blocked) pendBlocked++
        if (!flushQueued) { flushQueued = true; handler.postDelayed({ flush() }, 5000) }
    }

    @Synchronized fun list(): List<Entry> = items.toList()

    @Synchronized fun clear() { items.clear(); topAll.clear(); topBlocked.clear() }

    @Synchronized fun flush() { flushQueued = false; flushNow() }

    private fun flushNow() {
        if (!::prefs.isInitialized || (pendTotal == 0L && pendBlocked == 0L)) return
        val e = prefs.edit()
        val kt = "t_$pendHour"; val kb = "b_$pendHour"
        e.putLong(kt, prefs.getLong(kt, 0L) + pendTotal)
        e.putLong(kb, prefs.getLong(kb, 0L) + pendBlocked)
        val keep = hourNow() - 30
        for (k in prefs.all.keys) { val n = k.substring(2).toLongOrNull() ?: continue; if (n < keep) e.remove(k) }
        e.apply()
        pendTotal = 0L; pendBlocked = 0L
    }

    /** The last 24 hours, oldest hour first. The last one is the hour that is running now. */
    @Synchronized fun stats(): Stats {
        flushNow()
        val t = LongArray(24); val b = LongArray(24)
        if (::prefs.isInitialized) {
            val now = hourNow()
            for (k in 0..23) { val h = now - (23 - k); t[k] = prefs.getLong("t_$h", 0L); b[k] = prefs.getLong("b_$h", 0L) }
        }
        return Stats(t.sum(), b.sum(), t, b)
    }

    @Synchronized fun topBlocked(n: Int): List<Pair<String, Int>> = topBlocked.entries.sortedByDescending { it.value }.take(n).map { Pair(it.key, it.value) }
    @Synchronized fun topAll(n: Int): List<Pair<String, Int>> = topAll.entries.sortedByDescending { it.value }.take(n).map { Pair(it.key, it.value) }
}
