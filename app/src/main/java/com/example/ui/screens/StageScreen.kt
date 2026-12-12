package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppPairConfig
import com.example.model.BuiltInPresets
import com.example.model.InstalledAppInfo
import com.example.model.LaunchMode
import com.example.model.NormalizedBounds
import com.example.model.PairLayoutMode
import com.example.model.WindowPreset
import com.example.ui.PopFrameUiState
import com.example.ui.components.AppIconImage
import com.example.ui.components.InteractiveWindowStage
import com.example.ui.components.MiniPresetGlyph
import com.example.ui.components.PairPreviewGlyph
import com.example.ui.components.bouncyClickable
import kotlin.math.roundToInt

@Composable
fun StageScreen(
    uiState: PopFrameUiState,
    onBoundsChange: (NormalizedBounds) -> Unit,
    onSaveBounds: () -> Unit,
    onClearTargetApp: () -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (WindowPreset) -> Unit,
    onTestLaunchTargetApp: (InstalledAppInfo, NormalizedBounds) -> Unit,
    onCreateAppPair: (String, InstalledAppInfo, InstalledAppInfo, PairLayoutMode) -> Unit,
    onLaunchAppPair: (AppPairConfig) -> Unit,
    onDeleteAppPair: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showPairDialog by remember { mutableStateOf(false) }

    val screenAspect = (uiState.screenWidthPx.toFloat() / uiState.screenHeightPx.coerceAtLeast(1).toFloat())
        .coerceIn(0.45f, 1.25f)
    val cleanBounds = uiState.stageBounds.sanitized()
    val pxW = (cleanBounds.widthFraction * uiState.screenWidthPx).roundToInt()
    val pxH = (cleanBounds.heightFraction * uiState.screenHeightPx).roundToInt()
    val pxX = (cleanBounds.left * uiState.screenWidthPx).roundToInt()
    val pxY = (cleanBounds.top * uiState.screenHeightPx).roundToInt()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "stage_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.stage_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.stage_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Active target app chip (when customizing a specific app's bounds)
        uiState.stageTargetApp?.let { targetApp ->
            item(key = "target_app_banner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        AppIconImage(
                            packageName = targetApp.packageName,
                            contentDescription = targetApp.label,
                            size = 36.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Customizing ${targetApp.label}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "This window frame applies whenever you launch this app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        IconButton(
                            onClick = onClearTargetApp,
                            modifier = Modifier.testTag("clear_stage_target_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Switch back to default frame",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        // Interactive Canvas Stage + Telemetry
        item(key = "interactive_stage_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    InteractiveWindowStage(
                        bounds = cleanBounds,
                        onBoundsChange = onBoundsChange,
                        screenAspectRatio = screenAspect,
                        previewLabel = uiState.stageTargetApp?.label ?: "Pop-Up Frame",
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .fillMaxWidth(0.74f)
                    )

                    // Precision Coordinate Readout Bar (JetBrains Mono)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TelemetryChip(
                            label = "SIZE",
                            value = "${pxW}×${pxH}px",
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryChip(
                            label = "OFFSET",
                            value = "${pxX}, ${pxY}",
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryChip(
                            label = "RATIO",
                            value = "${(cleanBounds.widthFraction * 100).roundToInt()}%×${(cleanBounds.heightFraction * 100).roundToInt()}%",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Snap Presets Row
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(BuiltInPresets.all, key = { "snap_${it.id}" }) { preset ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .bouncyClickable { onBoundsChange(preset.bounds) }
                                    .testTag("stage_snap_${preset.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    MiniPresetGlyph(bounds = preset.bounds, active = false, width = 18.dp, height = 26.dp)
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }

                    // Action Buttons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onSaveBounds,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_stage_bounds_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.stageTargetApp != null) "Save for App" else stringResource(R.string.save_default_frame)
                            )
                        }

                        FilledTonalButton(
                            onClick = { showSavePresetDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("save_custom_preset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.save_preset_action))
                        }
                    }

                    // Quick Test Launch button if target app selected or pinned app exists
                    val testCandidate = uiState.stageTargetApp ?: uiState.pinnedApps.firstOrNull() ?: uiState.allApps.firstOrNull()
                    if (testCandidate != null) {
                        OutlinedButton(
                            onClick = { onTestLaunchTargetApp(testCandidate, cleanBounds) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_launch_stage_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Test Frame with ${testCandidate.label}")
                        }
                    }
                }
            }
        }

        // Saved Custom Presets List
        if (uiState.settings.customPresets.isNotEmpty()) {
            item(key = "custom_presets_header") {
                Text(
                    text = "Saved Custom Presets",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(uiState.settings.customPresets, key = { "cp_${it.id}" }) { preset ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onBoundsChange(preset.bounds) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        MiniPresetGlyph(bounds = preset.bounds, active = true)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = preset.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteCustomPreset(preset) },
                            modifier = Modifier.testTag("delete_preset_${preset.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete preset ${preset.name}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Multi-Window App Pairs Section
        item(key = "app_pairs_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_pairs_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Open two apps together in tiled or cascading windows",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showPairDialog = true },
                    enabled = uiState.allApps.size >= 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("create_app_pair_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Pair")
                }
            }
        }

        if (uiState.settings.savedPairs.isEmpty()) {
            item(key = "empty_pairs") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewAgenda,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Create a multi-window pair (like Notes + Browser) to launch both floating side-by-side in one tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.settings.savedPairs, key = { it.id }) { pair ->
                val app1 = uiState.allApps.firstOrNull { it.packageName == pair.primaryPackage }
                val app2 = uiState.allApps.firstOrNull { it.packageName == pair.secondaryPackage }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .bouncyClickable(pressedScale = 0.98f) { onLaunchAppPair(pair) }
                        .testTag("app_pair_card_${pair.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        PairPreviewGlyph(layoutMode = pair.layoutMode, active = true)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pair.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${app1?.label ?: pair.primaryPackage} + ${app2?.label ?: pair.secondaryPackage} • ${pair.layoutMode.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onLaunchAppPair(pair) },
                            modifier = Modifier.testTag("launch_pair_${pair.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Launch ${pair.name}",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onDeleteAppPair(pair.id) },
                            modifier = Modifier.testTag("delete_pair_${pair.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete ${pair.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item(key = "stage_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showSavePresetDialog) {
        SavePresetDialog(
            onDismiss = { showSavePresetDialog = false },
            onSave = { name ->
                showSavePresetDialog = false
                onSaveCustomPreset(name)
            }
        )
    }

    if (showPairDialog && uiState.allApps.size >= 2) {
        CreateAppPairDialog(
            apps = uiState.allApps,
            onDismiss = { showPairDialog = false },
            onCreate = { name, appA, appB, layout ->
                showPairDialog = false
                onCreateAppPair(name, appA, appB, layout)
            }
        )
    }
}

@Composable
private fun TelemetryChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SavePresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Window Preset") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Preset name") },
                placeholder = { Text("e.g., Video Float, Study Pane") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preset_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(name) },
                modifier = Modifier.testTag("confirm_save_preset_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun CreateAppPairDialog(
    apps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onCreate: (String, InstalledAppInfo, InstalledAppInfo, PairLayoutMode) -> Unit
) {
    var pairName by remember { mutableStateOf("") }
    var selectedFirst by remember { mutableStateOf(apps.first()) }
    var selectedSecond by remember { mutableStateOf(apps.getOrElse(1) { apps.first() }) }
    var selectedLayout by remember { mutableStateOf(PairLayoutMode.POPUP_PLUS_MAIN) }
    var pickingSlot by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Multi-Window Pair") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (pickingSlot != null) {
                    Text(
                        text = if (pickingSlot == 1) "Choose Window 1 App" else "Choose Window 2 App",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyColumn(modifier = Modifier.height(240.dp)) {
                        items(apps, key = { "pick_${it.packageName}" }) { app ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (pickingSlot == 1) selectedFirst = app else selectedSecond = app
                                        pickingSlot = null
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                AppIconImage(packageName = app.packageName, contentDescription = app.label, size = 32.dp)
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = pairName,
                        onValueChange = { pairName = it },
                        label = { Text("Pair name (optional)") },
                        placeholder = { Text("${selectedFirst.label} + ${selectedSecond.label}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AppSlotSelector(
                        slotLabel = "Window 1",
                        app = selectedFirst,
                        onClick = { pickingSlot = 1 }
                    )
                    AppSlotSelector(
                        slotLabel = "Window 2",
                        app = selectedSecond,
                        onClick = { pickingSlot = 2 }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Arrangement",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PairLayoutMode.entries.forEach { layout ->
                            val active = selectedLayout == layout
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedLayout = layout }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    PairPreviewGlyph(layoutMode = layout, active = active)
                                    Text(
                                        text = layout.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (pickingSlot == null) {
                Button(
                    onClick = { onCreate(pairName, selectedFirst, selectedSecond, selectedLayout) },
                    colors = ButtonDefaults.buttonColors()
                ) {
                    Text("Save Pair")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (pickingSlot != null) pickingSlot = null else onDismiss()
            }) {
                Text(if (pickingSlot != null) "Back" else "Cancel")
            }
        }
    )
}

@Composable
private fun AppSlotSelector(
    slotLabel: String,
    app: InstalledAppInfo,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            AppIconImage(packageName = app.packageName, contentDescription = app.label, size = 34.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slotLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Change",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
