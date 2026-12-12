package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ActivePoppedApp
import com.example.model.AppFilter
import com.example.model.InstalledAppInfo
import com.example.model.LaunchMode
import com.example.model.PairLayoutMode
import com.example.model.SystemWindowStatus
import com.example.model.ThemePreference
import com.example.model.WindowPreset
import com.example.system.SystemWindowDiagnostics
import com.example.ui.PopFrameUiState
import com.example.ui.components.AppIconImage
import com.example.ui.components.MiniPresetGlyph
import com.example.ui.components.PairPreviewGlyph
import com.example.ui.components.bouncyClickable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LaunchScreen(
    uiState: PopFrameUiState,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (AppFilter) -> Unit,
    onPresetSelect: (WindowPreset) -> Unit,
    onLaunchModeChange: (LaunchMode) -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onResumeActiveBubble: (ActivePoppedApp) -> Unit,
    onDismissActiveBubble: (String) -> Unit,
    onTileActiveBubbles: () -> Unit,
    onHideAllBubbles: () -> Unit,
    onLaunchDualApps: (InstalledAppInfo, InstalledAppInfo, PairLayoutMode) -> Unit,
    onCycleTheme: () -> Unit,
    onRefreshApps: () -> Unit,
    onLaunchApp: (InstalledAppInfo, LaunchMode?) -> Unit,
    onLaunchSamsungPopup: (InstalledAppInfo) -> Unit,
    onTogglePin: (InstalledAppInfo) -> Unit,
    onCustomizeBounds: (InstalledAppInfo) -> Unit,
    onResetAppBounds: (InstalledAppInfo) -> Unit,
    onPinHomeShortcut: (InstalledAppInfo) -> Unit,
    onGoToSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sheetApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var showDualLaunchDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Notification is optional enhancement; bubble works regardless */ }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header", contentType = "header") {
            LaunchHeader(
                launchMode = uiState.settings.defaultLaunchMode,
                themePreference = uiState.settings.themePreference,
                onLaunchModeChange = onLaunchModeChange,
                onCycleTheme = onCycleTheme,
                onRefreshApps = onRefreshApps
            )
        }

        // Floating Resume Bubble Control Card (solves popped app getting hidden/killed on outside tap)
        item(key = "floating_bubble_card", contentType = "bubble_card") {
            FloatingBubbleControlCard(
                overlayGranted = uiState.systemStatus?.overlayPermissionGranted == true,
                bubbleEnabled = uiState.settings.floatingBubbleEnabled,
                activeBubbles = uiState.activeBubbles,
                onGrantOverlay = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    SystemWindowDiagnostics.openOverlayPermissionSettings(context)
                },
                onToggleEnabled = { enabled ->
                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    onToggleFloatingBubble(enabled)
                },
                onResumeBubble = onResumeActiveBubble,
                onRemoveBubble = onDismissActiveBubble,
                onTileBoth = onTileActiveBubbles,
                onHideAll = onHideAllBubbles
            )
        }

        // 1-Tap No-Root Simultaneous Dual-App Card
        if (uiState.allApps.size >= 2) {
            item(key = "dual_live_card", contentType = "dual_live") {
                DualSimultaneousCard(
                    onOpenDualPicker = { showDualLaunchDialog = true }
                )
            }
        }

        // System Freeform / Force-Resizable Readiness Pill
        uiState.systemStatus?.let { status ->
            item(key = "readiness_card", contentType = "readiness") {
                SystemReadinessBanner(
                    status = status,
                    onOpenSetup = onGoToSetup
                )
            }
        }

        // Pinned Quick Pop-Up Dock
        if (uiState.pinnedApps.isNotEmpty()) {
            item(key = "pinned_dock", contentType = "pinned_dock") {
                PinnedDockSection(
                    pinnedApps = uiState.pinnedApps,
                    perAppBounds = uiState.settings.perAppBounds.keys,
                    onLaunch = { onLaunchApp(it, null) },
                    onConfigure = { sheetApp = it }
                )
            }
        }

        // Window Geometry Presets Strip
        item(key = "presets_strip", contentType = "presets") {
            PresetStripSection(
                presets = uiState.allPresets,
                activePresetId = uiState.settings.activePresetId,
                onSelectPreset = onPresetSelect
            )
        }

        // Search + Filter Chips
        item(key = "search_and_filters", contentType = "search") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.search_apps_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search apps"
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("clear_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_apps_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AppFilter.entries.forEach { filter ->
                        val selected = uiState.selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onFilterSelect(filter) },
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        item(key = "apps_count_header", contentType = "section_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.all_apps_section_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${uiState.filteredApps.size} apps",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (uiState.isLoadingApps) {
            item(key = "loading_apps", contentType = "loading") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        } else if (uiState.filteredApps.isEmpty()) {
            item(key = "empty_apps", contentType = "empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (uiState.selectedFilter == AppFilter.PINNED) {
                                "No pinned apps yet"
                            } else {
                                "No matching apps found"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (uiState.selectedFilter == AppFilter.PINNED) {
                                "Tap the menu icon on any app to pin it to your Quick Pop-Up Dock."
                            } else {
                                "Try clearing your search or switching filters."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = uiState.filteredApps,
                key = { it.packageName },
                contentType = { "app_row" }
            ) { app ->
                val isPinned = app.packageName in uiState.settings.pinnedPackages
                val hasCustomBounds = app.packageName in uiState.settings.perAppBounds
                AppLaunchRowCard(
                    app = app,
                    isPinned = isPinned,
                    hasCustomBounds = hasCustomBounds,
                    defaultMode = uiState.settings.defaultLaunchMode,
                    onLaunch = { onLaunchApp(app, null) },
                    onMoreClick = { sheetApp = app },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(180),
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                )
            }
        }

        item(key = "bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Per-App Actions Bottom Sheet
    sheetApp?.let { selectedApp ->
        val isPinned = selectedApp.packageName in uiState.settings.pinnedPackages
        val hasCustomBounds = selectedApp.packageName in uiState.settings.perAppBounds
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { sheetApp = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    AppIconImage(
                        packageName = selectedApp.packageName,
                        contentDescription = selectedApp.label,
                        size = 48.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedApp.label,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedApp.packageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                SheetActionItem(
                    icon = Icons.Rounded.PictureInPictureAlt,
                    title = "Samsung Pop-Up (Always on Top)",
                    subtitle = "True floating window via Shizuku (never hides when tapping behind)",
                    testTag = "sheet_launch_samsung_popup",
                    onClick = {
                        sheetApp = null
                        onLaunchSamsungPopup(selectedApp)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.OpenInNew,
                    title = "Standard Freeform Pop-Up",
                    subtitle = if (hasCustomBounds) "Uses this app's custom saved geometry" else "Uses Android freeform + floating resume bubble",
                    testTag = "sheet_launch_popup",
                    onClick = {
                        sheetApp = null
                        onLaunchApp(selectedApp, LaunchMode.FREEFORM)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.Splitscreen,
                    title = stringResource(R.string.launch_split_action),
                    subtitle = "Open adjacent alongside current screen",
                    testTag = "sheet_launch_split",
                    onClick = {
                        sheetApp = null
                        onLaunchApp(selectedApp, LaunchMode.SPLIT_ADJACENT)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.customize_bounds_action),
                    subtitle = "Drag & resize an exact per-app window frame",
                    testTag = "sheet_customize_bounds",
                    onClick = {
                        sheetApp = null
                        onCustomizeBounds(selectedApp)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.PushPin,
                    title = stringResource(
                        if (isPinned) R.string.unpin_from_dock_action else R.string.pin_to_dock_action
                    ),
                    subtitle = "Show at top of PopFrame & Quick Settings tile",
                    testTag = "sheet_toggle_pin",
                    onClick = {
                        sheetApp = null
                        onTogglePin(selectedApp)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.AddToHomeScreen,
                    title = stringResource(R.string.add_home_shortcut_action),
                    subtitle = "Create a 1-tap floating launcher icon on Home",
                    testTag = "sheet_add_home_shortcut",
                    onClick = {
                        sheetApp = null
                        onPinHomeShortcut(selectedApp)
                    }
                )
                AnimatedVisibility(visible = hasCustomBounds) {
                    SheetActionItem(
                        icon = Icons.Rounded.RestartAlt,
                        title = stringResource(R.string.reset_bounds_action),
                        subtitle = "Clear custom geometry saved for this app",
                        testTag = "sheet_reset_bounds",
                        onClick = {
                            sheetApp = null
                            onResetAppBounds(selectedApp)
                        }
                    )
                }
            }
        }
    }
    if (showDualLaunchDialog && uiState.allApps.size >= 2) {
        QuickDualLaunchDialog(
            apps = uiState.allApps,
            pinnedPackages = uiState.settings.pinnedPackages,
            onDismiss = { showDualLaunchDialog = false },
            onLaunchBoth = { topApp, bottomApp, layout ->
                showDualLaunchDialog = false
                onLaunchDualApps(topApp, bottomApp, layout)
            }
        )
    }
}

@Composable
private fun DualSimultaneousCard(
    onOpenDualPicker: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .bouncyClickable(onClick = onOpenDualPicker)
            .testTag("dual_simultaneous_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            PairPreviewGlyph(layoutMode = PairLayoutMode.POPUP_PLUS_MAIN, active = true)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Keep 2 Apps Open Together",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "No-root dual freeform: neither app closes or hides when you tap the other",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "Open 2",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingBubbleControlCard(
    overlayGranted: Boolean,
    bubbleEnabled: Boolean,
    activeBubbles: List<ActivePoppedApp>,
    onGrantOverlay: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onResumeBubble: (ActivePoppedApp) -> Unit,
    onRemoveBubble: (String) -> Unit,
    onTileBoth: () -> Unit,
    onHideAll: () -> Unit
) {
    val accent = if (overlayGranted && bubbleEnabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondary
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("floating_bubble_control_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BubbleChart,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.bubble_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (!overlayGranted) {
                            "Show a floating icon to resume popped apps when you tap away"
                        } else if (bubbleEnabled) {
                            "Tap bubble anytime to resume without killing • Drag to × to close"
                        } else {
                            "Turn on to keep a floating resume icon over other apps"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (overlayGranted) {
                    Switch(
                        checked = bubbleEnabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("toggle_floating_bubble_switch")
                    )
                } else {
                    Button(
                        onClick = onGrantOverlay,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("grant_overlay_permission_button")
                    ) {
                        Text(
                            text = stringResource(R.string.bubble_grant_permission),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = activeBubbles.isNotEmpty(),
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(150)) + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Active Bubbles (${activeBubbles.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (activeBubbles.size >= 2) {
                                FilledTonalButton(
                                    onClick = onTileBoth,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(32.dp)
                                        .testTag("tile_active_bubbles_button")
                                ) {
                                    Text(
                                        text = "Keep 2 Open",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            TextButton(
                                onClick = onHideAll,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("hide_all_bubbles_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.bubble_hide_all),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(activeBubbles, key = { "active_${it.packageName}" }) { popped ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .bouncyClickable { onResumeBubble(popped) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                ) {
                                    AppIconImage(
                                        packageName = popped.packageName,
                                        contentDescription = popped.label,
                                        size = 28.dp
                                    )
                                    Text(
                                        text = popped.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(74.dp)
                                    )
                                    IconButton(
                                        onClick = { onRemoveBubble(popped.packageName) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove ${popped.label} bubble",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchHeader(
    launchMode: LaunchMode,
    themePreference: ThemePreference,
    onLaunchModeChange: (LaunchMode) -> Unit,
    onCycleTheme: () -> Unit,
    onRefreshApps: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Freeform & Resizable Window Launcher",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onRefreshApps,
                    modifier = Modifier.testTag("refresh_apps_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh installed apps",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onCycleTheme,
                    modifier = Modifier.testTag("cycle_theme_button")
                ) {
                    val icon = when (themePreference) {
                        ThemePreference.DARK -> Icons.Rounded.DarkMode
                        ThemePreference.LIGHT -> Icons.Rounded.LightMode
                        ThemePreference.SYSTEM -> Icons.Rounded.Contrast
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = "Theme: ${themePreference.label}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Smooth Spring-Animated Segmented Launch Mode Toggle
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            ) {
                val segmentWidth = maxWidth / 2f
                val indicatorOffset by animateDpAsState(
                    targetValue = if (launchMode == LaunchMode.FREEFORM) 0.dp else segmentWidth,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "mode_pill_offset"
                )

                // Sliding active pill
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    LaunchMode.entries.forEach { mode ->
                        val selected = launchMode == mode
                        val contentColor by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(180),
                            label = "mode_text_color"
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onLaunchModeChange(mode) }
                                .testTag("launch_mode_${mode.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = if (mode == LaunchMode.FREEFORM) {
                                    Icons.Rounded.PictureInPictureAlt
                                } else {
                                    Icons.Rounded.Splitscreen
                                },
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = contentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemReadinessBanner(
    status: SystemWindowStatus,
    onOpenSetup: () -> Unit
) {
    val isReady = status.isFullyReady
    val accent = if (isReady) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
    val containerStart = if (isReady) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
    }
    val containerEnd = MaterialTheme.colorScheme.surfaceContainer

    Surface(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(containerStart, containerEnd)))
            .bouncyClickable(onClick = onOpenSetup)
            .testTag("system_readiness_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.2f))
            ) {
                Icon(
                    imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isReady) {
                        "Force-Resizable & Freeform Active"
                    } else {
                        "Freeform Flags: ${status.activeFlagCount}/3 Active"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isReady) {
                        "Android ${status.androidVersionRelease} ready for floating windows"
                    } else {
                        "Tap to enable Force Resizable & Freeform in Developer Options"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Go to Force Setup",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PinnedDockSection(
    pinnedApps: List<InstalledAppInfo>,
    perAppBounds: Set<String>,
    onLaunch: (InstalledAppInfo) -> Unit,
    onConfigure: (InstalledAppInfo) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.pinned_dock_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(
                items = pinnedApps,
                key = { "pin_${it.packageName}" },
                contentType = { "pinned_tile" }
            ) { app ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (app.packageName in perAppBounds) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .animateItem()
                        .width(102.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .bouncyClickable { onLaunch(app) }
                        .testTag("pinned_app_${app.packageName}")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AppIconImage(
                                packageName = app.packageName,
                                contentDescription = app.label,
                                size = 44.dp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { onConfigure(app) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Configure ${app.label}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetStripSection(
    presets: List<WindowPreset>,
    activePresetId: String,
    onSelectPreset: (WindowPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.presets_section_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(
                items = presets,
                key = { it.id },
                contentType = { "preset_chip" }
            ) { preset ->
                val isSelected = preset.id == activePresetId
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    animationSpec = tween(180),
                    label = "preset_bg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    animationSpec = tween(180),
                    label = "preset_border"
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = bgColor,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = borderColor
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .bouncyClickable { onSelectPreset(preset) }
                        .testTag("preset_chip_${preset.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        MiniPresetGlyph(bounds = preset.bounds, active = isSelected)
                        Column {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLaunchRowCard(
    app: InstalledAppInfo,
    isPinned: Boolean,
    hasCustomBounds: Boolean,
    defaultMode: LaunchMode,
    onLaunch: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .bouncyClickable(pressedScale = 0.98f, onClick = onLaunch)
            .testTag("app_card_${app.packageName}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
        ) {
            AppIconImage(
                packageName = app.packageName,
                contentDescription = app.label,
                size = 44.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                if (hasCustomBounds) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Custom Frame",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onLaunch)
                    .testTag("launch_button_${app.packageName}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (defaultMode == LaunchMode.FREEFORM) "Pop" else "Split",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.testTag("more_button_${app.packageName}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${app.label}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    )
}

@Composable
private fun QuickDualLaunchDialog(
    apps: List<InstalledAppInfo>,
    pinnedPackages: Set<String>,
    onDismiss: () -> Unit,
    onLaunchBoth: (InstalledAppInfo, InstalledAppInfo, PairLayoutMode) -> Unit
) {
    val prioritized = remember(apps, pinnedPackages) {
        apps.sortedByDescending { it.packageName in pinnedPackages }
    }
    var topApp by remember { mutableStateOf(prioritized.first()) }
    var bottomApp by remember { mutableStateOf(prioritized.getOrElse(1) { prioritized.first() }) }
    var layout by remember { mutableStateOf(PairLayoutMode.POPUP_PLUS_MAIN) }
    var pickingSlot by remember { mutableStateOf<Int?>(null) }
    var pickerQuery by remember { mutableStateOf("") }

    val filteredPickerApps = remember(prioritized, pickerQuery) {
        val q = pickerQuery.trim().lowercase()
        if (q.isEmpty()) prioritized else prioritized.filter { it.label.lowercase().contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when (pickingSlot) {
                    1 -> "Choose Top Pop-Up App"
                    2 -> "Choose Bottom Main App"
                    else -> "Use 2 Apps Simultaneously"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pickingSlot != null) {
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text("Filter apps…") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(230.dp)) {
                        items(filteredPickerApps, key = { "dual_${it.packageName}" }) { app ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (pickingSlot == 1) topApp = app else bottomApp = app
                                        pickingSlot = null
                                        pickerQuery = ""
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                AppIconImage(
                                    packageName = app.packageName,
                                    contentDescription = app.label,
                                    size = 32.dp
                                )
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
                    Text(
                        text = "Opens both apps in separate non-overlapping freeform windows so tapping one never hides the other.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    DualSlotCard(
                        title = "Top Pop-Up Window",
                        app = topApp,
                        onClick = { pickingSlot = 1 }
                    )
                    DualSlotCard(
                        title = "Bottom Main Window",
                        app = bottomApp,
                        onClick = { pickingSlot = 2 }
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            PairLayoutMode.POPUP_PLUS_MAIN,
                            PairLayoutMode.TOP_BOTTOM,
                            PairLayoutMode.LEFT_RIGHT
                        ).forEach { mode ->
                            val selected = layout == mode
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { layout = mode }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    PairPreviewGlyph(layoutMode = mode, active = selected)
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                    onClick = { onLaunchBoth(topApp, bottomApp, layout) },
                    modifier = Modifier.testTag("confirm_launch_both_button")
                ) {
                    Text("Launch Both")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (pickingSlot != null) {
                    pickingSlot = null
                    pickerQuery = ""
                } else {
                    onDismiss()
                }
            }) {
                Text(if (pickingSlot != null) "Back" else "Cancel")
            }
        }
    )
}

@Composable
private fun DualSlotCard(
    title: String,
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
                    text = title,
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
                text = "Pick",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
