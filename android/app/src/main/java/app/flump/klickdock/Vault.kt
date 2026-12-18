package app.flump.klickdock

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The password vault's native side. The vault itself (encryption, items, import and export) lives in the library page.
 * This object only holds what the browser needs while the vault is open: the logins, in memory, and nothing else.
 * It also keeps the Keystore key behind "unlock with fingerprint, face or PIN".
 */
object Vault {
    class Login(val id: String, val name: String, val user: String, val pass: String, val hosts: List<String>, val totp: String = "")

    @Volatile var logins: List<Login> = emptyList()
    @Volatile var open = false

    /** Answers to "unlock the vault" asks that went to the page, by id. */
    private val waiters = HashMap<String, (Boolean) -> Unit>()

    fun set(json: String) {
        try {
            val a = JSONArray(json)
            val out = ArrayList<Login>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val hs = ArrayList<String>()
                val h = o.optJSONArray("h")
                if (h != null) for (k in 0 until h.length()) hs.add(h.getString(k))
                out.add(Login(o.optString("id"), o.optString("n"), o.optString("u"), o.optString("p"), hs, o.optString("t")))
            }
            logins = out
            open = true
        } catch (e: Exception) { }
    }

    fun clear() { logins = emptyList(); open = false }

    /** The logins whose saved sites are this host or a parent of it (mail.example.com matches example.com, evil-example.com doesn't). */
    fun match(host: String, mode: String = "base"): List<Login> {
        val h = host.lowercase().removePrefix("www.")
        if (h.isEmpty() || mode == "never") return emptyList()
        return logins.filter { l -> l.hosts.any { x -> h == x || (mode != "host" && h.endsWith(".$x")) } }
    }

    fun wait(id: String, cb: (Boolean) -> Unit) { synchronized(waiters) { waiters[id] = cb } }
    fun result(id: String, ok: Boolean) { val cb = synchronized(waiters) { waiters.remove(id) }; cb?.invoke(ok) }

    // ---- the safety copy, written by the page (ciphertext only) ----
    private fun file(ctx: Context) = File(File(ctx.filesDir, "library").also { it.mkdirs() }, "vault.json")

    fun mirror(ctx: Context, json: String) {
        try {
            val f = file(ctx)
            if (json.isEmpty()) { f.delete(); return }
            val tmp = File(f.parentFile, "vault.tmp")
            tmp.outputStream().use { it.write(json.toByteArray(Charsets.UTF_8)); it.fd.sync() }
            if (!tmp.renameTo(f)) tmp.delete()
        } catch (e: Exception) { }
    }

    fun load(ctx: Context): String = try { file(ctx).takeIf { it.exists() }?.readText(Charsets.UTF_8) ?: "" } catch (e: Exception) { "" }

    fun exists(ctx: Context): Boolean = file(ctx).exists()
    fun quickOn(ctx: Context): Boolean = try { org.json.JSONObject(load(ctx)).optString("quick", "").isNotEmpty() } catch (e: Exception) { false }

    // ---- unlock with the phone's own lock ----
    private const val ALIAS = "kd_vault_quick"

    private fun key(create: Boolean): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null)
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val b = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
        @Suppress("DEPRECATION")
        b.setUserAuthenticationValidityDurationSeconds(20)
        g.init(b.build())
        return g.generateKey()
    }

    /** Locks the vault key with the Keystore key. The phone's lock must have been confirmed a moment ago. Returns text to keep, or null. */
    fun wrap(raw: ByteArray): String? {
        val k = key(true) ?: return null
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, k)
        val ct = c.doFinal(raw)
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + "." + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    fun unwrap(blob: String): ByteArray? {
        val k = key(false) ?: return null
        val p = blob.split(".")
        if (p.size != 2) return null
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)))
        return c.doFinal(Base64.decode(p[1], Base64.NO_WRAP))
    }

    fun dropKey() { try { val ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null); ks.deleteEntry(ALIAS) } catch (e: Exception) { } }

    // ---- a strong password for sign-up forms ----
    fun generate(len: Int = 20): String {
        val sets = listOf("ABCDEFGHJKLMNPQRSTUVWXYZ", "abcdefghijkmnopqrstuvwxyz", "23456789", "!@#$%^&*-_=+?")
        val all = sets.joinToString("")
        val r = SecureRandom()
        val out = ArrayList<Char>()
        sets.forEach { out.add(it[r.nextInt(it.length)]) }
        while (out.size < len) out.add(all[r.nextInt(all.length)])
        out.shuffle(r)
        return out.joinToString("")
    }
}
