package com.askew137.gcwatch.mobile.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.askew137.gcwatch.core.communication.MapNames
import com.askew137.gcwatch.mobile.maps.MapTransferState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.askew137.gcwatch.mobile.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.askew137.gcwatch.mobile.routing.SegmentRepository
import com.askew137.gcwatch.mobile.routing.TileNames
import com.askew137.gcwatch.mobile.maps.MapBounds
import java.io.File
import java.text.DecimalFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsScreen(
    viewModel: MobileViewModel,
    onNavigateUp: () -> Unit,
) {
    val mapFiles by viewModel.mapFiles.collectAsState()
    val copyProgress by viewModel.copyProgress.collectAsState()
    val transfer by viewModel.mapTransfer.collectAsState()
    var fileToDelete by remember { mutableStateOf<File?>(null) }
    var fileToRename by remember { mutableStateOf<File?>(null) }
    val sending = transfer is MapTransferState.Working
    val installedSegs by viewModel.installedSegments.collectAsState()
    val segDownload by viewModel.segmentDownload.collectAsState()
    val queued by viewModel.segmentsQueued.collectAsState()
    val meteredTiles by viewModel.meteredDownload.collectAsState()
    val remoteSizes by viewModel.segmentRemoteSizes.collectAsState()
    val unavailableTiles by viewModel.segmentUnavailable.collectAsState()
    val dlError by viewModel.segmentDownloadError.collectAsState()
    val installedTiles = installedSegs.map { it.name.removeSuffix(".rd5") }.toSet()
    val remoteDates by viewModel.segmentRemoteDates.collectAsState()
    val outdatedTiles = installedSegs.filter { SegmentRepository.isOutdated(it.lastModified(), remoteDates[it.name.removeSuffix(".rd5")]) }
        .map { it.name.removeSuffix(".rd5") }.toSet()
    val removedMaps by viewModel.removedMaps.collectAsState()
    val routing: @Composable (List<String>) -> Unit = { tiles ->
        RoutingForMap(
            tiles = tiles,
            installedTiles = installedTiles,
            outdatedTiles = outdatedTiles,
            sizes = remoteSizes,
            unavailable = unavailableTiles,
            error = dlError,
            downloading = segDownload?.tile,
            queued = queued,
            onNeedSizes = { needed -> needed.forEach { viewModel.fetchSegmentSize(it) } },
            onDownload = { wanted -> viewModel.downloadSegments(wanted) },
        )
    }

    // SAF pickers
    val mapPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        uri?.let { viewModel.copyMapFile(it) }
    }

    fileToDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text(stringResource(R.string.maps_remove_title, file.name)) },
            text = {
                Text(stringResource(R.string.maps_remove_text, formatFileSize(file.length())))
            },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteMapFile(file); fileToDelete = null }) { Text(stringResource(R.string.action_remove)) }
            },
            dismissButton = { TextButton(onClick = { fileToDelete = null }) { Text(stringResource(R.string.action_keep)) } },
        )
    }

    fileToRename?.let { file ->
        RenameMapDialog(file, onRename = { viewModel.renameMapFile(file, it) }, onClose = { fileToRename = null })
    }

    meteredTiles?.let { tiles ->
        LaunchedEffect(tiles) { tiles.forEach { viewModel.fetchSegmentSize(it) } }
        val total = tiles.mapNotNull { remoteSizes[it] }.sum()
        val size = if (tiles.all { it in remoteSizes }) " (${formatFileSize(total)})" else ""
        AlertDialog(
            onDismissRequest = { viewModel.cancelMeteredDownload() },
            title = { Text(stringResource(R.string.maps_metered_title)) },
            text = { Text(stringResource(R.string.maps_metered_text, tiles.joinToString(", "), size)) },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmMeteredDownload() }) { Text(stringResource(R.string.action_download)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelMeteredDownload() }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.maps_routing_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // ── Map files section ─────────────────────────────────────────────
            SectionHeader(stringResource(R.string.maps_files_header))

            if (mapFiles.isEmpty()) {
                EmptyHint(stringResource(R.string.maps_empty))
            } else {
                mapFiles.forEach { file ->
                    MapFileCard(
                        file = file,
                        sendEnabled = !sending,
                        onSendToWatch = { viewModel.sendMapToWatch(file) },
                        onRename = { fileToRename = file },
                        onRemove = { fileToDelete = file },
                        routing = {
                            val tiles = remember(file.path, file.length()) {
                                MapBounds.read(file)?.let { TileNames.tilesCovering(it.minLat, it.minLon, it.maxLat, it.maxLon) }
                            }
                            if (tiles != null) routing(tiles)
                        },
                    )
                }
            }
            // The routes of a map that now lives only in the watch still need (fresh) data here.
            removedMaps.forEach { (name, tiles) ->
                RemovedMapCard(name, onHide = { viewModel.hideRemovedMap(name) }) { routing(tiles) }
            }

            // Progress / result of sending a map to the watch.
            TransferCard(
                state = transfer,
                phoneCopyExists = { name -> mapFiles.any { it.name == name } },
                onCancel = { viewModel.cancelMapTransfer() },
                onRetry = { name -> viewModel.retryMapTransfer(name) },
                onDismiss = { viewModel.dismissMapTransfer() },
                onRemoveFromPhone = { name -> mapFiles.firstOrNull { it.name == name }?.let { fileToDelete = it } },
            )

            // Adding a map is part of this section (a floating button used to cover the list).
            Button(
                onClick = { mapPicker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.maps_add))
            }

            // Copy progress
            copyProgress?.let { progress ->
                LinearProgressIndicator(
                    progress = {
                        if (progress.progressPercent >= 0) progress.progressPercent / 100f else 0f
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    stringResource(R.string.maps_copying, progress.fileName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ── Info card ─────────────────────────────────────────────────────
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.maps_where),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ExternalLinkText(
                        label = "OpenAndroMaps.org",
                        url   = "https://www.openandromaps.org",
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ExternalLinkText(
                        label = "BBBike.org",
                        url   = "https://extract.bbbike.org",
                    )
                }
            }

            // ── Routing data ───────────────────────────────────────────────────
            RoutingDataSection(viewModel)

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun MapFileCard(
    file: File,
    sendEnabled: Boolean,
    onSendToWatch: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
    routing: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // Not while a map is being sent: the transfer reads the file under its name.
                    IconButton(onClick = onRename, enabled = sendEnabled, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.maps_rename), modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    formatFileSize(file.length()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (file.length() > 1_000_000L) {
                    // Over Bluetooth alone a few MB can take very long; with Wi-Fi it is quick.
                    Text(
                        stringResource(R.string.maps_wifi_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Button(onClick = onSendToWatch, enabled = sendEnabled) {
                    Text(stringResource(R.string.maps_send))
                }
                TextButton(onClick = onRemove) {
                    Text(stringResource(R.string.action_remove_from_phone), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { routing() }
    }
}

/** Asks for a new name of [file]; [onRename] returns false when the name cannot be used. */
@Composable
private fun RenameMapDialog(file: File, onRename: (String) -> Boolean, onClose: () -> Unit) {
    var name by remember(file) { mutableStateOf(MapNames.editable(file)) }
    var refused by remember(file) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.maps_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; refused = false },
                singleLine = true,
                isError = refused,
                supportingText = { Text(stringResource(if (refused) R.string.maps_rename_refused else R.string.maps_rename_note)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (onRename(name)) onClose() else refused = true }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun RemovedMapCard(name: String, onHide: () -> Unit, routing: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.maps_removed_from_phone),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onHide) { Text(stringResource(R.string.action_hide)) }
            }
            routing()
        }
    }
}

/** What routing data a map needs, and a one-tap download of what is missing or (nothing missing) out of date. */
@Composable
private fun RoutingForMap(
    tiles: List<String>,
    installedTiles: Set<String>,
    outdatedTiles: Set<String>,
    sizes: Map<String, Long>,
    unavailable: Set<String>,
    error: String?,
    downloading: String?,
    queued: List<String>,
    onNeedSizes: (List<String>) -> Unit,
    onDownload: (List<String>) -> Unit,
) {
    // Tiles the server does not have (sea, uncovered land) cannot be downloaded and are not needed.
    val absent = tiles.filter { it !in installedTiles && it !in unavailable }
    val updating = absent.isEmpty()
    val missing = absent.ifEmpty { tiles.filter { it in outdatedTiles } }
    LaunchedEffect(tiles, installedTiles) { onNeedSizes(tiles.filter { it !in installedTiles }) }

    if (missing.isEmpty()) {
        val have = tiles.filter { it in installedTiles }
        Text(
            if (have.isNotEmpty()) stringResource(R.string.maps_routes_ready, have.joinToString(", "))
            else stringResource(R.string.maps_routes_none),
            style = MaterialTheme.typography.bodySmall,
            color = if (have.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val total = missing.mapNotNull { sizes[it] }.sum()
    val allKnown = missing.all { it in sizes }
    val waiting = missing.count { it in queued }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (updating) stringResource(R.string.maps_routes_newer, missing.joinToString(", "))
            else LocalContext.current.resources.getQuantityString(
                R.plurals.maps_routes_need, missing.size, missing.size, missing.joinToString(", "),
                if (allKnown && total > 0) ", ${formatFileSize(total)}" else "",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (downloading != null && downloading in missing) {
            Text(
                if (waiting > 0) stringResource(R.string.maps_downloading_tile_queued, downloading, waiting)
                else stringResource(R.string.maps_downloading_tile, downloading),
                style = MaterialTheme.typography.bodySmall,
            )
        } else if (waiting == missing.size) {
            Text(stringResource(R.string.maps_tile_queued), style = MaterialTheme.typography.bodySmall)
        } else {
            OutlinedButton(onClick = { onDownload(missing) }) {
                Text(
                    if (updating) stringResource(R.string.maps_update_routing) + if (allKnown && total > 0) " (${formatFileSize(total)})" else ""
                    else if (allKnown && total > 0) stringResource(R.string.maps_download_routing_size, formatFileSize(total))
                    else stringResource(R.string.maps_download_routing),
                )
            }
            if (error != null && missing.any { error.contains(it) }) {
                Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ExternalLinkText(label: String, url: String) {
    val context = LocalContext.current
    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium.copy(
            textDecoration = TextDecoration.Underline,
        ),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(vertical = 2.dp)
            .clickable {
                val intent = android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(url),
                )
                context.startActivity(intent)
            },
    )
}

private val sizeFormat = DecimalFormat("#.##")

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "${sizeFormat.format(bytes / 1_073_741_824.0)} GB"
    bytes >= 1_048_576L     -> "${sizeFormat.format(bytes / 1_048_576.0)} MB"
    bytes >= 1_024L         -> "${sizeFormat.format(bytes / 1_024.0)} KB"
    else                    -> "$bytes B"
}


// ── Routing data (BRouter tiles) ──────────────────────────────────────────────

@Composable
private fun RoutingDataSection(viewModel: MobileViewModel) {
    val installed by viewModel.installedSegments.collectAsState()
    val download by viewModel.segmentDownload.collectAsState()
    val downloadError by viewModel.segmentDownloadError.collectAsState()
    val missing by viewModel.missingSegment.collectAsState()
    val sizes by viewModel.segmentRemoteSizes.collectAsState()
    val dates by viewModel.segmentRemoteDates.collectAsState()
    val queued by viewModel.segmentsQueued.collectAsState()

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader(stringResource(R.string.maps_nav_header))
    Text(
        stringResource(R.string.maps_nav_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val installedNames = installed.map { it.name.removeSuffix(".rd5") }.toSet()
    // The server's build dates tell which installed tiles can be updated.
    LaunchedEffect(installedNames) { installedNames.forEach { viewModel.fetchSegmentSize(it) } }
    val missingTile = missing
    if (missingTile != null && missingTile !in installedNames) {
        LaunchedEffect(missingTile) { viewModel.fetchSegmentSize(missingTile) }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    stringResource(R.string.maps_missing_tile, missingTile),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.downloadSegment(missingTile) },
                    enabled = download?.tile != missingTile && missingTile !in queued,
                ) {
                    Text(
                        sizes[missingTile]?.let { stringResource(R.string.maps_download_tile_size, missingTile, formatFileSize(it)) }
                            ?: stringResource(R.string.maps_download_tile, missingTile),
                    )
                }
            }
        }
    }

    // Known tiles first, then any other installed ones.
    val knownNames = SegmentRepository.knownTiles.map { it.name }
    val rows = SegmentRepository.knownTiles +
        installedNames.filter { it !in knownNames }.map { SegmentRepository.Tile(it, "") }

    rows.forEach { tile ->
        val file = installed.firstOrNull { it.name == "${tile.name}.rd5" }
        val active = download?.takeIf { it.tile == tile.name }
        val waiting = tile.name in queued
        val outdated = file != null && SegmentRepository.isOutdated(file.lastModified(), dates[tile.name])
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        tile.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                    if (tile.area.isNotEmpty()) {
                        Text(
                            tile.area,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        when {
                            active != null && active.total > 0 ->
                                stringResource(R.string.maps_tile_downloading_pct, (active.bytes * 100 / active.total).toInt(), formatFileSize(active.total))
                            active != null -> stringResource(R.string.maps_tile_downloading)
                            waiting -> stringResource(R.string.maps_tile_queued)
                            file != null -> stringResource(R.string.maps_tile_installed, formatFileSize(file.length()))
                            else -> sizes[tile.name]?.let { stringResource(R.string.maps_tile_not_installed_size, formatFileSize(it)) }
                                ?: stringResource(R.string.maps_tile_not_installed)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (file != null && active == null) {
                        Text(
                            stringResource(R.string.maps_tile_data_date, formatDate(file.lastModified())),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (outdated && active == null && !waiting) {
                        Text(
                            stringResource(R.string.maps_tile_newer, formatDate(dates.getValue(tile.name))),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (active != null && active.total > 0) {
                        LinearProgressIndicator(
                            progress = { active.bytes.toFloat() / active.total },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                when {
                    active != null || waiting -> Unit
                    file != null -> Column(horizontalAlignment = Alignment.End) {
                        if (outdated) {
                            Button(onClick = { viewModel.downloadSegment(tile.name) }) { Text(stringResource(R.string.action_update)) }
                        }
                        OutlinedButton(onClick = { viewModel.deleteSegment(tile.name) }) { Text(stringResource(R.string.action_delete)) }
                    }
                    else -> Button(onClick = { viewModel.downloadSegment(tile.name) }) {
                        Text(stringResource(R.string.action_download))
                    }
                }
            }
        }
    }

    // Any other area of the world: BRouter provides the whole planet as 5x5 degree tiles.
    OtherAreaCard(viewModel, installedNames, download?.tile, queued)

    downloadError?.let {
        Text(
            stringResource(R.string.maps_download_failed, it),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Red,
        )
    }
}


/** Progress bar, size, speed and time left for the transfer to the watch; the result afterwards. */
@Composable
private fun TransferCard(
    state: MapTransferState,
    phoneCopyExists: (String) -> Boolean,
    onCancel: () -> Unit,
    onRetry: (String) -> Unit,
    onDismiss: () -> Unit,
    onRemoveFromPhone: (String) -> Unit,
) {
    if (state is MapTransferState.Idle) return
    Card(
        colors = CardDefaults.cardColors(
            containerColor = when (state) {
                is MapTransferState.Failed -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (state) {
                is MapTransferState.Working -> {
                    Text(stringResource(R.string.transfer_sending, state.fileName), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    when (state.phase) {
                        MapTransferState.Phase.ASKING_WATCH -> {
                            Text(stringResource(R.string.transfer_asking), style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        MapTransferState.Phase.SENDING -> {
                            LinearProgressIndicator(progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth())
                            Text(
                                stringResource(R.string.transfer_progress, state.percent, formatFileSize(state.sentBytes), formatFileSize(state.totalBytes)),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                (if (state.bytesPerSec > 0) stringResource(R.string.transfer_speed, formatFileSize(state.bytesPerSec)) else stringResource(R.string.transfer_measuring)) +
                                    (state.secondsLeft?.let { "  ·  " + stringResource(R.string.transfer_left, formatDuration(it)) } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                if (state.viaWifi) stringResource(R.string.transfer_wifi_info)
                                else stringResource(
                                    R.string.transfer_bt_info,
                                    state.note.ifBlank { stringResource(R.string.transfer_bt_default_note) },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        MapTransferState.Phase.CONFIRMING -> {
                            Text(stringResource(R.string.transfer_confirming), style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                }
                is MapTransferState.Done -> {
                    Text(stringResource(R.string.transfer_done, state.fileName), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.transfer_done_detail, formatFileSize(state.totalBytes)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (phoneCopyExists(state.fileName)) {
                            Button(onClick = { onRemoveFromPhone(state.fileName) }) { Text(stringResource(R.string.action_remove_from_phone)) }
                        }
                        OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
                    }
                }
                is MapTransferState.Failed -> {
                    Text(stringResource(R.string.transfer_failed, state.fileName), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(state.message, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (phoneCopyExists(state.fileName)) {
                            Button(onClick = { onRetry(state.fileName) }) { Text(stringResource(R.string.transfer_retry)) }
                        }
                        OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_dismiss)) }
                    }
                }
                MapTransferState.Idle -> Unit
            }
        }
    }
}

private fun formatDate(millis: Long): String =
    java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(millis))

private fun formatDuration(seconds: Long): String = when {
    seconds < 60 -> "$seconds s"
    seconds < 3600 -> "${seconds / 60} min ${seconds % 60} s"
    else -> "${seconds / 3600} h ${(seconds % 3600) / 60} min"
}


/** Download the routing tile for any place: type coordinates ("48.2, 16.4") or a tile name ("E15_N45"). */
@Composable
private fun OtherAreaCard(viewModel: MobileViewModel, installedNames: Set<String>, downloading: String?, queued: List<String>) {
    var input by remember { mutableStateOf("") }
    val sizes by viewModel.segmentRemoteSizes.collectAsState()
    val tile = TileNames.resolve(input)
    LaunchedEffect(tile) { if (tile != null) viewModel.fetchSegmentSize(tile) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.maps_other_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                stringResource(R.string.maps_other_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.material3.OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                label = { Text(stringResource(R.string.maps_other_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (input.isNotBlank() && tile == null) {
                Text(stringResource(R.string.maps_other_invalid), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (tile != null) {
                val have = tile in installedNames
                Text(
                    if (have) stringResource(R.string.maps_other_installed, tile)
                    else sizes[tile]?.let { stringResource(R.string.maps_other_tile_size, tile, formatFileSize(it)) }
                        ?: stringResource(R.string.maps_other_tile, tile),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!have) {
                    Button(onClick = { viewModel.downloadSegment(tile) }, enabled = tile != downloading && tile !in queued) {
                        Text(
                            when (tile) {
                                downloading -> stringResource(R.string.maps_downloading_tile, tile)
                                in queued -> stringResource(R.string.maps_tile_queued)
                                else -> stringResource(R.string.maps_download_tile, tile)
                            }
                        )
                    }
                }
            }
        }
    }
}
