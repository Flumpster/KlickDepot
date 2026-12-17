package app.flump.klickdock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * "Reset everything" in Settings. Android can wipe an app's data itself but then simply closes it, so the app does it in two steps instead:
 * it leaves a small marker file and starts itself again, and the fresh start wipes everything before anything is loaded.
 */
object Reset {
    private fun flag(ctx: Context) = File(ctx.dataDir, "reset.flag")

    /** Step 1: mark the reset and start the app again a moment after this process ends. */
    fun begin(act: MainActivity): Boolean {
        return try {
            flag(act).writeText("1")
            val launch = act.packageManager.getLaunchIntentForPackage(act.packageName) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val pi = PendingIntent.getActivity(act, 7001, launch, PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            (act.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + 600, pi)
            act.finishAffinity()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 350)
            true
        } catch (e: Exception) { false }
    }

    /** Step 2: first thing at start-up, before any page or setting is read. Everything the app saved goes, so it opens like a fresh install. */
    fun finishIfPending(ctx: Context) {
        val f = flag(ctx)
        if (!f.exists()) return
        try {
            ctx.dataDir.listFiles()?.forEach { if (it.name != "lib" && it != f) it.deleteRecursively() }
            try { java.security.KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }.deleteEntry("kd_vault_quick") } catch (e: Exception) { }
        } finally { f.delete() }
    }
}
