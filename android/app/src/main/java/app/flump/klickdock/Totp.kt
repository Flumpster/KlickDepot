package app.flump.klickdock

import java.net.URI
import java.net.URLDecoder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The 6 digit one-time codes (TOTP, RFC 6238), worked out here so the browser can put one into a page.
 * Takes what the vault stores: a plain secret ("JBSWY3DPEHPK3PXP") or an otpauth:// address with digits, period and algorithm.
 */
class Totp private constructor(private val key: ByteArray, private val digits: Int, private val period: Int, private val algo: String) {
    fun code(atMs: Long = System.currentTimeMillis()): String {
        val step = atMs / 1000 / period
        val msg = ByteArray(8)
        var c = step
        for (i in 7 downTo 0) { msg[i] = (c and 0xff).toByte(); c = c shr 8 }
        val mac = Mac.getInstance(algo)
        mac.init(SecretKeySpec(key, algo))
        val h = mac.doFinal(msg)
        val o = h[h.size - 1].toInt() and 15
        val bin = ((h[o].toInt() and 127) shl 24) or ((h[o + 1].toInt() and 255) shl 16) or ((h[o + 2].toInt() and 255) shl 8) or (h[o + 3].toInt() and 255)
        var mod = 1L
        repeat(digits) { mod *= 10 }
        return (bin.toLong() % mod).toString().padStart(digits, '0')
    }

    companion object {
        private const val A = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

        private fun b32(s: String): ByteArray? {
            val clean = s.replace(Regex("[\\s=-]"), "").uppercase()
            if (clean.isEmpty()) return null
            val out = ArrayList<Byte>()
            var buf = 0; var bits = 0
            for (ch in clean) {
                val v = A.indexOf(ch)
                if (v < 0) return null
                buf = (buf shl 5) or v; bits += 5
                if (bits >= 8) { bits -= 8; out.add(((buf shr bits) and 0xff).toByte()) }
            }
            return if (out.isEmpty()) null else out.toByteArray()
        }

        fun parse(text: String): Totp? {
            val s = text.trim()
            if (s.isEmpty() || s.startsWith("steam:", true)) return null
            var secret = s; var digits = 6; var period = 30; var algo = "HmacSHA1"
            if (s.startsWith("otpauth:", true)) {
                try {
                    val q = URI(s).rawQuery ?: return null
                    val m = HashMap<String, String>()
                    q.split("&").forEach { p -> val i = p.indexOf('='); if (i > 0) m[p.substring(0, i).lowercase()] = URLDecoder.decode(p.substring(i + 1), "UTF-8") }
                    secret = m["secret"] ?: return null
                    digits = (m["digits"]?.toIntOrNull() ?: 6).coerceIn(4, 10)
                    period = (m["period"]?.toIntOrNull() ?: 30).coerceAtLeast(1)
                    algo = when ((m["algorithm"] ?: "SHA1").uppercase()) { "SHA256" -> "HmacSHA256"; "SHA512" -> "HmacSHA512"; else -> "HmacSHA1" }
                } catch (e: Exception) { return null }
            }
            val k = b32(secret) ?: return null
            return Totp(k, digits, period, algo)
        }
    }
}
