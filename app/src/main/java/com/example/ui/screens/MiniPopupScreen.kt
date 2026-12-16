package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shizuku.ShizukuBridge
import com.example.shizuku.ShizukuStatus
import com.example.system.SystemWindowDiagnostics
import com.example.ui.PopFrameUiState
import com.example.ui.components.bouncyClickable

private data class MiniWebPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val icon: ImageVector
)

private val BuiltInMiniWebApps = listOf(
    MiniWebPreset("youtube", "YouTube", "Floating video player", "https://m.youtube.com", Icons.Rounded.PlayCircle),
    MiniWebPreset("google", "Google", "Quick floating search", "https://www.google.com", Icons.Rounded.Search),
    MiniWebPreset("maps", "Maps", "Live floating directions", "https://maps.google.com", Icons.Rounded.Map),
    MiniWebPreset("wikipedia", "Wikipedia", "Instant reference pane", "https://en.m.wikipedia.org", Icons.Rounded.MenuBook),
    MiniWebPreset("reddit", "Reddit", "Floating feed & threads", "https://www.reddit.com", Icons.Rounded.Forum)
)

@Composable
fun MiniPopupScreen(
    uiState: PopFrameUiState,
    onOpenWebPopup: (title: String, url: String) -> Unit,
    onOpenNotesPopup: () -> Unit,
    onCloseActivePopup: () -> Unit,
    onToggleUseShizukuForApps: (Boolean) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onEnableFlagsViaShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val overlayGranted = uiState.systemStatus?.overlayPermissionGranted == true
    val shizukuStatus = uiState.shizukuStatus
    var customUrl by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "mini_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Samsung-Style Pop-Ups",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "True always-on-top floating windows with drag bar, opacity slider, corner resize & bubble minimize — never closes when you tap behind it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Overlay permission prompt if not granted yet
        if (!overlayGranted) {
            item(key = "overlay_needed_banner") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow Display Over Other Apps",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Required once so floating pop-up windows stay pinned over fullscreen apps & games.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { SystemWindowDiagnostics.openOverlayPermissionSettings(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("mini_grant_overlay_button")
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }
        }

        // Section 1: Shizuku True Any-App Always-On-Top Engine (No Root)
        item(key = "shizuku_card") {
            ShizukuEngineCard(
                shizukuStatus = shizukuStatus,
                useShizukuForApps = uiState.settings.useShizukuPopupForApps,
                onToggleUseShizuku = onToggleUseShizukuForApps,
                onOpenShizukuOrStore = { ShizukuBridge.openShizukuAppOrStore(context) },
                onRequestPermission = onRequestShizukuPermission,
                onEnableFlagsNow = onEnableFlagsViaShizuku,
                onRefresh = onRefreshShizuku
            )
        }

        // Section 2: Zero-Setup Always-On-Top Floating Web & Mini Tools
        item(key = "mini_web_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Instant Floating Mini Apps",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Zero root & zero Shizuku — stays always on top over any app",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onCloseActivePopup,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("close_active_samsung_popup_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Close", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Custom URL / Quick Search Launcher
        item(key = "custom_url_launcher") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it },
                        placeholder = { Text("Enter any site or search (e.g. chatgpt.com)") },
                        leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                if (customUrl.isNotBlank()) {
                                    onOpenWebPopup(customUrl.trim().take(18), customUrl.trim())
                                }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_popup_url_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                val target = customUrl.trim().ifEmpty { "https://www.google.com" }
                                val title = if (customUrl.isBlank()) "Mini Browser" else customUrl.trim().take(16)
                                onOpenWebPopup(title, target)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("open_custom_web_popup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pop Over Apps")
                        }

                        FilledTonalButton(
                            onClick = onOpenNotesPopup,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("open_quick_notes_popup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Notes")
                        }
                    }
                }
            }
        }

        // Built-in 1-tap Floating Web Presets (2-column grid layout inside LazyColumn)
        item(key = "mini_web_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BuiltInMiniWebApps.chunked(2).forEach { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowItems.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .bouncyClickable { onOpenWebPopup(preset.title, preset.url) }
                                    .testTag("mini_web_${preset.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                    ) {
                                        Icon(
                                            imageVector = preset.icon,
                                            contentDescription = preset.title,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item(key = "mini_tips") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        text = "Samsung Pop-Up Controls Guide",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "• Drag the top cyan bar to move anywhere\n• Tap the top bar to open Back, Opacity slider, Keyboard, Bubble & Expand\n• Drag the bottom-right coral corner (◢) to resize live\n• Tap − to shrink to a floating bubble without losing your page or video",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "mini_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ShizukuEngineCard(
    shizukuStatus: ShizukuStatus,
    useShizukuForApps: Boolean,
    onToggleUseShizuku: (Boolean) -> Unit,
    onOpenShizukuOrStore: () -> Unit,
    onRequestPermission: () -> Unit,
    onEnableFlagsNow: () -> Unit,
    onRefresh: () -> Unit
) {
    val isReady = shizukuStatus == ShizukuStatus.READY
    val accent = if (isReady) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shizuku_engine_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shizuku Any-App Mode (No Root)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Status: ${shizukuStatus.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_shizuku_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Shizuku status",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = when (shizukuStatus) {
                    ShizukuStatus.NOT_INSTALLED ->
                        "Install free Shizuku (uses Android Wireless Debugging, no root) to run ANY installed app inside a true always-on-top Samsung pop-up window."
                    ShizukuStatus.NOT_RUNNING ->
                        "Open Shizuku and tap Start via Wireless Debugging, then return here to unlock always-on-top pop-up windows for every app."
                    ShizukuStatus.PERMISSION_REQUIRED ->
                        "Shizuku is running! Tap Authorize below so PopFrame can launch any app in a true always-on-top pop-up window."
                    ShizukuStatus.READY ->
                        "Connected! Launching apps in Pop-Up mode can now open them inside a true always-on-top Samsung-style window over fullscreen apps."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (shizukuStatus) {
                ShizukuStatus.NOT_INSTALLED, ShizukuStatus.NOT_RUNNING -> {
                    Button(
                        onClick = onOpenShizukuOrStore,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("open_shizuku_button")
                    ) {
                        Text(
                            if (shizukuStatus == ShizukuStatus.NOT_INSTALLED) "Get Shizuku App" else "Open Shizuku to Start"
                        )
                    }
                }
                ShizukuStatus.PERMISSION_REQUIRED -> {
                    Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("authorize_shizuku_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Authorize PopFrame")
                    }
                }
                ShizukuStatus.READY -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Always-On-Top Window for Apps",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Use Samsung pop-up overlay when tapping apps on Launch tab",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useShizukuForApps,
                            onCheckedChange = onToggleUseShizuku,
                            modifier = Modifier.testTag("toggle_shizuku_apps_switch")
                        )
                    }

                    FilledTonalButton(
                        onClick = onEnableFlagsNow,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("shizuku_enable_flags_button")
                    ) {
                        Text("1-Tap Enable All Force-Resizable Flags")
                    }
                }
            }
        }
    }
}
