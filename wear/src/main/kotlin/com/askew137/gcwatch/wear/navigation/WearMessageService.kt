package com.askew137.gcwatch.wear.navigation

import com.askew137.gcwatch.core.communication.MapRenameSync
import com.askew137.gcwatch.core.communication.MapTransferProtocol
import com.askew137.gcwatch.core.communication.MessagePaths
import com.askew137.gcwatch.wear.WearApplication
import com.askew137.gcwatch.wear.config.ConfigRepository
import com.askew137.gcwatch.wear.map.WatchMaps
import android.os.PowerManager
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import timber.log.Timber

/**
 * Wearable listener service that dispatches incoming messages to the appropriate repository.
 *
 * Message routing:
 * - [MessagePaths.SET_TARGET]   -> [NavigationRepository.onSetTarget]
 * - [MessagePaths.ROUTE_RESULT] -> [NavigationRepository.onRouteResult]
 * - [MessagePaths.CONFIG_SYNC]  -> [ConfigRepository.onRemoteSync]
 * - channel `/map_transfer/<name>.map` -> stored in `filesDir/maps/`
 */
class WearMessageService : WearableListenerService() {

    // Shared with the UI via WearApplication (see there for why this must be one instance).
    private val navigationRepo: NavigationRepository
        get() = (applicationContext as WearApplication).navigationRepository
    private val configRepo: ConfigRepository
        get() = (applicationContext as WearApplication).configRepository

    private val mapReceiver by lazy { MapReceiver(applicationContext) }

    override fun onMessageReceived(event: MessageEvent) {
        Timber.d("WearMessageService: received message on path=%s size=%d", event.path, event.data.size)
        when (event.path) {
            MessagePaths.SET_TARGET -> {
                navigationRepo.onSetTarget(event.data)
                buzz() // the app may be closed: let the wearer feel that the target arrived
            }
            MessagePaths.ROUTE_RESULT -> navigationRepo.onRouteResult(event.data)
            MessagePaths.CONFIG_SYNC -> configRepo.onRemoteSync(event.data)
            MessagePaths.VERSION_REQUEST -> answerVersion(event.sourceNodeId)
            MapTransferProtocol.RESUME_QUERY -> mapReceiver.answerResumeQuery(event.data, event.sourceNodeId)
            MapTransferProtocol.HTTP_OFFER -> mapReceiver.downloadHttp(event.data, event.sourceNodeId)
            MessagePaths.UPDATE_HTTP_OFFER -> mapReceiver.downloadUpdate(event.data, event.sourceNodeId)
            else -> Timber.d("WearMessageService: unhandled path %s", event.path)
        }
    }

    /** A map was renamed on the phone. */
    override fun onDataChanged(events: DataEventBuffer) =
        MapRenameSync.receive(this, events) { WatchMaps.rename(this, it.oldName, it.newName) }

    private fun buzz() {
        try {
            val vibrator = getSystemService(android.os.Vibrator::class.java) ?: return
            vibrator.vibrate(android.os.VibrationEffect.createOneShot(150, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
            Timber.w(e, "WearMessageService: could not vibrate")
        }
    }

    /** Tells the phone which version runs here, so it can warn about a mismatch. */
    private fun answerVersion(nodeId: String) {
        try {
            val info = packageManager.getPackageInfo(packageName, 0)
            // The name the user gave the watch (Settings > About), else the model.
            val deviceName = (android.provider.Settings.Global.getString(contentResolver, "device_name")
                ?: android.os.Build.MODEL).replace('|', ' ')
            val payload = "${info.longVersionCode}|${info.versionName}|$deviceName".toByteArray(Charsets.UTF_8)
            Tasks.await(Wearable.getMessageClient(this).sendMessage(nodeId, MessagePaths.VERSION_RESULT, payload))
        } catch (e: Exception) {
            Timber.e(e, "WearMessageService: could not answer the version request")
        }
    }

    /** Receives a Mapsforge `.map` file streamed from the phone's MapTransferService. */
    override fun onChannelOpened(channel: ChannelClient.Channel) {
        val path = channel.path
        if (path == MessagePaths.CHANNEL_UPDATE_WEAR_APK) {
            receiveUpdate(channel)
            return
        }
        if (path.startsWith(MapTransferProtocol.CHANNEL_PREFIX)) {
            mapReceiver.receive(channel)
            return
        }
        Timber.d("WearMessageService: ignoring channel %s", path)
    }

    /** The slow way for the new watch APK, used when Wi-Fi did not work. */
    private fun receiveUpdate(channel: ChannelClient.Channel) {
        val client = Wearable.getChannelClient(this)
        val apk = UpdateInbox.incoming(this)
        // Minutes over Bluetooth: without this the watch falls asleep in the middle.
        val wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gcwatch:update-receive")
            .apply { acquire(30 * 60 * 1000L) }
        try {
            Timber.i("WearMessageService: receiving update APK")
            val input = Tasks.await(client.getInputStream(channel))
            var total = 0L
            input.use { src ->
                apk.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    var n: Int
                    while (src.read(buf).also { n = it } != -1) {
                        total += n
                        if (total > MAX_UPDATE_BYTES) throw IllegalStateException("update too large")
                        out.write(buf, 0, n)
                    }
                }
            }
            val refused = UpdateInbox.accept(this, apk)
            Tasks.await(
                Wearable.getMessageClient(this).sendMessage(
                    channel.nodeId,
                    if (refused == null) MessagePaths.UPDATE_WEAR_RECEIVED else MessagePaths.UPDATE_WEAR_REJECTED,
                    refused.orEmpty().toByteArray(Charsets.UTF_8),
                )
            )
        } catch (e: Exception) {
            Timber.e(e, "WearMessageService: update transfer failed")
            apk.delete()
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
            runCatching { Tasks.await(client.close(channel)) }
        }
    }

    private companion object {
        const val MAX_UPDATE_BYTES = 100L * 1024 * 1024
    }
}
