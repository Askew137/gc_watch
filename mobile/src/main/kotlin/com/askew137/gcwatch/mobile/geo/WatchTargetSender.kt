package com.askew137.gcwatch.mobile.geo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.askew137.gcwatch.core.communication.MessagePaths
import com.askew137.gcwatch.core.communication.WaypointSerializer
import com.askew137.gcwatch.core.model.Waypoint
import com.askew137.gcwatch.mobile.R
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/** Sends a target to every connected watch and says in a toast what happened. */
internal object WatchTargetSender {

    /** @param approximate the coordinates are only the middle of the shared map view: tell the user to check. */
    suspend fun send(context: Context, waypoint: Waypoint, approximate: Boolean = false) {
        try {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            if (nodes.isEmpty()) {
                Timber.w("No connected Wear OS nodes – dropping waypoint")
                toast(context, context.getString(R.string.geo_not_connected))
                return
            }
            val payload = WaypointSerializer.encode(waypoint)
            val client = Wearable.getMessageClient(context)
            nodes.forEach { node ->
                client.sendMessage(node.id, MessagePaths.SET_TARGET, payload).await()
                Timber.i("Sent waypoint ${waypoint.code.ifEmpty { waypoint.label }} to ${node.displayName}")
            }
            val name = waypoint.code.ifEmpty { waypoint.label.ifEmpty { "%.5f, %.5f".format(waypoint.lat, waypoint.lon) } }
            toast(context, context.getString(if (approximate) R.string.geo_sent_approx else R.string.geo_sent, name))
        } catch (e: Exception) {
            Timber.e(e, "Error forwarding waypoint to watch")
            toast(context, context.getString(R.string.geo_failed, e.message ?: e.javaClass.simpleName))
        }
    }

    fun toast(context: Context, text: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }
}
