package app.flump.klickdock

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Locks the Private folder's saved links on the device.
 * The key is made and kept by Android's Keystore (secure hardware where the phone has it) and never leaves it, so the saved text
 * is useless if the app's files are copied off the phone. The fingerprint, face or PIN still decides who gets in.
 * The key doesn't need a fresh unlock each time, so removing the screen lock can't make the links unreadable.
 */
object PrivBox {
    private const val ALIAS = "kd_priv_box"
    private const val TAG = "k1."

    private fun key(create: Boolean): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null)
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build())
        return g.generateKey()
    }

    /** The text locked, as "k1.iv.data". An empty answer means it couldn't be done and the caller keeps the plain text. */
    fun seal(plain: String): String {
        return try {
            val k = key(true) ?: return ""
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, k)
            val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            TAG + Base64.encodeToString(c.iv, Base64.NO_WRAP) + "." + Base64.encodeToString(ct, Base64.NO_WRAP)
        } catch (e: Exception) { "" }
    }

    /** The text unlocked again. An empty answer means this phone's key can't open it (restored from a cloud backup, say). */
    fun open(blob: String): String {
        return try {
            if (!blob.startsWith(TAG)) return ""
            val p = blob.removePrefix(TAG).split(".")
            if (p.size != 2) return ""
            val k = key(false) ?: return ""
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)))
            String(c.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) { "" }
    }

    fun drop() { try { val ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null); ks.deleteEntry(ALIAS) } catch (e: Exception) { } }
}
