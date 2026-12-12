package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SystemWindowStatus
import com.example.system.SystemWindowDiagnostics
import com.example.ui.PopFrameUiState

@Composable
fun SetupScreen(
    uiState: PopFrameUiState,
    onRefreshDiagnostics: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val status = uiState.systemStatus

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Banner with generated spatial window illustration
        item(key = "setup_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_freeform_hero_1797096706673),
                    contentDescription = "Floating spatial Android windows illustration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xEE0B101B),
                                    Color(0xAA0B101B),
                                    Color(0x220B101B)
                                )
                            )
                        )
                )
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF00D1FF).copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color(0xFF00D1FF).copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "Android ${status?.androidVersionRelease ?: "OS"} • API ${status?.apiLevel ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA6ECFF),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onRefreshDiagnostics()
                                onShowMessage("Refreshed live system window flags")
                            },
                            modifier = Modifier.testTag("refresh_diagnostics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh system status",
                                tint = Color.White
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.setup_hero_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.setup_hero_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        // Live Android Global Flags Inspector
        item(key = "live_diagnostics") {
            LiveDiagnosticsCard(
                status = status,
                onOpenOverlaySettings = {
                    SystemWindowDiagnostics.openOverlayPermissionSettings(context)
                }
            )
        }

        // Step-by-Step Activator Card (Zero Root Required)
        item(key = "activator_steps") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeveloperMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Enable Force-Resizable (No Root)",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    SetupStepRow(
                        number = "1",
                        title = "Unlock Developer Options",
                        body = if (status?.developerOptionsEnabled == true) {
                            "Already unlocked on this device."
                        } else {
                            "Open About Phone and tap Build Number 7 times to unlock Developer Options."
                        },
                        done = status?.developerOptionsEnabled == true
                    )

                    SetupStepRow(
                        number = "2",
                        title = "Enable 3 Window Switches",
                        body = "Scroll to the bottom of Developer Options (Apps section) and turn ON: \"Force activities to be resizable\", \"Enable freeform windows\", and \"Enable non-resizable in multi window\".",
                        done = status?.isFullyReady == true
                    )

                    SetupStepRow(
                        number = "3",
                        title = "Reboot Once & Launch",
                        body = "Restart your phone after toggling freeform support so Android's WindowManager activates floating pop-up frames for every app.",
                        done = false
                    )

                    SetupStepRow(
                        number = "4",
                        title = "Keep Both Apps Open Together (No Root)",
                        body = "On Android without root, tapping a fullscreen app pushes a pop-up behind it. Use 'Keep 2 Open' on the Launch tab or tap ⊞ in the floating bubble tray to open BOTH apps as non-overlapping freeform windows so you can interact with both at once.",
                        done = false
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                val opened = SystemWindowDiagnostics.openDeveloperOptions(context)
                                if (!opened) {
                                    onShowMessage("Open Settings > System > Developer Options")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_dev_options_button")
                        ) {
                            Text(stringResource(R.string.open_dev_options))
                        }
                    }

                    if (status?.developerOptionsEnabled != true) {
                        OutlinedButton(
                            onClick = { SystemWindowDiagnostics.openAboutPhone(context) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_about_phone_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.open_about_phone))
                        }
                    }
                }
            }
        }

        // Quick Settings Tile Integration Card
        item(key = "qs_tile_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddBox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "System-Wide Quick Settings Tile",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Text(
                        text = "Pull down the notification shade from inside ANY app and tap \"Pop-Up App\" to open a floating overlay picker immediately—without needing intrusive screen-overlay permissions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = {
                            SystemWindowDiagnostics.requestAddQuickSettingsTile(context) { result ->
                                onShowMessage(result)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_qs_tile_button")
                    ) {
                        Text(stringResource(R.string.add_qs_tile_action))
                    }
                }
            }
        }

        // Power User ADB / Wireless Debugging Commands
        item(key = "adb_commands_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Instant ADB / Wireless Unlock",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Text(
                        text = "Prefer a 1-line command via ADB or Wireless Debugging? Run this to enable all three force-resizable flags at once:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = SystemWindowDiagnostics.COMBINED_ADB_COMMAND,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            SystemWindowDiagnostics.copyToClipboard(
                                context,
                                "PopFrame ADB Command",
                                SystemWindowDiagnostics.COMBINED_ADB_COMMAND
                            )
                            onShowMessage(context.getString(R.string.copied_to_clipboard))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("copy_adb_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.copy_adb_command))
                    }
                }
            }
        }

        item(key = "setup_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LiveDiagnosticsCard(
    status: SystemWindowStatus?,
    onOpenOverlaySettings: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Live System Flag Inspector",
                style = MaterialTheme.typography.titleLarge
            )

            FlagStatusRow(
                title = "Floating Resume Bubble Overlay",
                flagKey = "SYSTEM_ALERT_WINDOW",
                enabled = status?.overlayPermissionGranted == true
            )
            FlagStatusRow(
                title = "Force Activities to be Resizable",
                flagKey = "force_resizable_activities",
                enabled = status?.forceResizableEnabled == true
            )
            FlagStatusRow(
                title = "Freeform Window Support",
                flagKey = "enable_freeform_support",
                enabled = status?.freeformSupportEnabled == true || status?.deviceSupportsFreeformFeature == true
            )
            FlagStatusRow(
                title = "Non-Resizable Multi-Window",
                flagKey = "enable_non_resizable_multi_window",
                enabled = status?.nonResizableMultiWindowEnabled == true
            )
            FlagStatusRow(
                title = "Developer Options Unlocked",
                flagKey = "development_settings_enabled",
                enabled = status?.developerOptionsEnabled == true
            )

            if (status?.overlayPermissionGranted != true) {
                FilledTonalButton(
                    onClick = onOpenOverlaySettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("setup_allow_overlay_button")
                ) {
                    Text("Allow Floating Resume Bubble Overlay")
                }
            }
        }
    }
}

@Composable
private fun FlagStatusRow(
    title: String,
    flagKey: String,
    enabled: Boolean
) {
    val accent = if (enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
    val badgeBg = if (enabled) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val badgeText = if (enabled) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = if (enabled) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (enabled) "$title active" else "$title inactive",
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = flagKey,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeBg
        ) {
            Text(
                text = if (enabled) "ACTIVE" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                color = badgeText,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun SetupStepRow(
    number: String,
    title: String,
    body: String,
    done: Boolean
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primaryContainer
                )
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelLarge,
                color = if (done) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
