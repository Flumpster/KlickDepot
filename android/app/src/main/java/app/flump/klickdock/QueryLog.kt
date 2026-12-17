package app.flump.klickdock

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject

/**
 * The browser's own "query log": the hosts that pages asked for while ad blocking was on, and whether each was blocked.
 * The list itself lives in memory only and is gone when the app closes. Private tabs are never added.
 * The totals and the busiest hosts behind the statistics are kept for the last day as plain counts, one set for each hour.
 */
object QueryLog {
    class Entry(val host: String, val page: String, var blocked: Boolean, var time: Long, var count: Int)
    class Stats(val total: Long, val blocked: Long, val perHourTotal: LongArray, val perHourBlocked: LongArray)

    private const val MAX = 1000
    private const val HOST_CAP = 400
    private val items = ArrayDeque<Entry>()
    private lateinit var prefs: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private var flushQueued = false
    private var pendTotal = 0L
    private var pendBlocked = 0L
    private var curHour = 0L
    private var cur = HashMap<String, IntArray>()   // this hour: host -> [requests, blocked]
    private var hostsDirty = false

    @Synchronized fun init(c: Context) {
        if (::prefs.isInitialized) return
        prefs = c.applicationContext.getSharedPreferences("querylog", Context.MODE_PRIVATE)
        curHour = hourNow()
        cur = loadHour(curHour)
    }

    private fun hourNow() = System.currentTimeMillis() / 3600000L

    private fun loadHour(h: Long): HashMap<String, IntArray> {
        val m = HashMap<String, IntArray>()
        if (!::prefs.isInitialized) return m
        try {
            val o = JSONObject(prefs.getString("h_$h", "{}") ?: "{}")
            for (k in o.keys()) { val a = o.getJSONArray(k); m[k] = intArrayOf(a.getInt(0), a.getInt(1)) }
        } catch (e: Exception) { }
        return m
    }

    @Synchronized fun add(host: String, page: String, blocked: Boolean) {
        if (host.isEmpty()) return
        val now = System.currentTimeMillis()
        val h = hourNow()
        if (curHour != h) { flushNow(); curHour = h; cur = loadHour(h) }
        var found: Entry? = null
        var i = 0
        for (e in items) { if (i++ >= 25) break; if (e.blocked == blocked && e.host == host && e.page == page) { found = e; break } }
        if (found != null) { found.count++; found.time = now; items.remove(found); items.addFirst(found) }
        else { items.addFirst(Entry(host, page, blocked, now, 1)); while (items.size > MAX) items.removeLast() }
        val a = cur[host]
        if (a != null) { a[0]++; if (blocked) a[1]++; hostsDirty = true }
        else if (cur.size < HOST_CAP) { cur[host] = intArrayOf(1, if (blocked) 1 else 0); hostsDirty = true }
        pendTotal++
        if (blocked) pendBlocked++
        if (!flushQueued) { flushQueued = true; handler.postDelayed({ flush() }, 5000) }
    }

    @Synchronized fun list(): List<Entry> = items.toList()

    @Synchronized fun clear() { items.clear() }

    /** Wipes the saved hourly counts and top sites behind the Statistics tab. The list in the Query log tab is left alone. */
    @Synchronized fun resetStats() {
        pendTotal = 0L; pendBlocked = 0L; hostsDirty = false
        cur = HashMap()
        if (::prefs.isInitialized) prefs.edit().clear().apply()
    }

    /** After the person blocks or unblocks a host, the rows for it in the log show the new state. */
    @Synchronized fun setBlockedFor(host: String, blocked: Boolean) { for (e in items) if (e.host == host) e.blocked = blocked }

    @Synchronized fun flush() { flushQueued = false; flushNow() }

    private fun flushNow() {
        if (!::prefs.isInitialized) return
        if (pendTotal == 0L && pendBlocked == 0L && !hostsDirty) return
        val e = prefs.edit()
        if (pendTotal > 0L || pendBlocked > 0L) {
            val kt = "t_$curHour"; val kb = "b_$curHour"
            e.putLong(kt, prefs.getLong(kt, 0L) + pendTotal)
            e.putLong(kb, prefs.getLong(kb, 0L) + pendBlocked)
        }
        if (hostsDirty) {
            val o = JSONObject()
            for ((k, v) in cur) o.put(k, JSONArray().put(v[0]).put(v[1]))
            e.putString("h_$curHour", o.toString())
        }
        val keep = hourNow() - 24 * 7 - 2   // a week of hourly counts, for the 7 days view
        for (k in prefs.all.keys) { val n = k.substring(2).toLongOrNull() ?: continue; if (n < keep) e.remove(k) }
        e.apply()
        pendTotal = 0L; pendBlocked = 0L; hostsDirty = false
    }

    /** The last 24 hours (or [hours]), oldest hour first. The last one is the hour that is running now. */
    @Synchronized fun stats(hours: Int = 24): Stats {
        flushNow()
        val t = LongArray(hours); val b = LongArray(hours)
        if (::prefs.isInitialized) {
            val now = hourNow()
            for (k in 0 until hours) { val h = now - (hours - 1 - k); t[k] = prefs.getLong("t_$h", 0L); b[k] = prefs.getLong("b_$h", 0L) }
        }
        return Stats(t.sum(), b.sum(), t, b)
    }

    private fun merged(blockedOnly: Boolean, n: Int, hours: Int): List<Pair<String, Int>> {
        flushNow()
        val sum = HashMap<String, Int>()
        val now = hourNow()
        for (k in 0 until hours) {
            for ((host, v) in loadHour(now - k)) { val c = if (blockedOnly) v[1] else v[0]; if (c > 0) sum[host] = (sum[host] ?: 0) + c }
        }
        return sum.entries.sortedByDescending { it.value }.take(n).map { Pair(it.key, it.value) }
    }

    @Synchronized fun topBlocked(n: Int, hours: Int = 24): List<Pair<String, Int>> = merged(true, n, hours)
    @Synchronized fun topAll(n: Int, hours: Int = 24): List<Pair<String, Int>> = merged(false, n, hours)
}
