package com.askew137.gcwatch.mobile.wearable

import android.content.Intent
import com.askew137.gcwatch.core.communication.ConfigSerializer
import com.askew137.gcwatch.core.communication.MapRenameSync
import com.askew137.gcwatch.core.communication.MapTransferProtocol
import com.askew137.gcwatch.core.communication.MessagePaths
import com.askew137.gcwatch.mobile.maps.MapFileRepository
import com.askew137.gcwatch.mobile.maps.MapTransferService
import com.askew137.gcwatch.core.communication.RouteRequest
import com.askew137.gcwatch.core.communication.RouteSerializer
import com.askew137.gcwatch.core.model.ComputedRoute
import com.askew137.gcwatch.mobile.routing.BRouterEngine
import com.askew137.gcwatch.mobile.update.AppUpdater
import com.askew137.gcwatch.mobile.update.WatchVersion
import com.askew137.gcwatch.mobile.routing.SegmentRepository
import com.askew137.gcwatch.mobile.ui.MobileApplication
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * [WearableListenerService] running on the phone side.
 *
 * Handles:
 *  - [MessagePaths.CONFIG_SYNC] – decodes [AppConfig] and persists it to SharedPreferences,
 *    then broadcasts [ACTION_CONFIG_UPDATED] so the UI can react without polling.
 */
class MobileMessageService : WearableListenerService() {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onMessageReceived(event: MessageEvent) {
        Timber.d("Message received: path=${event.path} from=${event.sourceNodeId}")
        when (event.path) {
            MessagePaths.ROUTE_REQUEST -> handleRouteRequest(event)
            MessagePaths.UPDATE_WEAR_RECEIVED -> AppUpdater.onWatchAck()
            MessagePaths.UPDATE_WEAR_REJECTED -> AppUpdater.onWatchRejected(String(event.data, Charsets.UTF_8))
            MessagePaths.UPDATE_HTTP_UNREACHABLE -> AppUpdater.onWatchLanFailed(String(event.data, Charsets.UTF_8))
            MessagePaths.VERSION_RESULT -> WatchVersion.onResult(event.data)
            MessagePaths.CONFIG_SYNC   -> handleConfigSync(event)
            MapTransferProtocol.RESUME_ANSWER -> MapTransferService.onResumeAnswer(event.data)
            MapTransferProtocol.STORED -> MapTransferService.onStored(event.data)
            else -> Timber.w("Unhandled message path: ${event.path}")
        }
    }

    /** A map was renamed on the watch. */
    override fun onDataChanged(events: DataEventBuffer) =
        MapRenameSync.receive(this, events) { MapFileRepository.renamedOnWatch(this, it.oldName, it.newName) }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    // ── Route request ────────────────────────────────────────────────────────

    /**
     * The watch asks for a route as soon as it has a target and a GPS fix. Always answers:
     * an empty route tells the watch that none is available, so it stops waiting.
     */
    private fun handleRouteRequest(event: MessageEvent) {
        val app = applicationContext as MobileApplication
        val sourceNode = event.sourceNodeId
        val data = event.data
        app.appScope.launch {
            val route = try {
                val req = RouteRequest.decode(data)
                Timber.d("RouteRequest ${req.fromLat},${req.fromLon} -> ${req.toLat},${req.toLon}")
                when (val result = BRouterEngine.compute(app, req.fromLat, req.fromLon, req.toLat, req.toLon)) {
                    is BRouterEngine.Result.Success -> {
                        SegmentRepository.reportMissing(app, null)
                        result.route
                    }
                    is BRouterEngine.Result.MissingData -> {
                        SegmentRepository.reportMissing(app, result.tile.removeSuffix(".rd5"))
                        NO_ROUTE
                    }
                    is BRouterEngine.Result.Failure -> NO_ROUTE
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to handle ROUTE_REQUEST")
                NO_ROUTE
            }
            try {
                Wearable.getMessageClient(app)
                    .sendMessage(sourceNode, MessagePaths.ROUTE_RESULT, RouteSerializer.encode(route))
                    .await()
                Timber.i("Route sent: ${route.segments.size} segments, ${route.totalDistanceM.toInt()} m")
            } catch (e: Exception) {
                Timber.e(e, "Failed to send ROUTE_RESULT")
            }
        }
    }

    // ── Config sync ──────────────────────────────────────────────────────────

    private fun handleConfigSync(event: MessageEvent) {
        scope.launch {
            try {
                val config = ConfigSerializer.decode(event.data)
                Timber.d("CONFIG_SYNC received: $config")

                // Persist to SharedPreferences for fast access.
                val prefs = applicationContext.getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                prefs.edit().apply {
                    putString(KEY_CONFIG_PROTO, event.data.toHexString())
                    apply()
                }

                // Broadcast so running UI can update without re-launching.
                val broadcast = Intent(ACTION_CONFIG_UPDATED).apply {
                    setPackage(applicationContext.packageName)
                }
                applicationContext.sendBroadcast(broadcast)
                Timber.d("Config persisted and broadcast sent")
            } catch (e: Exception) {
                Timber.e(e, "Failed to handle CONFIG_SYNC")
            }
        }
    }

    companion object {
        private val NO_ROUTE = ComputedRoute(segments = emptyList(), totalDistanceM = 0f)

        const val PREFS_NAME        = "mobile_config_prefs"
        const val KEY_CONFIG_PROTO  = "config_proto_hex"
        const val ACTION_CONFIG_UPDATED = "com.askew137.gcwatch.mobile.CONFIG_UPDATED"

        private fun ByteArray.toHexString() = joinToString("") { "%02x".format(it) }
    }
}
