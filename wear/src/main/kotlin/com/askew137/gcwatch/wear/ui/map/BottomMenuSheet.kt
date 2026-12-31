package com.askew137.gcwatch.wear.ui.map

import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.dialog.Dialog
import com.askew137.gcwatch.core.communication.MapNames
import com.askew137.gcwatch.wear.R
import com.askew137.gcwatch.wear.map.MapLook
import com.askew137.gcwatch.wear.map.PoiSection
import com.askew137.gcwatch.wear.map.PoiType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Chip
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.InlineSlider
import androidx.wear.compose.material.SwipeToDismissBox
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Switch
import androidx.compose.runtime.mutableStateOf
import androidx.wear.compose.material.Checkbox
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.ToggleChip
import androidx.wear.compose.material.ToggleChipDefaults
import com.askew137.gcwatch.core.model.AccentColor
import com.askew137.gcwatch.core.model.AppConfig
import com.askew137.gcwatch.core.model.ThemeMode
import com.askew137.gcwatch.core.model.Units
import com.askew137.gcwatch.wear.ui.theme.toComposeColor
import com.askew137.gcwatch.wear.ui.theme.Black
import java.io.File

/** The outer two are icons: five words do not fit side by side at the top of a round screen. */
private enum class MenuTab(@StringRes val labelRes: Int, val icon: ImageVector? = null) {
    EXIT(R.string.tab_exit, androidx.compose.material.icons.Icons.Rounded.PowerSettingsNew),
    MAPS(R.string.tab_maps),
    LOOK(R.string.tab_look),
    POIS(R.string.tab_pois),
    OTHER(R.string.tab_other, androidx.compose.material.icons.Icons.Rounded.Settings),
}

/**
 * Bottom sheet-style overlay with the clock at the top and five tabs:
 * - Konec: quitting the app, or leaving it running behind the watch face
 * - Mapy: map file selection with auto-detect toggle
 * - Vzhled: accent color, map look and house numbers
 * - Body: which points of interest the map shows
 * - Ostatní: units (metric / imperial) and GPS source
 */
@Composable
fun BottomMenuSheet(
    config: AppConfig,
    availableMaps: List<File>,
    selectedMaps: List<File>,
    usedMaps: List<File>,
    automaticMapSelection: Boolean,
    showContours: Boolean,
    showTrails: Boolean,
    onTerrainChange: (contours: Boolean, trails: Boolean) -> Unit,
    mapLook: MapLook,
    onMapLookChange: (MapLook) -> Unit,
    showHouseNumbers: Boolean,
    onShowHouseNumbersChange: (Boolean) -> Unit,
    shownPois: Set<PoiType>,
    onShownPoisChange: (Set<PoiType>) -> Unit,
    onConfigChange: (AppConfig) -> Unit,
    reaction: com.askew137.gcwatch.wear.ui.HeadingReaction,
    onReactionChange: (com.askew137.gcwatch.wear.ui.HeadingReaction) -> Unit,
    ambientGpsSeconds: Int,
    onAmbientGpsSecondsChange: (Int) -> Unit,
    serviceTimeoutMinutes: Int,
    onServiceTimeoutChange: (Int) -> Unit,
    onMapSelectionChange: (List<File>, Boolean) -> Unit,
    onRenameMap: (File, String) -> Boolean,
    onDeleteMaps: (List<File>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(MenuTab.MAPS) }

    // The system back gesture closes the sheet instead of leaving the screen.
    androidx.activity.compose.BackHandler(onBack = onDismiss)

    // Swipe right to close (the standard Wear gesture); without this wrapper the swipe would
    // be handled by the navigation host and leave the screen / the app.
    SwipeToDismissBox(onDismissed = onDismiss) { isBackground ->
      if (!isBackground) Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Black)
            .clickable(onClick = {}), // consume clicks
      ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 26.dp, end = 26.dp, top = 30.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Tab row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MenuTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    val color = if (isSelected) MaterialTheme.colors.primary else Color.Gray
                    if (tab.icon != null) {
                        Icon(
                            tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            tint = color,
                            modifier = Modifier
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 5.dp, vertical = 5.dp)
                                .size(17.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(tab.labelRes),
                            fontSize = 11.sp,
                            maxLines = 1,
                            fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else null,
                            color = color,
                            modifier = Modifier
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 3.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            when (selectedTab) {
                MenuTab.EXIT -> ExitTab()
                MenuTab.MAPS -> MapyTab(
                    availableMaps = availableMaps,
                    selectedMaps = selectedMaps,
                    usedMaps = usedMaps,
                    automatic = automaticMapSelection,
                    showContours = showContours,
                    showTrails = showTrails,
                    onTerrainChange = onTerrainChange,
                    onSelectionChange = onMapSelectionChange,
                    onRename = onRenameMap,
                    onDelete = onDeleteMaps,
                )
                MenuTab.LOOK -> GivenThemeTab(
                    mapLook = mapLook,
                    onMapLookChange = onMapLookChange,
                    showHouseNumbers = showHouseNumbers,
                    onShowHouseNumbersChange = onShowHouseNumbersChange,
                    config = config,
                    onConfigChange = onConfigChange,
                )
                MenuTab.POIS -> PoiTab(shownPois, onShownPoisChange)
                MenuTab.OTHER -> OstatniTab(
                    config = config,
                    onConfigChange = onConfigChange,
                    reaction = reaction,
                    onReactionChange = onReactionChange,
                    ambientGpsSeconds = ambientGpsSeconds,
                    onAmbientGpsSecondsChange = onAmbientGpsSecondsChange,
                    serviceTimeoutMinutes = serviceTimeoutMinutes,
                    onServiceTimeoutChange = onServiceTimeoutChange,
                )
            }
        }
        // A complete style of its own: the curved text crashes on a theme style without a size in sp.
        TimeText(timeTextStyle = TextStyle(color = Color.White, fontSize = 13.sp, letterSpacing = 0.sp, lineHeight = 15.sp))
    }
    }
}

