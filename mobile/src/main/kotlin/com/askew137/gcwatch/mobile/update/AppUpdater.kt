package com.askew137.gcwatch.mobile.update

import android.content.Context
import com.askew137.gcwatch.core.communication.ApkInstaller
import com.askew137.gcwatch.core.communication.MessagePaths
import androidx.annotation.StringRes
import com.askew137.gcwatch.mobile.R
import com.askew137.gcwatch.mobile.maps.LanAddress
import com.askew137.gcwatch.mobile.maps.MapHttpServer
import com.askew137.gcwatch.mobile.ui.MobileApplication
import android.os.SystemClock
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * One-button update of phone AND watch from a GitHub release:
 *
 *  1. download both APKs,
 *  2. send the watch APK to the watch (it asks the user to install it there),
 *  3. hand the phone APK to the system installer (the user confirms).
 *
 * The watch goes first: installing the phone app restarts it and would cut the transfer.
 * Android only accepts an update signed with the same key, so a tampered APK is rejected by
 * the installer on both devices.
 */
object AppUpdater {

    sealed interface State {
        data object Idle : State
        /** [percent] < 0: unknown. */
        data class Working(val step: String, val percent: Int = -1) : State
        /** Phone installer dialog is open; the app restarts after the user confirms. */
        data object AwaitingConfirmation : State
        /** Watch-only update: the watch now asks the user to install. */
        data object AwaitingWatchConfirmation : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Application context used to resolve the (localized) texts of states and errors. */
    @Volatile
    private var appContext: Context? = null

    private fun text(@StringRes id: Int, vararg args: Any): String =
        appContext?.getString(id, *args) ?: ""

    /** Completed by the watch: null = it has the APK (or needs none), otherwise why it refused it. */
    @Volatile
    private var watchAnswer: CompletableDeferred<String?>? = null

    @Volatile
    private var job: Job? = null

    /** Reasons why the watch could not download over Wi-Fi, one per offer. */
    @Volatile
    private var lanFailures: Channel<String>? = null

    fun onWatchLanFailed(reason: String) {
        lanFailures?.trySend(reason)
    }

    /** The watch gets this long without a single byte moving before the transfer is given up. */
    private const val STALL_MS = 30_000L

    /** A closed watch app has to start first (over Bluetooth, on a slow watch). */
    private const val WAKE_MS = 25_000L

    /** Longer than the watch itself tries (MapReceiver: up to 25 s for its Wi-Fi, then three connections). */
    private const val CONTACT_MS = 60_000L

    /** The first offer often only wakes the watch's Wi-Fi up. */
    private const val OFFERS = 3

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Stops a running update (download or transfer to the watch). */
    fun cancel() {
        job?.cancel()
        job = null
        if (_state.value is State.Working) _state.value = State.Idle
    }

    fun reset() {
        if (_state.value !is State.Working) _state.value = State.Idle
    }

    fun fail(message: String) {
        _state.value = State.Failed(message)
    }

    /** The watch confirmed that it received and stored the APK. */
    fun onWatchAck() {
        watchAnswer?.complete(null)
    }

    /** The watch has the APK but will not use it. */
    fun onWatchRejected(reason: String) {
        watchAnswer?.complete(reason)
    }

    fun start(app: MobileApplication, info: UpdateInfo) {
        appContext = app.applicationContext
        if (_state.value is State.Working) return
        val mobileUrl = info.mobileApkUrl
        val wearUrl = info.wearApkUrl
        if (mobileUrl == null || wearUrl == null) {
            _state.value = State.Failed(text(R.string.update_err_no_apks))
            return
        }
        launch(app, mobileUrl, wearUrl)
    }

    /**
     * Brings phone and watch to the same version: updates only the side that is behind, using
     * the release [info] of the newer version.
     */
    fun catchUp(app: MobileApplication, info: UpdateInfo, updateWatch: Boolean, updatePhone: Boolean) {
        appContext = app.applicationContext
        if (_state.value is State.Working) return
        val mobileUrl = if (updatePhone) info.mobileApkUrl else null
        val wearUrl = if (updateWatch) info.wearApkUrl else null
        if ((updatePhone && mobileUrl == null) || (updateWatch && wearUrl == null) || (mobileUrl == null && wearUrl == null)) {
            _state.value = State.Failed(text(R.string.update_err_no_apks))
            return
        }
        launch(app, mobileUrl, wearUrl)
    }

    private fun launch(app: MobileApplication, mobileUrl: String?, wearUrl: String?) {
        _state.value = State.Working(text(R.string.step_starting))
        UpdateService.start(app)
        job = app.appScope.launch {
            try {
                run(app, mobileUrl, wearUrl)
            } catch (e: TimeoutCancellationException) {
                // Also a CancellationException, but nobody cancelled: it used to leave "Waiting…" on the screen for good.
                _state.value = State.Failed(friendly(e))
            } catch (e: CancellationException) {
                throw e // cancel() already reset the state
            } catch (e: Exception) {
                Timber.e(e, "Update failed")
                _state.value = State.Failed(friendly(e))
            }
        }
    }

