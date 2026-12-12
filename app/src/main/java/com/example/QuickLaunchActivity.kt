package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.InstalledAppsRepository
import com.example.data.PopFramePreferencesRepository
import com.example.data.PopFrameSettings
import com.example.model.BuiltInPresets
import com.example.model.InstalledAppInfo
import com.example.model.LaunchMode
import com.example.model.LaunchResult
import com.example.model.NormalizedBounds
import com.example.system.WindowLauncher
import com.example.ui.components.AppIconImage
import com.example.ui.components.MiniPresetGlyph
import com.example.ui.theme.PopFrameTheme
import kotlinx.coroutines.flow.first

/**
 * Translucent quick-launcher activity serving two flows:
 * 1. Pinned Home Screen Pop-Up Shortcut: immediately launches the target app in freeform bounds and closes.
 * 2. Quick Settings Tile: opens a compact translucent overlay sheet so the user can pop open any app over their current screen.
 */
class QuickLaunchActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Direct shortcut launch path
        val targetPackage = intent?.getStringExtra(EXTRA_PACKAGE_NAME)
        if (!targetPackage.isNullOrBlank()) {
            val activityName = intent.getStringExtra(EXTRA_ACTIVITY_NAME)
            val label = intent.getStringExtra(EXTRA_APP_LABEL) ?: targetPackage
            val bounds = NormalizedBounds(
                left = intent.getFloatExtra(EXTRA_LEFT, NormalizedBounds.DEFAULT_CENTER_POPUP.left),
                top = intent.getFloatExtra(EXTRA_TOP, NormalizedBounds.DEFAULT_CENTER_POPUP.top),
                right = intent.getFloatExtra(EXTRA_RIGHT, NormalizedBounds.DEFAULT_CENTER_POPUP.right),
                bottom = intent.getFloatExtra(EXTRA_BOTTOM, NormalizedBounds.DEFAULT_CENTER_POPUP.bottom)
            ).sanitized()
            val mode = intent.getStringExtra(EXTRA_MODE)?.let {
                runCatching { LaunchMode.valueOf(it) }.getOrNull()
            } ?: LaunchMode.FREEFORM

            val result = WindowLauncher.launchApp(
                context = this,
                packageName = targetPackage,
                activityName = activityName,
                appLabel = label,
                bounds = bounds,
                mode = mode
            )
            if (result is LaunchResult.Failure) {
                Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
            }
            finish()
            return
        }

        // Quick Settings Tile interactive overlay picker
        enableEdgeToEdge()
        val appsRepo = InstalledAppsRepository(applicationContext)
        val prefsRepo = PopFramePreferencesRepository(applicationContext)

        setContent {
            PopFrameTheme(darkTheme = true) {
                QuickLaunchOverlaySheet(
                    appsRepository = appsRepo,
                    prefsRepository = prefsRepo,
                    onLaunch = { app, bounds, mode, showBubble ->
                        val result = WindowLauncher.launchApp(
                            context = this@QuickLaunchActivity,
                            packageName = app.packageName,
                            activityName = app.activityName,
                            appLabel = app.label,
                            bounds = bounds,
                            mode = mode,
                            showFloatingBubble = showBubble
                        )
                        if (result is LaunchResult.Failure) {
                            Toast.makeText(this@QuickLaunchActivity, result.message, Toast.LENGTH_SHORT).show()
                        }
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    companion object {
        const val ACTION_QUICK_POPUP = "com.aistudio.popframe.ACTION_QUICK_POPUP"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_ACTIVITY_NAME = "extra_activity_name"
        const val EXTRA_APP_LABEL = "extra_app_label"
        const val EXTRA_LEFT = "extra_left"
        const val EXTRA_TOP = "extra_top"
        const val EXTRA_RIGHT = "extra_right"
        const val EXTRA_BOTTOM = "extra_bottom"
        const val EXTRA_MODE = "extra_mode"
    }
}

@Composable
private fun QuickLaunchOverlaySheet(
    appsRepository: InstalledAppsRepository,
    prefsRepository: PopFramePreferencesRepository,
    onLaunch: (InstalledAppInfo, NormalizedBounds, LaunchMode, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var settings by remember { mutableStateOf(PopFrameSettings()) }
    var isLoading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var selectedBounds by remember { mutableStateOf(BuiltInPresets.all.first().bounds) }
    var selectedPresetId by remember { mutableStateOf(BuiltInPresets.all.first().id) }

    LaunchedEffect(Unit) {
        val loadedSettings = prefsRepository.settingsFlow.first()
        settings = loadedSettings
        selectedBounds = loadedSettings.defaultBounds
        selectedPresetId = loadedSettings.activePresetId
        apps = appsRepository.loadLaunchableApps()
        isLoading = false
    }

    val sortedApps = remember(apps, settings.pinnedPackages, query) {
        val q = query.trim().lowercase()
        apps.filter { q.isEmpty() || it.label.lowercase().contains(q) }
            .sortedByDescending { it.packageName in settings.pinnedPackages }
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.quick_launch_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.quick_launch_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("quick_launch_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close quick launcher"
                        )
                    }
                }

                // Preset selector strip
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BuiltInPresets.all + settings.customPresets, key = { it.id }) { preset ->
                        val active = preset.id == selectedPresetId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedPresetId = preset.id
                                    selectedBounds = preset.bounds
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                MiniPresetGlyph(bounds = preset.bounds, active = active, width = 16.dp, height = 24.dp)
                                Text(text = preset.name, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Quick filter apps…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (isLoading) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        items(sortedApps, key = { it.packageName }) { app ->
                            val appBounds = settings.perAppBounds[app.packageName] ?: selectedBounds
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onLaunch(
                                            app,
                                            appBounds,
                                            settings.defaultLaunchMode,
                                            settings.floatingBubbleEnabled
                                        )
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                AppIconImage(
                                    packageName = app.packageName,
                                    contentDescription = app.label,
                                    size = 44.dp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
