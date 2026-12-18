package app.flump.klickdock

import org.json.JSONArray
import org.json.JSONObject

/** Address bar suggestions: saved library links plus pages visited in the normal (not private) tabs. */
class AddrSuggest {
    class Hit(val url: String, val title: String, val score: Int)
    private class Vis(var title: String, var n: Int, var last: Long)

    private val lib = ArrayList<Pair<String, String>>()
    private val vis = LinkedHashMap<String, Vis>()
    private val MAX = 1500

    // ---- data ----
    /** [[url, title], ...] from the library, private folder left out. */
    fun setLibrary(json: String) {
        try {
            val a = JSONArray(json)
            val out = ArrayList<Pair<String, String>>()
            for (i in 0 until a.length()) { val e = a.getJSONArray(i); out.add(Pair(e.getString(0), e.optString(1, ""))) }
            synchronized(this) { lib.clear(); lib.addAll(out) }
        } catch (e: Exception) { }
    }

    fun loadVisited(json: String) {
        try {
            val a = JSONArray(json)
            synchronized(this) {
                vis.clear()
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    vis[o.getString("u")] = Vis(o.optString("t", ""), o.optInt("n", 1), o.optLong("l", 0L))
                }
            }
        } catch (e: Exception) { }
    }

    fun visitedJson(): String = synchronized(this) {
        val a = JSONArray()
        for ((u, v) in vis) a.put(JSONObject().put("u", u).put("t", v.title).put("n", v.n).put("l", v.last))
        a.toString()
    }

    fun clearVisited() { synchronized(this) { vis.clear() } }

    /** The page without its query and fragment, so search words are never kept. */
    private fun norm(url: String): String? {
        return try {
            val u = java.net.URI(url)
            val sc = (u.scheme ?: "").lowercase()
            if (sc != "http" && sc != "https") return null
            val h = (u.host ?: return null).lowercase()
            var p = u.rawPath ?: ""
            if (p.isEmpty()) p = "/"
            "$sc://$h$p"
        } catch (e: Exception) { null }
    }

    fun visit(url: String, title: String) {
        val k = norm(url) ?: return
        val title = if (title.startsWith("data:") || title.startsWith("about:")) "" else title   // an error page is named after its own data address
        synchronized(this) {
            val v = vis[k]
            val now = System.currentTimeMillis()
            if (v == null) vis[k] = Vis(title.take(120), 1, now) else { v.n++; v.last = now; if (title.isNotBlank()) v.title = title.take(120) }
            if (vis.size > MAX) {
                val old = vis.entries.sortedBy { it.value.last }.take(150).map { it.key }
                old.forEach { vis.remove(it) }
            }
        }
    }

    // ---- matching ----
    private fun bare(s: String): String {
        var x = s.lowercase()
        if (x.startsWith("https://")) x = x.substring(8) else if (x.startsWith("http://")) x = x.substring(7)
        if (x.startsWith("www.")) x = x.substring(4)
        return x
    }

    private fun candidates(withVisited: Boolean): List<Hit> {
        val out = ArrayList<Hit>()
        val now = System.currentTimeMillis()
        synchronized(this) {
            for ((u, t) in lib) out.add(Hit(u, t, 60))
            if (withVisited) for ((u, v) in vis) {
                val days = ((now - v.last) / 86400000L).toInt()
                out.add(Hit(u, v.title, v.n * 10 + (if (days < 3) 30 else if (days < 14) 15 else 0)))
            }
        }
        return out
    }

    /** What to add after what was typed, Firefox style: a host ("git" gives "hub.com/") or the rest of a page address. Null when nothing fits. */
    fun complete(typed: String, withVisited: Boolean): String? {
        val qn = bare(typed.trim())
        if (qn.isEmpty() || qn.contains(' ')) return null
        val cand = candidates(withVisited)
        if (!qn.contains('/')) {
            val byHost = HashMap<String, Int>()
            for (c in cand) {
                val b = bare(c.url)
                val h = b.substringBefore('/')
                if (h.length > qn.length && h.startsWith(qn)) byHost[h] = (byHost[h] ?: 0) + c.score
            }
            val best = byHost.entries.maxByOrNull { it.value } ?: return null
            return best.key.substring(qn.length) + "/"
        }
        var bestUrl: String? = null
        var bestScore = -1
        for (c in cand) {
            val b = bare(c.url)
            if (b.length > qn.length && b.startsWith(qn) && c.score > bestScore) { bestScore = c.score; bestUrl = b }
        }
        return bestUrl?.substring(qn.length)
    }

    /** Up to [max] matches for the words typed, saved links first. */
    fun list(typed: String, withVisited: Boolean, max: Int): List<Hit> {
        val toks = typed.lowercase().trim().split(' ').filter { it.isNotEmpty() }
        if (toks.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val scored = ArrayList<Hit>()
        for (c in candidates(withVisited)) {
            val hay = c.url.lowercase() + " " + c.title.lowercase()
            if (!toks.all { hay.contains(it) }) continue
            var s = c.score
            val b = bare(c.url)
            if (b.startsWith(toks[0])) s += 200
            if (c.title.lowercase().startsWith(toks[0])) s += 100
            scored.add(Hit(c.url, c.title, s))
        }
        val out = ArrayList<Hit>()
        for (h in scored.sortedByDescending { it.score }) {
            val k = norm(h.url) ?: h.url
            if (seen.add(k)) out.add(h)
            if (out.size >= max) break
        }
        return out
    }
}
