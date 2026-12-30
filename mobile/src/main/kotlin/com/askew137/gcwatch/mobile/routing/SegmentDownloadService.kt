package com.askew137.gcwatch.mobile.routing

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
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Downloads routing data tiles (`E10_N50.rd5`, ~100 MB each) from brouter.de one after another as a
 * foreground service, so the queue goes on with the app closed. Each is written to `<name>.rd5.part`
 * and renamed when complete, which also replaces an older version.
 */
class SegmentDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.notif_seg_channel), NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }

    private val lock = Any()
    private val queue = DownloadQueue()
    private var running = false
    private var lastStartId = 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val tiles = intent?.getStringArrayExtra(EXTRA_TILES).orEmpty().filter(SegmentRepository::isValidTile)
        val allowMetered = intent?.getBooleanExtra(EXTRA_ALLOW_METERED, false) == true
        synchronized(lock) {
            lastStartId = startId
            // Every startForegroundService() must be answered, also while already downloading.
            startForeground(NOTIF_ID, notification(queue.current ?: tiles.firstOrNull().orEmpty(), -1))
            if (!running) SegmentRepository.setDownloadError(null)
            tiles.forEach { queue.add(it, allowMetered) }
            SegmentRepository.setQueued(queue.waiting)
            if (!running) {
                running = true
                scope.launch { drain() }
            }
        }
        return START_NOT_STICKY
    }

    private fun drain() {
        while (true) {
            val item = synchronized(lock) {
                val next = queue.next()
                SegmentRepository.setQueued(queue.waiting)
                SegmentRepository.setDownload(next?.let { SegmentRepository.DownloadState(it.tile, 0, -1) })
                if (next == null) {
                    running = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(lastStartId)
                }
                next
            } ?: return
            notify(notification(item.tile, -1))
            if (!download(item)) synchronized(lock) { queue.clear() }
        }
    }

    /** True when the tile is stored. */
    private fun download(item: DownloadQueue.Item): Boolean {
        val tile = item.tile
        val target = SegmentRepository.file(this, tile)
        val part = File(target.parentFile, "${target.name}.part")
        return try {
            // Wi-Fi may have gone while the tile was waiting.
            if (!item.allowMetered && isMeteredConnection(this)) error(getString(R.string.seg_err_metered))
            val client = OkHttpClient.Builder()
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
            client.newCall(Request.Builder().url(SegmentRepository.url(tile)).build()).execute().use { response ->
                if (!response.isSuccessful) error(getString(R.string.seg_err_http, response.code))
                val body = response.body ?: error(getString(R.string.seg_err_empty))
                val total = body.contentLength()
                if (total > 0 && target.parentFile!!.usableSpace < total + FREE_SPACE_MARGIN) {
                    error(getString(R.string.seg_err_space, (total / 1_000_000).toInt()))
                }

                var written = 0L
                var lastUiUpdate = 0L
                var lastPercent = -2
                body.byteStream().use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            written += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate > 250) {
                                lastUiUpdate = now
                                SegmentRepository.setDownload(SegmentRepository.DownloadState(tile, written, total))
                                val percent = if (total > 0) (written * 100 / total).toInt() else -1
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    notify(notification(tile, percent))
                                }
                            }
                        }
                    }
                }
                if (total > 0 && written != total) error(getString(R.string.seg_err_incomplete, written, total))
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) error(getString(R.string.seg_err_store))
                // The file's time stands for the age of the data, see SegmentRepository.isOutdated.
                response.headers.getDate("Last-Modified")?.let { target.setLastModified(it.time) }
                Timber.i("Routing data %s downloaded (%d bytes)", tile, written)
            }
            SegmentRepository.clearMissingIfInstalled(this)
            true
        } catch (e: Exception) {
            Timber.e(e, "Download of %s failed", tile)
            part.delete()
            SegmentRepository.setDownloadError("$tile: ${e.message ?: e.javaClass.simpleName}")
            false
        }
    }

    private fun notify(n: android.app.Notification) {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, n)
    }

    private fun notification(tile: String, percent: Int) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.notif_seg_title))
            .setContentText(tile)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        SegmentRepository.setQueued(emptyList())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "segment_download"
        private const val NOTIF_ID = 1002
        private const val EXTRA_TILES = "tiles"
        private const val EXTRA_ALLOW_METERED = "allow_metered"
        private const val FREE_SPACE_MARGIN = 100L * 1024 * 1024

        /** Adds [tiles] to the queue, starting the service if needed. */
        fun start(context: Context, tiles: List<String>, allowMetered: Boolean) {
            context.startForegroundService(
                Intent(context, SegmentDownloadService::class.java)
                    .putExtra(EXTRA_TILES, tiles.toTypedArray())
                    .putExtra(EXTRA_ALLOW_METERED, allowMetered)
            )
        }
    }
}
