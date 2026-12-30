package com.askew137.gcwatch.mobile.update

import android.content.Context
import com.askew137.gcwatch.core.communication.MessagePaths
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * Asks the watch which version of the app it runs, so a mismatch with the phone can be shown
 * (a changed message format would otherwise just make things silently stop working).
 */
object WatchVersion {

    sealed interface State {
        /** Not asked yet, or no watch is connected. */
        data object Unknown : State
        /** A watch is connected but did not answer (e.g. an older app without this feature). */
        data object NoAnswer : State
        data class Known(val code: Long, val name: String, val deviceName: String = "") : State
    }

    private val _state = MutableStateFlow<State>(State.Unknown)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _deviceName = MutableStateFlow<String?>(null)
    /**
     * Name the watch reports itself (Wear OS 5 on some watches hands the phone a mangled node name),
     * kept across refreshes so the card does not flicker back to the node name.
     */
    val deviceName: StateFlow<String?> = _deviceName.asStateFlow()

    private val answers = MutableSharedFlow<State.Known>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Called by MobileMessageService with the watch's `"<code>|<name>[|<device name>]"` answer. */
    fun onResult(payload: ByteArray) {
        val parts = String(payload, Charsets.UTF_8).split('|', limit = 3)
        val code = parts.getOrNull(0)?.toLongOrNull() ?: return
        val known = State.Known(code, parts.getOrElse(1) { "?" }, parts.getOrElse(2) { "" })
        known.deviceName.takeIf { it.isNotBlank() }?.let { _deviceName.value = it }
        // Also applies to a late answer after refresh() already gave up waiting.
        _state.value = known
        answers.tryEmit(known)
    }

    /**
     * Asks the watch [nodeId] and waits for the answer; null when none came in [timeoutMs]. The message also
     * starts the app on the watch if it is not running.
     */
    suspend fun ask(context: Context, nodeId: String, timeoutMs: Long): State.Known? = coroutineScope {
        val answer = async(start = CoroutineStart.UNDISPATCHED) { withTimeoutOrNull(timeoutMs) { answers.first() } }
        Wearable.getMessageClient(context).sendMessage(nodeId, MessagePaths.VERSION_REQUEST, ByteArray(0)).await()
        answer.await()
    }

    suspend fun refresh(context: Context) {
        try {
            val node = Wearable.getNodeClient(context).connectedNodes.await().firstOrNull()
            if (node == null) {
                _state.value = State.Unknown
                return
            }
            _state.value = State.Unknown
            // Generous: a cold start of the watch app over Bluetooth can take a few seconds.
            if (ask(context, node.id, 15_000) == null && _state.value !is State.Known) {
                _state.value = State.NoAnswer
            }
        } catch (e: Exception) {
            Timber.w(e, "Could not ask the watch for its version")
            _state.value = State.Unknown
        }
    }
}
