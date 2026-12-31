package com.askew137.gcwatch.mobile.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.askew137.gcwatch.core.communication.MapNames
import com.askew137.gcwatch.core.communication.MapRenameSync
import com.askew137.gcwatch.core.model.AppConfig
import com.askew137.gcwatch.mobile.R
import com.askew137.gcwatch.mobile.maps.CopyProgress
import com.askew137.gcwatch.mobile.maps.MapFileRepository
import com.askew137.gcwatch.mobile.routing.TileNames
import com.askew137.gcwatch.mobile.maps.MapBounds
import com.askew137.gcwatch.mobile.maps.RemovedMaps
import com.askew137.gcwatch.mobile.maps.MapTransferService
import com.askew137.gcwatch.mobile.routing.SegmentDownloadService
import com.askew137.gcwatch.mobile.routing.SegmentRepository
import com.askew137.gcwatch.mobile.routing.isMeteredConnection
import com.askew137.gcwatch.core.communication.ApkInstaller
import com.askew137.gcwatch.mobile.update.AppUpdater
import com.askew137.gcwatch.mobile.update.UpdateChecker
import com.askew137.gcwatch.mobile.update.UpdateInfo
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.io.File

/**
 * Shared [ViewModel] for the mobile companion app.
 *
 * All mutable state is exposed as [StateFlow] and never modified from the UI.
 */
class MobileViewModel(application: Application) : AndroidViewModel(application) {

    private val app get() = getApplication<MobileApplication>()
    private val configRepo get() = app.configRepository

    // ── Config ────────────────────────────────────────────────────────────────

    val config: StateFlow<AppConfig> = configRepo.config

    fun updateConfig(newConfig: AppConfig) {
        configRepo.updateConfig(newConfig)
    }

    // ── Watch connectivity ────────────────────────────────────────────────────

    private val _connectedNodeName = MutableStateFlow<String?>(null)
    val connectedNodeName: StateFlow<String?> = _connectedNodeName.asStateFlow()

    private val _watchSearching = MutableStateFlow(true)
    /** True until the first node query finished, so the card does not claim "no watch" while still looking. */
    val watchSearching: StateFlow<Boolean> = _watchSearching.asStateFlow()

    // ── Map files ─────────────────────────────────────────────────────────────

    private val _mapFiles = MutableStateFlow<List<File>>(emptyList())
    val mapFiles: StateFlow<List<File>> = _mapFiles.asStateFlow()

    private val _removedMaps = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    /** Maps no longer on the phone (name to routing tiles), see [RemovedMaps]. */
    val removedMaps: StateFlow<Map<String, List<String>>> = _removedMaps.asStateFlow()

    private val _copyProgress = MutableStateFlow<CopyProgress?>(null)
    val copyProgress: StateFlow<CopyProgress?> = _copyProgress.asStateFlow()

    // ── Routing data (BRouter .rd5 tiles) ─────────────────────────────────────

    private val _installedSegments = MutableStateFlow<List<File>>(emptyList())
    val installedSegments: StateFlow<List<File>> = _installedSegments.asStateFlow()

    val segmentDownload = SegmentRepository.download
    val segmentDownloadError = SegmentRepository.downloadError
    val segmentUnavailable = SegmentRepository.unavailable
    val missingSegment = SegmentRepository.missingTile
    val segmentRemoteSizes = SegmentRepository.remoteSizes
    val segmentRemoteDates = SegmentRepository.remoteDates
    val segmentsQueued = SegmentRepository.queued

    private val _meteredDownload = MutableStateFlow<List<String>?>(null)
    /** Non-null while the user has to confirm downloading these tiles over mobile data. */
    val meteredDownload: StateFlow<List<String>?> = _meteredDownload.asStateFlow()

    // ── Update check ──────────────────────────────────────────────────────────

    private val _updateInfo = MutableStateFlow<UpdateInfo?>(null)
    val updateInfo: StateFlow<UpdateInfo?> = _updateInfo.asStateFlow()

    private val _updateCheckInProgress = MutableStateFlow(false)
    val updateCheckInProgress: StateFlow<Boolean> = _updateCheckInProgress.asStateFlow()

