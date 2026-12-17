package app.flump.klickdock

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * Lives in its own process, so it outlasts the app's main process. "Reset everything" starts it, closes the app, and this opens the app again.
 * Starting it while the app is still on screen is what lets Android allow the new start.
 */
class RelaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val next = intent.getParcelableExtra<Intent>("next")
        Handler(Looper.getMainLooper()).postDelayed({
            try { if (next != null) startActivity(next) } catch (e: Exception) { }
            finish()
            Handler(Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 600)
        }, 700)   // long enough for the main process to be gone first
    }
}
