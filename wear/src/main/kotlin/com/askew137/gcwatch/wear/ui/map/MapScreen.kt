package com.askew137.gcwatch.wear.ui.map

import androidx.compose.ui.res.stringResource
import com.askew137.gcwatch.wear.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.askew137.gcwatch.wear.ui.compass.CompassViewModel
import com.askew137.gcwatch.wear.ui.compass.formatDistance
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.askew137.gcwatch.wear.navigation.TargetLineMode
import com.askew137.gcwatch.wear.ui.components.IconButton
import androidx.wear.compose.material.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import com.askew137.gcwatch.core.communication.MapNames
import com.askew137.gcwatch.core.model.AppConfig
import com.askew137.gcwatch.core.model.ComputedRoute
import com.askew137.gcwatch.core.model.Waypoint
import com.askew137.gcwatch.wear.ui.theme.toComposeColor
import com.askew137.gcwatch.wear.gnss.GnssRepository
import com.askew137.gcwatch.wear.gnss.WatchLocation
import com.askew137.gcwatch.wear.map.AutoMapSelector
import com.askew137.gcwatch.wear.map.MapEngineService
import com.askew137.gcwatch.wear.map.MapPoi
import com.askew137.gcwatch.wear.map.PoiNames
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import timber.log.Timber
import com.askew137.gcwatch.wear.WearApplication
import com.askew137.gcwatch.wear.ui.UiPrefs
import com.askew137.gcwatch.wear.ui.distanceTo
import java.io.File

/**
 * Full circular map screen.
 * Layout (all inside the circular bounds):
 *   - Center: [MapCanvas]
 *   - Top: zoom [+] / [-] buttons
 *   - Left edge: route plan + compass screen
 *   - Right edge: align map to heading + recenter / north-up
 *   - Bottom: menu icon opening [BottomMenuSheet]
 */
