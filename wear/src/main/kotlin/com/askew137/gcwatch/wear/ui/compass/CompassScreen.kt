package com.askew137.gcwatch.wear.ui.compass

import androidx.compose.ui.res.stringResource
import com.askew137.gcwatch.wear.R
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.askew137.gcwatch.wear.ui.UiPrefs
import com.askew137.gcwatch.wear.ui.components.IconButton
import androidx.wear.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.Map
import com.askew137.gcwatch.core.model.AppConfig
import com.askew137.gcwatch.core.model.NavigationTarget
import com.askew137.gcwatch.core.model.Units
import com.askew137.gcwatch.wear.ui.theme.toComposeColor
import com.askew137.gcwatch.wear.gnss.GnssRepository
import com.askew137.gcwatch.wear.gnss.WatchLocation
import kotlin.math.roundToInt

/**
 * Full circular compass screen.
 *
 * Layout:
 * - Center: [CompassCanvas]
 * - Below canvas: distance text
 * - Left edge: back to the map
 * - Right edge: cardinal directions on/off (remembered)
 *
 * The display behaves as on the map (the system turns it off when nobody looks). While it is on, the
 * rotation sensor runs at full rate and the GPS once a second.
 */
@Composable
fun CompassScreen(
    config: AppConfig,
    location: WatchLocation?,
    navigationTarget: NavigationTarget?,
    compassViewModel: CompassViewModel,
    gnssRepository: GnssRepository,
    onNavigateToMap: () -> Unit,
) {
    val context = LocalContext.current
    val azimuth = compassViewModel.azimuthDeg.collectAsStateWithLifecycle()
    var showCardinals by remember { mutableStateOf(UiPrefs.showCardinals(context)) }
    // Ages the "last fix" label also when no new fix arrives.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1000)
            value = System.currentTimeMillis()
        }
    }

    val accentColor = remember(config.accentColor) { config.accentColor.toComposeColor() }
    val targetBearing = navigationTarget?.bearingDeg ?: 0f

    LifecycleStartEffect(Unit) {
        compassViewModel.startSensor(context, precise = true)
        onStopOrDispose { compassViewModel.stopSensor(precise = true) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        // ── Compass canvas ───────────────────────────────────────────────────
        CompassCanvas(
            azimuthDeg = { azimuth.value },
            targetBearingDeg = targetBearing,
            showCardinals = showCardinals,
            accentColor = accentColor,
            modifier = Modifier.fillMaxSize(),
        )

        // ── Distance label ───────────────────────────────────────────────────
        navigationTarget?.let { target ->
            Text(
                text = formatDistance(target.distanceM, config.units),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 34.dp),
            )
        }

        // ── GPS accuracy / age of the fix, small, under the distance ─────────────────────────────
        location?.let { loc ->
            val ageS = ((now - loc.timeMs) / 1000).toInt().coerceAtLeast(0)
            Text(
                text = when {
                    ageS > 15 -> stringResource(R.string.gps_old, ageS)
                    loc.accuracyM.isFinite() -> stringResource(
                        if (loc.accuracyEstimated) R.string.gps_accuracy_estimate else R.string.gps_accuracy,
                        loc.accuracyM.roundToInt(),
                    )
                    else -> stringResource(R.string.gps_accuracy_unknown)
                },
                fontSize = 10.sp,
                color = Color.Gray,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
            )
        }

        // ── Left edge: back to the map (same spot as the compass button on the map) ──────────────
        IconButton(
            onClick = onNavigateToMap,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .offset(y = 22.dp)
                .size(32.dp)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
        ) {
            Icon(Icons.Rounded.Map, contentDescription = stringResource(R.string.cd_map), modifier = Modifier.size(20.dp), tint = accentColor)
        }

        // ── Right edge: cardinal directions ───────────────────────────────────
        IconButton(
            onClick = {
                showCardinals = !showCardinals
                UiPrefs.setShowCardinals(context, showCardinals)
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .offset(y = 22.dp)
                .size(32.dp)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
        ) {
            Icon(
                Icons.Rounded.Abc,
                contentDescription = stringResource(R.string.cd_cardinals), modifier = Modifier.size(20.dp),
                tint = if (showCardinals) accentColor else Color.Gray,
            )
        }
    }
}

internal fun formatDistance(distanceM: Float, units: Units): String {
    return if (units == Units.METRIC) {
        if (distanceM < 1000f) {
            "${distanceM.roundToInt()} m"
        } else {
            "${"%.1f".format(distanceM / 1000f)} km"
        }
    } else {
        val feet = distanceM * 3.28084f
        if (feet < 5280f) {
            "${feet.roundToInt()} ft"
        } else {
            val miles = feet / 5280f
            "${"%.1f".format(miles)} mi"
        }
    }
}
