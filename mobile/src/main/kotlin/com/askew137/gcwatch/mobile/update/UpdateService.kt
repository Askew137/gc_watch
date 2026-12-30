package com.askew137.gcwatch.mobile.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.askew137.gcwatch.mobile.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Keeps the phone app alive while [AppUpdater] works (it does the job itself): without a foreground service
 * the phone may freeze the app as soon as its screen goes off, and the watch then downloads from nobody.
 */
class UpdateService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notif_update_channel), NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(NOTIF_ID, notification("", -1))
        if (!watching) {
            watching = true
            scope.launch {
                AppUpdater.state.collectLatest { state ->
                    if (state is AppUpdater.State.Working) {
                        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(state.step, state.percent))
                    } else {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(step: String, percent: Int) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.notif_update_channel))
            .setContentText(step)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "app_update"
        private const val NOTIF_ID = 1003

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, UpdateService::class.java))
            } catch (e: Exception) {
                // Not fatal: the update still runs while the app is on the screen.
                Timber.w(e, "UpdateService could not start")
            }
        }
    }
}
