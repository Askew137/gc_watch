package com.askew137.gcwatch.wear.navigation

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.askew137.gcwatch.core.communication.ApkInstaller
import com.askew137.gcwatch.wear.R
import com.askew137.gcwatch.wear.WearApplication
import com.askew137.gcwatch.wear.ui.WearMainActivity
import timber.log.Timber
import java.io.File

/** The watch APK the phone sent: checked, kept until it is installed, and announced to the wearer. */
object UpdateInbox {
    const val ACTION_SHOW = "com.askew137.gcwatch.wear.SHOW_UPDATE"
    private const val CHANNEL_ID = "app_update"
    private const val NOTIFICATION_ID = 1138

    private fun dir(context: Context) = File(context.filesDir, "updates").apply { mkdirs() }
    private fun ready(context: Context) = File(dir(context), "wear.apk")

    /** Where a transfer writes; then call [accept]. */
    fun incoming(context: Context) = File(dir(context), "incoming.apk")

    /** Null when the phone may go on (stored, or this version already runs here), otherwise why it was refused. */
    fun accept(context: Context, apk: File): String? {
        val problem = ApkInstaller.verifyUpdate(context, apk)
        if (problem != null) {
            apk.delete()
            Timber.i("UpdateInbox: APK not used: %s", problem)
            return problem.takeUnless { it.startsWith("not newer") }
        }
        val ready = ready(context)
        ready.delete()
        if (!apk.renameTo(ready)) return "could not store the file"
        val app = context.applicationContext as WearApplication
        app.updatePostponed.value = false
        app.pendingUpdate.value = ready
        announce(context)
        return null
    }

    /** At app start: an APK that is waiting (the process may have been restarted since), or null. */
    fun restore(context: Context): File? {
        val dir = File(context.filesDir, "updates")
        if (!dir.exists()) return null
        val ready = ready(context)
        if (ready.exists() && ApkInstaller.verifyUpdate(context, ready) == null) return ready
        // Installed meanwhile: nothing left to offer.
        dir.deleteRecursively()
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        return null
    }

    /** The app is usually closed when the APK arrives; without this nothing on the watch would tell. */
    private fun announce(context: Context) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.update_title), NotificationManager.IMPORTANCE_HIGH)
            )
            val open = PendingIntent.getActivity(
                context, 3,
                Intent(context, WearMainActivity::class.java).setAction(ACTION_SHOW)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            nm.notify(
                NOTIFICATION_ID,
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_ongoing)
                    .setContentTitle(context.getString(R.string.update_title))
                    .setContentText(context.getString(R.string.update_notif_text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build(),
            )
        } catch (e: Exception) {
            Timber.w(e, "UpdateInbox: could not post the notification")
        }
    }
}
