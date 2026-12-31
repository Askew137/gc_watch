package com.askew137.gcwatch.core.communication

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import timber.log.Timber

/**
 * A map renamed on one side is renamed on the other one too. The file name is all that says which copies belong
 * together: with different names the next transfer would store the same map on the watch a second time.
 *
 * Sent as a data item, not as a message: it waits for the other side when that is not connected just now. The
 * receiver deletes it once handled.
 */
object MapRenameSync {
    /** Followed by the time, so that several renames made while disconnected are repeated in their order. */
    const val PATH = "/map_rename"

    data class Rename(val oldName: String, val newName: String)

    fun encode(rename: Rename): ByteArray = MapTransferProtocol.encode(rename.oldName, rename.newName)

    /** Null unless both are plain map names: they come from outside and end up in file paths. */
    fun decode(payload: ByteArray): Rename? {
        val names = String(payload, Charsets.UTF_8).split('|')
        return if (names.size == 2 && names.all { MapTransferProtocol.isSafeMapName(it) }) Rename(names[0], names[1]) else null
    }

    /** Tells the other side that [oldName] is called [newName] from now on. */
    fun announce(context: Context, oldName: String, newName: String) {
        if (oldName == newName) return
        val item = PutDataRequest.create("$PATH/${System.currentTimeMillis()}")
            .setData(encode(Rename(oldName, newName)))
            .setUrgent()
        Wearable.getDataClient(context).putDataItem(item)
            .addOnFailureListener { Timber.w(it, "MapRenameSync: could not announce %s -> %s", oldName, newName) }
    }

    /** Passes the renames made on the other side to [apply], oldest first. For `onDataChanged` of a listener service. */
    fun receive(context: Context, events: DataEventBuffer, apply: (Rename) -> Unit) {
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path.orEmpty().startsWith("$PATH/") }
            .map { it.dataItem.uri to it.dataItem.data }
        if (items.isEmpty()) return
        // The events come back to the side that wrote them as well.
        val here = try {
            Tasks.await(Wearable.getNodeClient(context).localNode).id
        } catch (e: Exception) {
            Timber.w(e, "MapRenameSync: Google Play services do not answer")
            return
        }
        items.filter { (uri, _) -> uri.host != here }
            .sortedBy { (uri, _) -> uri.lastPathSegment?.toLongOrNull() ?: 0L }
            .forEach { (uri, data) ->
                val rename = data?.let { decode(it) }
                if (rename != null) apply(rename) else Timber.w("MapRenameSync: malformed rename")
                Wearable.getDataClient(context).deleteDataItems(uri)
            }
    }
}