    // ── Init ──────────────────────────────────────────────────────────────────

    init {
        refreshMapFiles()
        refreshConnectedNode()
        refreshSegments()
        checkForUpdate() // silent: only a newer release shows anything
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            SegmentRepository.fetchRemoteSizes(SegmentRepository.knownTiles.map { it.name })
        }
        // A map renamed on the watch.
        viewModelScope.launch {
            MapFileRepository.revision.collect { refreshMapFiles() }
        }
        // A finished (or failed) download changes what is installed.
        viewModelScope.launch {
            SegmentRepository.download.collect { refreshSegments() }
        }
    }

    // ── Public actions ────────────────────────────────────────────────────────

    fun refreshMapFiles() {
        _mapFiles.value = MapFileRepository.listLocalMapFiles(app)
        // A map that is back on the phone has its own card again.
        val present = _mapFiles.value.map { it.name }
        RemovedMaps.all(app).keys.filter { it in present }.forEach { RemovedMaps.forget(app, it) }
        _removedMaps.value = RemovedMaps.all(app)
    }

    fun copyMapFile(uri: Uri) {
        viewModelScope.launch {
            MapFileRepository.copyMapFileFromUri(app, uri).collectLatest { progress ->
                _copyProgress.value = progress
                if (progress.done) {
                    refreshMapFiles()
                    _copyProgress.value = null
                }
            }
        }
    }

    fun sendMapToWatch(mapFile: File) {
        MapTransferService.startTransfer(app, Uri.fromFile(mapFile))
    }

    val mapTransfer = MapTransferService.state

    fun cancelMapTransfer() = MapTransferService.cancel(app)

    fun dismissMapTransfer() = MapTransferService.dismissResult()

    /** Retry resumes: the watch tells how much of the file it already has. */
    fun retryMapTransfer(fileName: String) {
        _mapFiles.value.firstOrNull { it.name == fileName }?.let { sendMapToWatch(it) }
    }

    /** Removes the phone's copy (e.g. after sending, so the map lives only on the watch). The watch keeps its copy. */
    fun deleteMapFile(file: File) {
        val tiles = MapBounds.read(file)?.let { TileNames.tilesCovering(it.minLat, it.minLon, it.maxLat, it.maxLon) }.orEmpty()
        if (file.delete()) {
            Timber.i("Deleted %s from the phone", file.name)
            RemovedMaps.remember(app, file.name, tiles)
        } else {
            Timber.w("Could not delete %s", file.name)
        }
        refreshMapFiles()
    }

    /** Renames the phone's copy, and the one on the watch as soon as it is connected; false when the name cannot be used. */
    fun renameMapFile(file: File, typed: String): Boolean {
        val renamed = MapNames.rename(file, typed) ?: return false
        Timber.i("Renamed %s to %s", file.name, renamed.name)
        MapRenameSync.announce(app, file.name, renamed.name)
        refreshMapFiles()
        return true
    }

    /** The user no longer wants to see the routing data of a map that is not on the phone. */
    fun hideRemovedMap(name: String) {
        RemovedMaps.forget(app, name)
        refreshMapFiles()
    }

    fun refreshSegments() {
        _installedSegments.value = SegmentRepository.installedFiles(app)
    }

    fun downloadSegment(tile: String) = downloadSegments(listOf(tile))

    /** Queues the tiles (also as an update of installed ones); asks first on a metered connection. */
    fun downloadSegments(tiles: List<String>) {
        if (tiles.isEmpty()) return
        if (isMeteredConnection(app)) _meteredDownload.value = tiles
        else SegmentDownloadService.start(app, tiles, allowMetered = false)
    }

    fun confirmMeteredDownload() {
        val tiles = _meteredDownload.value ?: return
        _meteredDownload.value = null
        SegmentDownloadService.start(app, tiles, allowMetered = true)
    }

    fun cancelMeteredDownload() {
        _meteredDownload.value = null
    }

    fun deleteSegment(tile: String) {
        SegmentRepository.delete(app, tile)
        refreshSegments()
    }

    /** Also fetches the size of a tile the engine asked for that is not in the known list. */
    fun fetchSegmentSize(tile: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { SegmentRepository.fetchRemoteSizes(listOf(tile)) }
    }

    val updateState = AppUpdater.state
    val watchDeviceName = com.askew137.gcwatch.mobile.update.WatchVersion.deviceName
    val watchVersion = com.askew137.gcwatch.mobile.update.WatchVersion.state

    fun refreshWatchVersion() {
        viewModelScope.launch { com.askew137.gcwatch.mobile.update.WatchVersion.refresh(app) }
    }

    /**
     * Phone and watch run different versions: fetch the newer one's release and update the
     * side that is behind. [watch] is what the watch reported (NoAnswer = assume it is behind).
     */
    fun alignVersions(watch: com.askew137.gcwatch.mobile.update.WatchVersion.State) {
        val phoneCode = com.askew137.gcwatch.mobile.BuildConfig.VERSION_CODE.toLong()
        val phoneName = com.askew137.gcwatch.mobile.BuildConfig.VERSION_NAME
        val known = watch as? com.askew137.gcwatch.mobile.update.WatchVersion.State.Known
        val phoneBehind = known != null && known.code > phoneCode
        val targetName = if (phoneBehind) known!!.name else phoneName
        viewModelScope.launch {
            val release = UpdateChecker.releaseFor(targetName)
            if (release == null) {
                AppUpdater.fail(app.getString(R.string.update_release_load_failed, targetName))
            } else {
                AppUpdater.catchUp(app, release, updateWatch = !phoneBehind, updatePhone = phoneBehind)
            }
        }
    }

    fun canInstallApks(): Boolean = ApkInstaller.canInstall(app)

    fun openInstallPermissionSettings() {
        app.startActivity(ApkInstaller.permissionSettingsIntent(app))
    }

    fun startUpdate(info: com.askew137.gcwatch.mobile.update.UpdateInfo) = AppUpdater.start(app, info)

    fun cancelUpdate() = AppUpdater.cancel()

    private val _checkMessage = MutableStateFlow<String?>(null)
    /** Result of a check the user asked for ("up to date" / "no connection"); stays until the next manual check. */
    val checkMessage: StateFlow<String?> = _checkMessage.asStateFlow()

    /** [manual]: the user tapped the button, so say something even when there is nothing new. */
    fun checkForUpdate(manual: Boolean = false) {
        if (_updateCheckInProgress.value) return
        if (manual) _checkMessage.value = null
        viewModelScope.launch {
            _updateCheckInProgress.value = true
            try {
                val versionName = app.packageManager
                    .getPackageInfo(app.packageName, 0)
                    .versionName ?: "1.0.0"
                when (val result = UpdateChecker.check(versionName)) {
                    is com.askew137.gcwatch.mobile.update.CheckResult.Newer -> _updateInfo.value = result.info
                    is com.askew137.gcwatch.mobile.update.CheckResult.UpToDate -> {
                        _updateInfo.value = null
                        if (manual) _checkMessage.value =
                            app.getString(R.string.check_up_to_date, versionName, result.latestVersion)
                    }
                    com.askew137.gcwatch.mobile.update.CheckResult.Failed -> {
                        if (manual) _checkMessage.value = app.getString(R.string.check_failed)
                    }
                }
            } finally {
                _updateCheckInProgress.value = false
            }
        }
    }

    fun clearUpdateInfo() {
        _updateInfo.value = null
    }

    fun openReleaseUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        app.startActivity(intent)
    }

    /** Called when the home screen is shown; the node list is otherwise only read once. */
    fun refreshConnectedNode() {
        viewModelScope.launch {
            try {
                val nodes = Wearable.getNodeClient(app).connectedNodes.await()
                _connectedNodeName.value = nodes.firstOrNull()?.displayName
            } catch (e: Exception) {
                Timber.w(e, "Could not query connected nodes")
                _connectedNodeName.value = null
            } finally {
                _watchSearching.value = false
            }
        }
    }
}

/** Simple factory wiring [MobileViewModel] to the [Application]. */
class MobileViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        MobileViewModel(application) as T
}
