package app.flump.klickdepot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.os.Build

/** After an update installs, Android closes the app, so offer a way to open it again. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            // works when Android allows it, otherwise the notification below is the way back in
            ctx.startActivity(open)
        } catch (e: Exception) {
            // blocked in the background
        }
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (!nm.areNotificationsEnabled()) return
            val channel = "updated"
            val pi = PendingIntent.getActivity(ctx, 4242, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val b = if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(NotificationChannel(channel, "App updates", NotificationManager.IMPORTANCE_HIGH))
                Notification.Builder(ctx, channel)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(ctx).setPriority(Notification.PRIORITY_HIGH)
            }
            // the one-colour (white) version of the app icon, as Android wants for the status bar
            b.setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle("KlickDepot was updated")
                .setContentText("Tap to open it again")
                .setContentIntent(pi)
                .setAutoCancel(true)
            appIcon(ctx)?.let { b.setLargeIcon(it) }
            nm.notify(4242, b.build())
        } catch (e: Exception) {
            // no notification, nothing else to do
        }
    }

    /** The app icon as a picture for the notification, with rounded corners like the launcher. */
    private fun appIcon(ctx: Context): Bitmap? = try {
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val clip = Path()
        clip.addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * 0.22f, size * 0.22f, Path.Direction.CW)
        c.clipPath(clip)
        val d = ctx.packageManager.getApplicationIcon(ctx.packageName)
        d.setBounds(0, 0, size, size)
        d.draw(c)
        bmp
    } catch (e: Exception) {
        null
    }
}