@Composable
fun MapScreen(
    config: AppConfig,
    location: WatchLocation?,
    activeTarget: Waypoint?,
    route: ComputedRoute?,
    lineMode: TargetLineMode,
    routePending: Boolean,
    mapEngine: MapEngineService,
    autoMapSelector: AutoMapSelector,
    mapViewModel: MapViewModel,
    compassViewModel: CompassViewModel,
    gnssRepository: GnssRepository,
    onNavigateToCompass: () -> Unit,
    onConfigChange: (AppConfig) -> Unit,
    onCycleLineMode: () -> TargetLineMode?,
    onSetTarget: (Waypoint) -> Unit,
    onClearTarget: () -> Unit,
) {
    val zoom by mapViewModel.zoom.collectAsStateWithLifecycle()
    val rotationDeg by mapViewModel.mapRotationDeg.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Live view direction (cone): the sensor runs only while this screen is shown and awake
    // (in ambient mode the whole map is gone, so nothing is registered).
    val azimuth by compassViewModel.azimuthDeg.collectAsStateWithLifecycle()
    val hasHeading by compassViewModel.hasHeading.collectAsStateWithLifecycle()
    // Also stopped when the screen goes off: a composable stays alive then, its sensor must not.
    LifecycleStartEffect(Unit) {
        compassViewModel.startSensor(context)
        onStopOrDispose { compassViewModel.stopSensor() }
    }
    var reaction by remember { mutableStateOf(UiPrefs.reaction(context)) }
    var ambientGpsSeconds by remember { mutableStateOf(UiPrefs.ambientGpsSeconds(context)) }
    var serviceTimeoutMinutes by remember { mutableStateOf(UiPrefs.serviceTimeoutMinutes(context)) }

    // ROUTE without a route (e.g. cleared) falls back to the air line.
    val effectiveLineMode =
        if (lineMode == TargetLineMode.ROUTE && route == null) TargetLineMode.AIR_LINE else lineMode

    // Short on-screen label after tapping the line button, so the current state is obvious.
    var lineHint by remember { mutableStateOf<String?>(null) }
    // A fresh route arrived while the route is shown: say how long it is.
    var shownRoute by remember { mutableStateOf(route) }
    LaunchedEffect(route) {
        if (route != null && route !== shownRoute && lineMode == TargetLineMode.ROUTE) {
            lineHint = routeHint(context, route, config.units)
        }
        shownRoute = route
    }
    LaunchedEffect(lineHint) {
        if (lineHint != null) {
            delay(1600)
            lineHint = null
        }
    }

    val accentColor = remember(config.accentColor) { config.accentColor.toComposeColor() }

    // Re-read the map list when a new map file arrives while the app is open.
    val mapsRevision by (context.applicationContext as WearApplication)
        .mapsRevision.collectAsStateWithLifecycle()

    // Restored from the watch's preferences (they used to be lost when leaving the screen).
    var selectedMaps by remember {
        val saved = MapSelectionPrefs.selectedNames(context)
        mutableStateOf(autoMapSelector.availableMapFiles().filter { it.name in saved })
    }
    var automaticMapSelection by remember { mutableStateOf(MapSelectionPrefs.automatic(context)) }

    // Without a GPS fix: show the target, else the middle of the first map, so the map is not
    // blank (it used to sit on Prague, which is outside most maps).
    val center = remember(location, activeTarget, mapsRevision, automaticMapSelection, selectedMaps) {
        location?.let { LatLon(it.lat, it.lon) }
            ?: activeTarget?.let { LatLon(it.lat, it.lon) }
            ?: autoMapSelector.firstMapCenter(if (automaticMapSelection) autoMapSelector.availableMapFiles() else selectedMaps)
                ?.let { LatLon(it.first, it.second) }
            ?: LatLon(50.0755, 14.4378)
    }

    // Finger panning: null = the map follows the wearer; set = the view was dragged elsewhere
    // (the recenter button goes back).
    var panCenter by remember { mutableStateOf<LatLon?>(null) }
    val viewCenter = panCenter ?: center
    val viewCenterNow by androidx.compose.runtime.rememberUpdatedState(viewCenter)
    val zoomNow by androidx.compose.runtime.rememberUpdatedState(zoom)
    val rotationNow by androidx.compose.runtime.rememberUpdatedState(rotationDeg)

    // Map file management
    var showMenu by remember { mutableStateOf(false) }
    val availableMaps = remember(autoMapSelector, showMenu, mapsRevision) { autoMapSelector.availableMapFiles() }

    // Update engine when map files change
    val effectiveMaps by remember(automaticMapSelection, selectedMaps, viewCenter, mapsRevision) {
        derivedStateOf {
            if (automaticMapSelection) {
                autoMapSelector.mapsAt(viewCenter.lat, viewCenter.lon)
            } else {
                selectedMaps
            }
        }
    }

    // Feed the selected .map files / theme into the render engine.
    var mapsVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(effectiveMaps) {
        mapEngine.setMapFiles(effectiveMaps)
        mapsVersion++
    }
    LaunchedEffect(config.themeMode) {
        mapEngine.applyThemeMode(config.themeMode)
        mapsVersion++
    }
    var mapLook by remember { mutableStateOf(UiPrefs.mapLook(context)) }
    LaunchedEffect(mapLook) {
        mapEngine.setLook(mapLook)
        mapsVersion++
    }
    var showContours by remember { mutableStateOf(UiPrefs.showContours(context)) }
    var showTrails by remember { mutableStateOf(UiPrefs.showTrails(context)) }
    LaunchedEffect(showContours, showTrails) {
        mapEngine.setTerrain(showContours, showTrails)
        mapsVersion++
    }

    var showHouseNumbers by remember { mutableStateOf(UiPrefs.showHouseNumbers(context)) }
    var shownPois by remember { mutableStateOf(UiPrefs.shownPois(context)) }
    LaunchedEffect(showHouseNumbers, shownPois) {
        mapEngine.setDetail(showHouseNumbers, shownPois)
        mapsVersion++
    }

    // The place picked by a tap (an icon, the target) or a long press (any point). Its card stays until back
    // or a tap elsewhere, and sits in the half of the screen where it does not cover the place.
    val poiNames = remember { PoiNames(context) }
    var picked by remember { mutableStateOf<MapPoi?>(null) }
    var cardAtTop by remember { mutableStateOf(false) }
    val targetNow by androidx.compose.runtime.rememberUpdatedState(activeTarget)
    val haptics = LocalHapticFeedback.current
    BackHandler(enabled = picked != null) { picked = null }

    val rotaryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { rotaryFocus.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onRotaryScrollEvent { e ->
                mapViewModel.zoomBy(e.verticalScrollPixels * 0.05f)
                true
            }
            .focusRequester(rotaryFocus)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        // ── Map canvas ───────────────────────────────────────────────────────
        MapCanvas(
            engine = mapEngine,
            center = viewCenter,
            me = location?.let { LatLon(it.lat, it.lon) },
            zoom = zoom,
            mapsVersion = mapsVersion,
            rotationDeg = rotationDeg,
            headingDeg = if (hasHeading) azimuth else null,
            route = route,
            target = activeTarget,
            lineMode = effectiveLineMode,
            accentColor = accentColor,
            picked = picked?.let { LatLon(it.lat, it.lon) },
            pickedIcon = picked?.icon,
            darkMap = mapLook.dark,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    fun under(at: Offset) =
                        pointUnder(viewCenterNow, at.x, at.y, size.width, size.height, zoomNow.toInt(), rotationNow)
                    detectTapGestures(
                        onLongPress = { press ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val point = under(press)
                            cardAtTop = press.y > size.height * 0.5f
                            picked = MapPoi(point.lat, point.lon)
                        },
                        onTap = { tap ->
                            val point = under(tap)
                            val zoomLevel = zoomNow.toInt()
                            val reach = 22.dp.toPx()
                            val atTop = tap.y > size.height * 0.5f
                            val target = targetNow?.takeIf {
                                pixelsBetween(point, LatLon(it.lat, it.lon), zoomLevel) <= reach
                            }
                            scope.launch {
                                val found = if (target != null) MapPoi(target.lat, target.lon, name = target.label.ifBlank { target.code }.ifBlank { null })
                                else mapEngine.poiAt(point.lat, point.lon, zoomLevel, reach)
                                cardAtTop = atTop
                                picked = found
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        panCenter = panCenter(viewCenterNow, drag.x, drag.y, zoomNow.toInt(), rotationNow)
                    }
                },
        )

        // ── Top: zoom buttons ────────────────────────────────────────────────
        EdgeIconButton(
            onClick = { mapViewModel.zoomIn() },
            icon = { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_zoom_in), modifier = Modifier.size(20.dp), tint = accentColor) },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).offset(x = (-26).dp),
        )
        EdgeIconButton(
            onClick = { mapViewModel.zoomOut() },
            icon = { Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_zoom_out), modifier = Modifier.size(20.dp), tint = accentColor) },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).offset(x = 26.dp),
        )

        // ── Left edge: target line mode (air line / route / marker only) + compass ──
        EdgeIconButton(
            onClick = {
                val mode = onCycleLineMode()
                lineHint = when {
                    mode == null -> context.getString(R.string.line_none)
                    mode == TargetLineMode.AIR_LINE -> context.getString(R.string.line_air)
                    mode == TargetLineMode.ROUTE -> routeHint(context, route, config.units)
                    route == null && routePending -> context.getString(R.string.line_target_routing)
                    route == null -> context.getString(R.string.line_target_no_route)
                    else -> context.getString(R.string.line_target_only)
                }
            },
            icon = {
                val (icon, tint) = when (effectiveLineMode) {
                    TargetLineMode.AIR_LINE -> Icons.AutoMirrored.Rounded.CallMade to accentColor
                    TargetLineMode.ROUTE -> Icons.Rounded.Route to accentColor
                    TargetLineMode.OFF -> Icons.Rounded.LocationOn to Color.Gray
                }
                Icon(
                    icon,
                    contentDescription = stringResource(R.string.cd_target_line),
                    modifier = Modifier.size(20.dp),
                    tint = tint,
                )
            },
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp).offset(y = (-22).dp),
        )
        EdgeIconButton(
            onClick = onNavigateToCompass,
            icon = { Icon(Icons.Rounded.Explore, contentDescription = stringResource(R.string.cd_compass), modifier = Modifier.size(20.dp), tint = accentColor) },
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp).offset(y = 22.dp),
        )

        // ── Right edge: align to heading + recenter / north-up ───────────────
        EdgeIconButton(
            onClick = {
                // One-shot: map "up" = the direction I'm facing right now (not a toggle).
                scope.launch {
                    compassViewModel.readAzimuthOnce(context)?.let { mapViewModel.alignToHeading(it) }
                        ?: Timber.w("MapScreen: no heading available")
                }
            },
            icon = { Icon(Icons.Rounded.Navigation, contentDescription = stringResource(R.string.cd_align_heading), modifier = Modifier.size(20.dp), tint = accentColor) },
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).offset(y = (-22).dp),
        )
        EdgeIconButton(
            onClick = {
                panCenter = null
                mapViewModel.resetNorthUp()
            },
            // White while the view is dragged away from me: "tap to come back".
            icon = { Icon(Icons.Rounded.MyLocation, contentDescription = stringResource(R.string.cd_recenter_north), modifier = Modifier.size(20.dp), tint = if (panCenter != null) Color.White else accentColor) },
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).offset(y = 22.dp),
        )

        // No GPS fix yet: say so (otherwise the route silently never appears: it is only
        // requested from the phone once there is a fix).
        if (location == null) {
            Text(
                text = stringResource(if (activeTarget != null) R.string.gps_waiting_route else R.string.gps_waiting),
                fontSize = 11.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = 52.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        lineHint?.let { hint ->
            Text(
                text = hint,
                fontSize = 11.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 58.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        // ── Bottom: menu icon ────────────────────────────────────────────────
        EdgeIconButton(
            onClick = { showMenu = true },
            icon = { Icon(Icons.Rounded.Menu, contentDescription = stringResource(R.string.cd_menu), modifier = Modifier.size(20.dp), tint = accentColor) },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )

        picked?.let { place ->
            val isTarget = activeTarget != null && activeTarget.lat == place.lat && activeTarget.lon == place.lon
            val type = poiNames.of(place.kinds)
            val fallback = stringResource(if (isTarget) R.string.pick_target else R.string.pick_point)
            val distance = location?.let { formatDistance(distanceTo(it.lat, it.lon, place.lat, place.lon), config.units) }
            PickedCard(
                title = place.name ?: type ?: fallback,
                details = listOfNotNull(type.takeIf { place.name != null }, place.elevation?.let { "▲ $it m" }, distance)
                    .joinToString(" · "),
                isTarget = isTarget,
                accentColor = accentColor,
                onAction = {
                    if (isTarget) {
                        onClearTarget()
                        lineHint = context.getString(R.string.target_cleared)
                    } else {
                        val label = place.name ?: type ?: fallback
                        onSetTarget(Waypoint(place.lat, place.lon, label = label))
                        lineHint = context.getString(R.string.target_set, label)
                    }
                    picked = null
                },
                modifier = if (cardAtTop) Modifier.align(Alignment.TopCenter).padding(top = 50.dp)
                else Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp),
            )
        }

        // ── Bottom sheet overlay ─────────────────────────────────────────────
        if (showMenu) {
            BottomMenuSheet(
                config = config,
                availableMaps = availableMaps,
                selectedMaps = selectedMaps,
                // What is really drawn here: a ticked map can reach far over the border into a country whose own
                // map is not ticked.
                usedMaps = autoMapSelector.mapsAt(viewCenter.lat, viewCenter.lon, effectiveMaps),
                automaticMapSelection = automaticMapSelection,
                mapLook = mapLook,
                onMapLookChange = {
                    mapLook = it
                    UiPrefs.setMapLook(context, it)
                },
                showHouseNumbers = showHouseNumbers,
                onShowHouseNumbersChange = {
                    showHouseNumbers = it
                    UiPrefs.setShowHouseNumbers(context, it)
                },
                shownPois = shownPois,
                onShownPoisChange = {
                    shownPois = it
                    picked = null
                    UiPrefs.setShownPois(context, it)
                },
                showContours = showContours,
                showTrails = showTrails,
                onTerrainChange = { contours, trails ->
                    showContours = contours
                    showTrails = trails
                    UiPrefs.setTerrain(context, contours, trails)
                },
                onConfigChange = onConfigChange,
                reaction = reaction,
                onReactionChange = {
                    reaction = it
                    compassViewModel.setReaction(it)
                },
                ambientGpsSeconds = ambientGpsSeconds,
                onAmbientGpsSecondsChange = {
                    ambientGpsSeconds = it
                    UiPrefs.setAmbientGpsSeconds(context, it)
                },
                serviceTimeoutMinutes = serviceTimeoutMinutes,
                onServiceTimeoutChange = {
                    serviceTimeoutMinutes = it
                    UiPrefs.setServiceTimeoutMinutes(context, it)
                },
                onRenameMap = { file, typed ->
                    val renamed = MapNames.rename(file, typed)
                    if (renamed != null) {
                        Timber.i("MapScreen: renamed map %s to %s", file.name, renamed.name)
                        selectedMaps = selectedMaps.map { if (it == file) renamed else it }
                        MapSelectionPrefs.save(context, automaticMapSelection, selectedMaps.map { it.name }.toSet())
                        (context.applicationContext as WearApplication).mapsRevision.value++
                    }
                    renamed != null
                },
                onDeleteMaps = { files ->
                    files.forEach { f ->
                        if (f.delete()) Timber.i("MapScreen: deleted map %s", f.name) else Timber.w("MapScreen: could not delete %s", f.name)
                    }
                    selectedMaps = selectedMaps - files.toSet()
                    MapSelectionPrefs.save(context, automaticMapSelection, selectedMaps.map { it.name }.toSet())
                    (context.applicationContext as WearApplication).mapsRevision.value++
                },
                onMapSelectionChange = { maps, auto ->
                    // Turning "automatic" off with nothing selected would leave the map blank. Unticking the last
                    // map may: it used to tick all of them again.
                    val chosen = if (automaticMapSelection && !auto && maps.isEmpty()) availableMaps else maps
                    selectedMaps = chosen
                    automaticMapSelection = auto
                    MapSelectionPrefs.save(context, auto, chosen.map { it.name }.toSet())
                },
                onDismiss = { showMenu = false },
            )
        }
    }
}

/** What was picked on the map, with one button: navigate there, or stop navigating when it is the target. */
@Composable
private fun PickedCard(
    title: String,
    details: String,
    isTarget: Boolean,
    accentColor: Color,
    onAction: () -> Unit,
    modifier: Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .widthIn(max = 156.dp)
            .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
            .pointerInput(Unit) { detectTapGestures { } } // a tap on the card is not a tap on the map
            .padding(start = 12.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
    ) {
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(title, fontSize = 12.sp, lineHeight = 14.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (details.isNotEmpty()) {
                Text(details, fontSize = 10.sp, lineHeight = 12.sp, color = Color.LightGray, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .background(if (isTarget) Color(0xFFB71C1C) else accentColor, CircleShape)
                .clickable(onClick = onAction),
        ) {
            Icon(
                if (isTarget) Icons.Rounded.Close else Icons.Rounded.Directions,
                contentDescription = stringResource(if (isTarget) R.string.cd_clear_target else R.string.cd_navigate_here),
                modifier = Modifier.size(22.dp),
                tint = if (isTarget) Color.White else Color.Black,
            )
        }
    }
}

@Composable
private fun BoxScope.EdgeIconButton(
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(32.dp)
            .background(Color.Black.copy(alpha = 0.55f), CircleShape),
    ) {
        icon()
    }
}

/** "Route · 1.2 km": the label after switching to the computed route. */
private fun routeHint(context: android.content.Context, route: com.askew137.gcwatch.core.model.ComputedRoute?, units: com.askew137.gcwatch.core.model.Units): String =
    if (route == null) context.getString(R.string.line_route)
    else context.getString(R.string.line_route_length, formatDistance(route.totalDistanceM, units))