// ── Tab 1: Quitting ───────────────────────────────────────────────────────────

/** The only way out of the app besides the watch's own button: "back" on the map does nothing on purpose. */
@Composable
private fun ExitTab() {
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
        ExitChip(R.string.exit_quit, R.string.exit_quit_note, Color(0xFF8E1B1B)) { activity?.finish() }
        ExitChip(R.string.exit_to_face, R.string.exit_to_face_note, Color.DarkGray) { activity?.moveTaskToBack(true) }
    }
}

@Composable
private fun ExitChip(@StringRes label: Int, @StringRes note: Int, color: Color, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { Text(stringResource(label), fontSize = 12.sp, maxLines = 1) },
        secondaryLabel = { Text(stringResource(note), fontSize = 9.sp, color = Color.LightGray, maxLines = 2) },
        colors = ChipDefaults.chipColors(backgroundColor = color),
        modifier = Modifier.fillMaxWidth(),
    )
}

// ── Tab 2: Map files ──────────────────────────────────────────────────────────

@Composable
private fun MapyTab(
    availableMaps: List<File>,
    selectedMaps: List<File>,
    usedMaps: List<File>,
    automatic: Boolean,
    showContours: Boolean,
    showTrails: Boolean,
    onTerrainChange: (contours: Boolean, trails: Boolean) -> Unit,
    onSelectionChange: (List<File>, Boolean) -> Unit,
    onRename: (File, String) -> Boolean,
    onDelete: (List<File>) -> Unit,
) {
    // Delete mode: the switches become checkboxes; "Smazat vybrané" asks once more before deleting.
    var deleting by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf(setOf<File>()) }
    // A map that vanished (deleted elsewhere) must not stay ticked.
    val ticked = toDelete.filter { it in availableMaps }
    var renaming by remember { mutableStateOf<File?>(null) }
    RenameMapDialog(renaming, onRename) { renaming = null }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
        LookSwitch(stringResource(R.string.contours_label), null, showContours) { onTerrainChange(it, showTrails) }
        LookSwitch(stringResource(R.string.trails_label), null, showTrails) { onTerrainChange(showContours, it) }
        Text(stringResource(R.string.trails_note), fontSize = 9.sp, color = Color.Gray)
        Spacer(Modifier.height(4.dp))
        LookSwitch(stringResource(R.string.maps_auto), null, automatic) { onSelectionChange(selectedMaps, it) }
        // The map files are content, not settings: own heading, filled cards, no switches.
        if (availableMaps.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.maps_on_watch), fontSize = 10.sp, color = Color.Gray)
            if (automatic && !deleting) {
                Text(stringResource(R.string.maps_picked_by_location), fontSize = 9.sp, color = Color.Gray)
            } else if (!automatic && availableMaps.none { it in selectedMaps }) {
                Text(stringResource(R.string.maps_none_ticked), fontSize = 9.sp, color = Color.Gray)
            }
        }
        Spacer(Modifier.height(4.dp))
        availableMaps.forEach { file ->
            if (deleting) {
                val mark = file in toDelete
                ToggleChip(
                    checked = mark,
                    onCheckedChange = {
                        toDelete = if (it) toDelete + file else toDelete - file
                        confirming = false
                    },
                    label = { Text(file.name, fontSize = 11.sp, maxLines = 1) },
                    secondaryLabel = { Text(formatSize(file.length()), fontSize = 9.sp, color = Color.Gray) },
                    toggleControl = { Checkbox(checked = mark) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ToggleChipDefaults.toggleChipColors(
                        checkedStartBackgroundColor = Color(0xFF5A1010),
                        checkedEndBackgroundColor = Color(0xFF5A1010),
                    ),
                )
            } else {
                val isChecked = if (automatic) null else file in selectedMaps
                MapCard(
                    file = file,
                    checked = isChecked,
                    inUse = if (isChecked == false) null else file in usedMaps,
                    onCheckedChange = { onSelectionChange(if (it) selectedMaps + file else selectedMaps - file, automatic) },
                    onRename = { renaming = file },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        if (availableMaps.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            if (!deleting) {
                Chip(
                    onClick = { deleting = true; toDelete = emptySet(); confirming = false },
                    label = { Text(stringResource(R.string.maps_delete), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                    colors = ChipDefaults.chipColors(backgroundColor = Color.DarkGray),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Chip(
                    enabled = ticked.isNotEmpty(),
                    onClick = {
                        if (!confirming) {
                            confirming = true
                        } else {
                            onDelete(ticked)
                            deleting = false; confirming = false; toDelete = emptySet()
                        }
                    },
                    label = {
                        Text(
                            when {
                                ticked.isEmpty() -> stringResource(R.string.maps_tick_to_delete)
                                confirming -> stringResource(R.string.maps_confirm_delete, ticked.size)
                                else -> stringResource(R.string.maps_delete_selected, ticked.size)
                            },
                            fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    colors = ChipDefaults.chipColors(backgroundColor = if (confirming) Color(0xFFB71C1C) else Color(0xFF5A1010)),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Chip(
                    onClick = { deleting = false; confirming = false; toDelete = emptySet() },
                    label = { Text(stringResource(R.string.cancel), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                    colors = ChipDefaults.chipColors(backgroundColor = Color.DarkGray),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * One map file. [checked] is null when the maps are picked by location; [inUse] tells whether this map is drawn
 * at the place on the screen (null: it is not ticked, so never).
 */
@Composable
private fun MapCard(file: File, checked: Boolean?, inUse: Boolean?, onCheckedChange: (Boolean) -> Unit, onRename: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MAP_CARD)
            .then(if (checked != null) Modifier.toggleable(checked, onValueChange = onCheckedChange) else Modifier)
            .padding(start = 12.dp, top = 5.dp, bottom = 5.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                file.name, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (inUse == true) Color.White else Color.Gray,
            )
            val place = inUse?.let { " · " + stringResource(if (it) R.string.map_in_use else R.string.map_elsewhere) }.orEmpty()
            Text(
                formatSize(file.length()) + place, fontSize = 9.sp, lineHeight = 11.sp,
                color = if (inUse == true) MaterialTheme.colors.primary else Color.Gray,
            )
        }
        if (checked != null) Checkbox(checked = checked)
        Icon(
            androidx.compose.material.icons.Icons.Rounded.Edit,
            contentDescription = stringResource(R.string.map_rename),
            tint = Color.LightGray,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onRename)
                .padding(horizontal = 10.dp, vertical = 9.dp)
                .size(16.dp),
        )
    }
}

/** Asks for a new name of [file]; [onRename] returns false when the name cannot be used. */
@Composable
private fun RenameMapDialog(file: File?, onRename: (File, String) -> Boolean, onClose: () -> Unit) {
    // Kept while the dialog slides away.
    var shown by remember { mutableStateOf(file) }
    if (file != null) shown = file
    Dialog(showDialog = file != null, onDismissRequest = onClose) {
        val map = shown ?: return@Dialog
        val old = MapNames.editable(map)
        var name by remember(map) { mutableStateOf(TextFieldValue(old, TextRange(old.length))) }
        var refused by remember(map) { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        fun save() {
            if (onRename(map, name.text)) onClose() else refused = true
        }
        LaunchedEffect(map) { focus.requestFocus() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().background(Black).padding(horizontal = 26.dp),
        ) {
            Text(stringResource(R.string.map_rename), fontSize = 12.sp, color = Color.White)
            Spacer(Modifier.height(6.dp))
            BasicTextField(
                value = name,
                onValueChange = { name = it; refused = false },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                cursorBrush = SolidColor(MaterialTheme.colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MAP_CARD, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .focusRequester(focus),
            )
            Text(
                if (refused) stringResource(R.string.map_rename_refused) else "",
                fontSize = 9.sp, lineHeight = 11.sp, color = Color(0xFFFF8A80), textAlign = TextAlign.Center,
                modifier = Modifier.heightIn(min = 16.dp).padding(top = 3.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Button(onClick = onClose, colors = ButtonDefaults.secondaryButtonColors(), modifier = Modifier.size(38.dp)) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Close, stringResource(R.string.cancel), Modifier.size(20.dp))
                }
                Button(onClick = { save() }, modifier = Modifier.size(38.dp)) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Check, stringResource(R.string.map_rename), Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Background of a map file in the list, so it does not read as a setting. */
private val MAP_CARD = Color(0xFF262626)

private fun formatSize(bytes: Long): String =
    if (bytes >= 1_000_000) "%.1f MB".format(bytes / 1_000_000.0) else "${bytes / 1000} kB"

// ── Tab 3: Theme ──────────────────────────────────────────────────────────────

@Composable
private fun GivenThemeTab(
    mapLook: MapLook,
    onMapLookChange: (MapLook) -> Unit,
    showHouseNumbers: Boolean,
    onShowHouseNumbersChange: (Boolean) -> Unit,
    config: AppConfig,
    onConfigChange: (AppConfig) -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
        Text(stringResource(R.string.look_accent), fontSize = 10.sp, color = Color.Gray)
        Spacer(Modifier.height(4.dp))
        AccentColor.entries.chunked(3).forEach { rowColors ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 3.dp),
            ) {
                rowColors.forEach { color ->
                    val isSelected = config.accentColor == color
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(color.toComposeColor())
                            .then(
                                if (isSelected) Modifier.border(2.dp, Color.White, CircleShape)
                                else Modifier
                            )
                            .clickable { onConfigChange(config.copy(accentColor = color)) },
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.map_look), fontSize = 10.sp, color = Color.Gray)
        Spacer(Modifier.height(4.dp))
        val night = config.themeMode == ThemeMode.NIGHT_RED
        // null = the night map; the day look stays remembered behind it, for when the phone turns the night off
        (MapLook.entries + null).chunked(2).forEach { rowLooks ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 3.dp),
            ) {
                rowLooks.forEach { look ->
                    Chip(
                        onClick = {
                            look?.let(onMapLookChange)
                            val mode = if (look == null) ThemeMode.NIGHT_RED else ThemeMode.NORMAL
                            if (mode != config.themeMode) onConfigChange(config.copy(themeMode = mode))
                        },
                        label = {
                            Text(
                                text = stringResource(look?.labelRes ?: R.string.map_look_night),
                                fontSize = 10.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                        colors = ChipDefaults.chipColors(
                            backgroundColor = if (if (night) look == null else look == mapLook)
                                MaterialTheme.colors.primary.copy(alpha = 0.3f)
                            else Color.DarkGray,
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LookSwitch(stringResource(R.string.house_numbers), null, showHouseNumbers, onShowHouseNumbersChange)
    }
}

@Composable
private fun LookSwitch(label: String, note: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ToggleChip(
        checked = checked,
        onCheckedChange = onChange,
        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        secondaryLabel = note?.let { { Text(it, fontSize = 9.sp, color = Color.Gray, maxLines = 2) } },
        toggleControl = { Switch(checked = checked) },
        modifier = Modifier.fillMaxWidth().then(if (note == null) Modifier.height(40.dp) else Modifier),
        colors = ToggleChipDefaults.toggleChipColors(
            checkedStartBackgroundColor = Color.Transparent,
            checkedEndBackgroundColor = Color.Transparent,
        ),
    )
}

// ── Tab 4: Points of interest ─────────────────────────────────────────────────

/** Sections that open and close, each with its checkboxes; at the end the way back to the default. */
@Composable
private fun PoiTab(shown: Set<PoiType>, onChange: (Set<PoiType>) -> Unit) {
    var open by remember { mutableStateOf<PoiSection?>(null) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
        Text(stringResource(R.string.pois_label), fontSize = 11.sp, color = Color.White)
        Text(stringResource(R.string.pois_note), fontSize = 9.sp, color = Color.Gray, textAlign = TextAlign.Center)
        PoiSection.entries.forEach { section ->
            Spacer(Modifier.height(4.dp))
            Chip(
                onClick = { open = section.takeIf { it != open } },
                label = { Text(stringResource(section.labelRes), fontSize = 11.sp, maxLines = 1) },
                secondaryLabel = {
                    Text(
                        stringResource(R.string.pois_count, section.types.count { it in shown }, section.types.size),
                        fontSize = 9.sp, color = Color.Gray,
                    )
                },
                icon = {
                    Icon(
                        if (section == open) androidx.compose.material.icons.Icons.Rounded.Remove
                        else androidx.compose.material.icons.Icons.Rounded.Add,
                        contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colors.primary,
                    )
                },
                colors = ChipDefaults.chipColors(backgroundColor = Color.DarkGray),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().height(40.dp),
            )
            if (section == open) section.types.forEach { type ->
                ToggleChip(
                    checked = type in shown,
                    onCheckedChange = { on -> onChange(if (on) shown + type else shown - type) },
                    label = { Text(stringResource(type.labelRes), fontSize = 11.sp, maxLines = 2) },
                    toggleControl = { Checkbox(checked = type in shown) },
                    modifier = Modifier.fillMaxWidth().height(36.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 8.dp),
                    colors = ToggleChipDefaults.toggleChipColors(
                        checkedStartBackgroundColor = Color.Transparent,
                        checkedEndBackgroundColor = Color.Transparent,
                        uncheckedStartBackgroundColor = Color.Transparent,
                        uncheckedEndBackgroundColor = Color.Transparent,
                    ),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Chip(
            onClick = { onChange(PoiType.DEFAULT) },
            enabled = shown != PoiType.DEFAULT,
            label = { Text(stringResource(R.string.pois_default), fontSize = 11.sp, maxLines = 1) },
            secondaryLabel = { Text(stringResource(R.string.pois_default_note), fontSize = 9.sp, maxLines = 1) },
            colors = ChipDefaults.chipColors(backgroundColor = MaterialTheme.colors.primary.copy(alpha = 0.3f)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            modifier = Modifier.fillMaxWidth().height(40.dp),
        )
        Spacer(Modifier.height(16.dp))
    }
}

// ── Tab 4: Units + GPS source ─────────────────────────────────────────────────

@Composable
private fun OstatniTab(
    config: AppConfig,
    onConfigChange: (AppConfig) -> Unit,
    reaction: com.askew137.gcwatch.wear.ui.HeadingReaction,
    onReactionChange: (com.askew137.gcwatch.wear.ui.HeadingReaction) -> Unit,
    ambientGpsSeconds: Int,
    onAmbientGpsSecondsChange: (Int) -> Unit,
    serviceTimeoutMinutes: Int,
    onServiceTimeoutChange: (Int) -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Units.entries.forEach { units ->
                Chip(
                    onClick = { onConfigChange(config.copy(units = units)) },
                    label = {
                        Text(
                            text = stringResource(if (units == Units.METRIC) R.string.units_metric else R.string.units_imperial),
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    colors = ChipDefaults.chipColors(
                        backgroundColor = if (config.units == units)
                            MaterialTheme.colors.primary.copy(alpha = 0.3f)
                        else Color.DarkGray,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Spacer(Modifier.height(8.dp))
        // Compass mode: full rate also with the display off (battery).
        val compassContext = androidx.compose.ui.platform.LocalContext.current
        var forceCompass by remember {
            mutableStateOf(com.askew137.gcwatch.wear.ui.UiPrefs.forceCompassAccuracy(compassContext))
        }
        ToggleChip(
            checked = forceCompass,
            onCheckedChange = {
                forceCompass = it
                com.askew137.gcwatch.wear.ui.UiPrefs.setForceCompassAccuracy(compassContext, it)
            },
            label = { Text(stringResource(R.string.force_compass_label), fontSize = 11.sp, maxLines = 3) },
            secondaryLabel = { Text(stringResource(R.string.force_compass_note), fontSize = 9.sp, color = Color.Gray, maxLines = 2) },
            toggleControl = { Switch(checked = forceCompass) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        // Cone reaction: three positions (fast / normal / frugal), shown from slow to fast.
        val reactions = com.askew137.gcwatch.wear.ui.HeadingReaction.entries.reversed() // ECO, NORMAL, FAST
        Text(stringResource(R.string.reaction_label, stringResource(reaction.labelRes)), fontSize = 11.sp, color = Color.White)
        InlineSlider(
            value = reactions.indexOf(reaction).toFloat(),
            onValueChange = { onReactionChange(reactions[it.toInt().coerceIn(0, reactions.lastIndex)]) },
            increaseIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Add, stringResource(R.string.cd_faster), Modifier.size(18.dp)) },
            decreaseIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Remove, stringResource(R.string.cd_slower), Modifier.size(18.dp)) },
            valueRange = 0f..2f,
            steps = 1,
        )
        Spacer(Modifier.height(6.dp))
        // GPS interval while ambient: 0 s (nonstop) .. 60 s.
        val minS = com.askew137.gcwatch.wear.ui.UiPrefs.AMBIENT_GPS_MIN_S
        val maxS = com.askew137.gcwatch.wear.ui.UiPrefs.AMBIENT_GPS_MAX_S
        val stepS = com.askew137.gcwatch.wear.ui.UiPrefs.AMBIENT_GPS_STEP_S
        Text(
            if (ambientGpsSeconds == 0) stringResource(R.string.ambient_gps_nonstop)
            else stringResource(R.string.ambient_gps_label, ambientGpsSeconds),
            fontSize = 11.sp, color = Color.White, textAlign = TextAlign.Center,
        )
        InlineSlider(
            value = ambientGpsSeconds.toFloat(),
            onValueChange = { onAmbientGpsSecondsChange((Math.round(it / stepS) * stepS).coerceIn(minS, maxS)) },
            increaseIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Add, stringResource(R.string.cd_less_often), Modifier.size(18.dp)) },
            decreaseIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Remove, stringResource(R.string.cd_more_often), Modifier.size(18.dp)) },
            valueRange = minS.toFloat()..maxS.toFloat(),
            steps = (maxS - minS) / stepS - 1,
        )
        Spacer(Modifier.height(6.dp))
        // How long the navigation service (GPS in the background) may run with the app not opened.
        val choices = com.askew137.gcwatch.wear.ui.UiPrefs.SERVICE_TIMEOUT_CHOICES_MIN
        val idx = choices.indexOf(serviceTimeoutMinutes).coerceAtLeast(0)
        Text(
            when (serviceTimeoutMinutes) {
                0 -> stringResource(R.string.service_unlimited)
                30 -> stringResource(R.string.service_timeout_half_hour)
                else -> stringResource(R.string.service_timeout_label, serviceTimeoutMinutes / 60)
            },
            fontSize = 11.sp, color = Color.White,
        )
        InlineSlider(
            value = idx.toFloat(),
            onValueChange = { onServiceTimeoutChange(choices[it.toInt().coerceIn(0, choices.lastIndex)]) },
            increaseIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Add, stringResource(R.string.cd_longer), Modifier.size(18.dp)) },
            decreaseIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Remove, stringResource(R.string.cd_sooner), Modifier.size(18.dp)) },
            valueRange = 0f..(choices.lastIndex).toFloat(),
            steps = choices.size - 2,
        )
        Text(stringResource(R.string.service_timeout_note), fontSize = 9.sp, color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        val langContext = androidx.compose.ui.platform.LocalContext.current
        var language by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(com.askew137.gcwatch.wear.ui.AppLanguage.current(langContext))
        }
        Text(stringResource(R.string.language_title), fontSize = 11.sp, color = Color.White)
        com.askew137.gcwatch.wear.ui.AppLanguage.TAGS.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tag ->
                    Chip(
                        onClick = {
                            language = tag
                            (langContext as? android.app.Activity)?.let { com.askew137.gcwatch.wear.ui.AppLanguage.set(it, tag) }
                        },
                        label = {
                            Text(
                                text = stringResource(
                                    when (tag) {
                                        "cs" -> R.string.language_cs
                                        "en" -> R.string.language_en
                                        "de" -> R.string.language_de
                                        else -> R.string.language_system
                                    }
                                ),
                                fontSize = 10.sp, maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                        colors = ChipDefaults.chipColors(
                            backgroundColor = if (language == tag) MaterialTheme.colors.primary.copy(alpha = 0.3f) else Color.DarkGray,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.version_label, com.askew137.gcwatch.wear.BuildConfig.VERSION_NAME),
            fontSize = 10.sp,
            color = Color.Gray,
        )
        Spacer(Modifier.height(6.dp))
    }
}