    /** A null URL skips that side. The watch goes first (installing the phone app restarts it). */
    private suspend fun run(app: Context, mobileUrl: String?, wearUrl: String?) {
        val dir = File(app.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val mobile = File(dir, "mobile.apk")
        val wear = File(dir, "wear.apk")

        if (mobileUrl != null) download(mobileUrl, mobile, text(R.string.step_download_phone))
        if (wearUrl != null) download(wearUrl, wear, text(R.string.step_download_watch))

        if (mobileUrl != null) {
            ApkInstaller.verifyUpdate(app, mobile)?.let { error(text(R.string.update_err_phone_rejected, it)) }
        }
        var watchProblem: String? = null
        if (wearUrl != null) {
            val wearInfo = app.packageManager.getPackageArchiveInfo(wear.absolutePath, 0)
            if (wearInfo?.packageName != app.packageName) error(text(R.string.update_err_wrong_package))
            try {
                sendToWatch(app, wear, wearInfo.longVersionCode)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive() // really cancelled (a timeout is not)
                Timber.w(e, "The watch did not get the update")
                // The phone need not stay behind as well; afterwards the home screen offers to align the versions.
                if (mobileUrl == null) throw e
                watchProblem = friendly(e)
            }
        }

        if (mobileUrl != null) {
            _state.value = watchProblem?.let { State.Failed(text(R.string.update_err_watch_only, it)) } ?: State.AwaitingConfirmation
            ApkInstaller.install(app, mobile)
        } else {
            _state.value = State.AwaitingWatchConfirmation
        }
    }

    private fun download(url: String, target: File, step: String) {
        _state.value = State.Working(step, 0)
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error(text(R.string.update_err_http, response.code))
            val body = response.body ?: error(text(R.string.update_err_empty))
            val total = body.contentLength()
            var written = 0L
            var lastPercent = -1
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n == -1) break
                        output.write(buffer, 0, n)
                        written += n
                        val percent = if (total > 0) (written * 100 / total).toInt() else -1
                        if (percent != lastPercent) {
                            lastPercent = percent
                            _state.value = State.Working(step, percent)
                        }
                    }
                }
            }
            if (total > 0 && written != total) error(text(R.string.update_err_incomplete))
        }
    }

    /** Turns Data Layer / timeout exceptions into something a user can act on. */
    private fun friendly(e: Exception): String {
        val m = e.message ?: e.javaClass.simpleName
        return when {
            "Channel closed" in m || e is IOException ->
                text(R.string.update_err_interrupted, m)
            e is TimeoutCancellationException ->
                text(R.string.update_err_timeout)
            else -> m
        }
    }

    /** Why Wi-Fi did not work (shown while the slow Bluetooth path runs, and if that fails too). */
    @Volatile private var lanWhyNot: String? = null

    private fun channelStepText(): String =
        lanWhyNot?.let { text(R.string.step_sending_watch_why, it) } ?: text(R.string.step_sending_watch_bt)

    /** Returns once the watch has the APK (or already runs [versionCode] or newer); throws otherwise. */
    private suspend fun sendToWatch(context: Context, apk: File, versionCode: Long) {
        val node = Wearable.getNodeClient(context).connectedNodes.await().firstOrNull()
            ?: error(text(R.string.update_err_not_connected))

        // First only wake the watch app up, as sending a map does; the offer used to run out of time meanwhile.
        _state.value = State.Working(text(R.string.step_waking_watch))
        val running = WatchVersion.ask(context, node.id, WAKE_MS)
        if (running != null && running.code >= versionCode) return

        val answer = CompletableDeferred<String?>().also { watchAnswer = it }
        try {
            if (viaLan(context, apk, node.id, answer)) return
            try {
                viaChannel(context, apk, node.id, answer)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                throw IllegalStateException(friendly(e) + lanWhyNot?.let { "\n" + text(R.string.update_err_wifi_reason, it) }.orEmpty(), e)
            }
        } finally {
            watchAnswer = null
        }
    }

    /** The watch's answer; a refusal is final, no other way of sending would help. */
    private fun checkAnswer(refused: String?) {
        if (refused != null) error(text(R.string.update_err_rejected, refused))
    }

    /**
     * Fast path: the phone serves the APK on its Wi-Fi address and the watch downloads it directly (the
     * Data Layer channel moves only a few KB/s). Returns true when the watch confirmed the file; false when
     * it could not get it this way, so the caller falls back to the channel.
     */
    private suspend fun viaLan(context: Context, apk: File, nodeId: String, answer: CompletableDeferred<String?>): Boolean {
        lanWhyNot = null
        val (host, port) = LanAddress.endpoint(context) ?: run {
            lanWhyNot = text(R.string.why_no_lan_address)
            return false
        }
        val failures = Channel<String>(Channel.UNLIMITED).also { lanFailures = it }
        val token = LanAddress.token()
        // One server for all offers: the watch may still get to an earlier one late.
        val server = MapHttpServer(apk, token)
        try {
            val offer = "${apk.length()}|http://$host:${server.start(port)}/$token/wear.apk".toByteArray(Charsets.UTF_8)
            for (attempt in 1..OFFERS) {
                val step = if (attempt == 1) text(R.string.step_sending_watch_wifi) else text(R.string.step_sending_watch_wifi_again, attempt)
                _state.value = State.Working(step, 0)
                if (attempt > 1) delay(2_000)
                while (failures.tryReceive().isSuccess) Unit // about the previous offer
                server.resetProgress()
                Wearable.getMessageClient(context).sendMessage(nodeId, MessagePaths.UPDATE_HTTP_OFFER, offer).await()
                val why = awaitDownload(server, apk.length().coerceAtLeast(1), step, answer, failures) ?: return true
                Timber.i("Update over Wi-Fi, offer %d: %s", attempt, why)
                lanWhyNot = why
                if (!server.contacted && why == text(R.string.why_watch_no_connect)) break // not a word from the watch
            }
            return false
        } finally {
            server.stop()
            lanFailures = null
        }
    }

    /** Follows one offer. Null when the watch confirmed the APK, otherwise why the offer came to nothing. */
    private suspend fun awaitDownload(
        server: MapHttpServer, total: Long, step: String, answer: CompletableDeferred<String?>, failures: Channel<String>,
    ): String? {
        val began = SystemClock.elapsedRealtime()
        while (true) {
            if (answer.isCompleted) {
                checkAnswer(answer.await())
                return null
            }
            failures.tryReceive().getOrNull()?.let { return it }
            if (!server.contacted) {
                if (SystemClock.elapsedRealtime() - began > CONTACT_MS) return text(R.string.why_watch_no_connect)
            } else if (System.nanoTime() / 1_000_000 - server.lastActivityMs.get() > STALL_MS) {
                return if (server.servedUpTo.get() < total) text(R.string.update_err_stall_wifi, (STALL_MS / 1000).toInt())
                else text(R.string.update_err_confirm_timeout)
            }
            _state.value = State.Working(step, (server.servedUpTo.get() * 100 / total).toInt().coerceIn(0, 100))
            delay(500)
        }
    }

    /** Slow path: through the Data Layer channel (Bluetooth). */
    private suspend fun viaChannel(context: Context, apk: File, nodeId: String, answer: CompletableDeferred<String?>) {
        _state.value = State.Working(channelStepText(), 0)
        val channelClient = Wearable.getChannelClient(context)
        val channel = withTimeout(20_000) {
            channelClient.openChannel(nodeId, MessagePaths.CHANNEL_UPDATE_WEAR_APK).await()
        }
        val total = apk.length().coerceAtLeast(1)
        val lastProgress = AtomicLong(System.currentTimeMillis())
        val stalled = AtomicBoolean(false)
        val finished = AtomicBoolean(false)
        try {
            coroutineScope {
                // A blocked write cannot be interrupted, only ended by closing the channel: the
                // watchdog does that when no data moves for STALL_MS or when the update is cancelled.
                val watchdog = launch {
                    try {
                        while (isActive) {
                            delay(2_000)
                            if (System.currentTimeMillis() - lastProgress.get() > STALL_MS) {
                                stalled.set(true)
                                break
                            }
                        }
                    } finally {
                        if (!finished.get()) withContext(NonCancellable) {
                            runCatching { withTimeout(2_000) { channelClient.close(channel).await() } }
                        }
                    }
                }
                try {
                    withContext(Dispatchers.IO) {
                        channelClient.getOutputStream(channel).await().use { out ->
                            apk.inputStream().use { input ->
                                val buffer = ByteArray(16 * 1024)
                                var written = 0L
                                var lastPercent = -1
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n == -1) break
                                    out.write(buffer, 0, n)
                                    written += n
                                    lastProgress.set(System.currentTimeMillis())
                                    val percent = (written * 100 / total).toInt()
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        _state.value = State.Working(channelStepText(), percent)
                                    }
                                }
                            }
                        }
                    }
                    finished.set(true)
                    // The watch answers once the file is stored; only then is it safe to close.
                    _state.value = State.Working(text(R.string.step_waiting_confirm))
                    checkAnswer(withTimeout(60_000) { answer.await() })
                } catch (e: IOException) {
                    if (stalled.get()) {
                        error(text(R.string.update_err_stall, (STALL_MS / 1000).toInt()))
                    }
                    throw e
                } finally {
                    finished.set(true)
                    watchdog.cancel()
                }
            }
        } finally {
            runCatching { withContext(NonCancellable) { withTimeout(2_000) { channelClient.close(channel).await() } } }
        }
    }
}
