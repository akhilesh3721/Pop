package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BuildCircle
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.LaunchMode
import com.example.model.ThemePreference
import com.example.system.SystemWindowDiagnostics
import com.example.ui.PopFrameEvent
import com.example.ui.PopFrameViewModel
import com.example.ui.screens.LaunchScreen
import com.example.ui.screens.MiniPopupScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.StageScreen
import com.example.ui.theme.PopFrameTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PopFrameApp()
        }
    }
}

private enum class PopFrameDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    LAUNCH(
        route = "launch",
        labelRes = R.string.nav_launch,
        selectedIcon = Icons.Rounded.Apps,
        unselectedIcon = Icons.Outlined.Apps
    ),
    MINI_POP(
        route = "mini_pop",
        labelRes = R.string.nav_mini_pop,
        selectedIcon = Icons.Rounded.PictureInPictureAlt,
        unselectedIcon = Icons.Outlined.PictureInPictureAlt
    ),
    STAGE(
        route = "stage",
        labelRes = R.string.nav_stage,
        selectedIcon = Icons.Rounded.DashboardCustomize,
        unselectedIcon = Icons.Outlined.DashboardCustomize
    ),
    SETUP(
        route = "setup",
        labelRes = R.string.nav_setup,
        selectedIcon = Icons.Rounded.BuildCircle,
        unselectedIcon = Icons.Outlined.BuildCircle
    )
}

@Composable
fun PopFrameApp(
    viewModel: PopFrameViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val darkTheme = when (uiState.settings.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    // Re-check live Android Settings.Global, Overlay, and Shizuku status on return
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemDiagnostics(
            isInMultiWindow = SystemWindowDiagnostics.isActivityInMultiWindow(context)
        )
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PopFrameEvent.NavigateToStage -> navigateTo(PopFrameDestination.STAGE.route)
                is PopFrameEvent.ShowMessage -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = event.actionLabel,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed && event.goToSetup) {
                        navigateTo(PopFrameDestination.SETUP.route)
                    }
                }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: PopFrameDestination.LAUNCH.route

    PopFrameTheme(darkTheme = darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            PopFrameDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            PopFrameDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = PopFrameDestination.LAUNCH.route,
                            enterTransition = {
                                fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200))
                            },
                            exitTransition = { fadeOut(tween(150)) },
                            popEnterTransition = {
                                fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200))
                            },
                            popExitTransition = { fadeOut(tween(150)) },
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                        ) {
                            composable(PopFrameDestination.LAUNCH.route) {
                                LaunchScreen(
                                    uiState = uiState,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onFilterSelect = viewModel::selectFilter,
                                    onPresetSelect = viewModel::selectPreset,
                                    onLaunchModeChange = viewModel::setLaunchMode,
                                    onToggleFloatingBubble = viewModel::setFloatingBubbleEnabled,
                                    onResumeActiveBubble = viewModel::resumePoppedBubble,
                                    onDismissActiveBubble = viewModel::dismissPoppedBubble,
                                    onTileActiveBubbles = viewModel::tileActiveBubbles,
                                    onHideAllBubbles = viewModel::hideAllBubbles,
                                    onLaunchDualApps = viewModel::launchDualAppsSimultaneously,
                                    onCycleTheme = viewModel::cycleThemePreference,
                                    onRefreshApps = viewModel::loadInstalledApps,
                                    onLaunchApp = { app, mode -> viewModel.launchApp(app, overrideMode = mode) },
                                    onLaunchSamsungPopup = viewModel::launchAppInSamsungPopup,
                                    onTogglePin = { viewModel.togglePinned(it.packageName) },
                                    onCustomizeBounds = viewModel::openAppInStageEditor,
                                    onResetAppBounds = { viewModel.resetAppCustomBounds(it.packageName, it.label) },
                                    onPinHomeShortcut = viewModel::pinShortcutToHome,
                                    onGoToSetup = { navigateTo(PopFrameDestination.SETUP.route) }
                                )
                            }
                            composable(PopFrameDestination.MINI_POP.route) {
                                MiniPopupScreen(
                                    uiState = uiState,
                                    onOpenWebPopup = viewModel::openWebPopup,
                                    onOpenNotesPopup = viewModel::openNotesPopup,
                                    onCloseActivePopup = viewModel::closeSamsungPopup,
                                    onToggleUseShizukuForApps = viewModel::setUseShizukuPopupForApps,
                                    onRequestShizukuPermission = viewModel::requestShizukuPermission,
                                    onEnableFlagsViaShizuku = viewModel::enableSystemFlagsViaShizuku,
                                    onRefreshShizuku = {
                                        viewModel.refreshSystemDiagnostics(
                                            isInMultiWindow = SystemWindowDiagnostics.isActivityInMultiWindow(context)
                                        )
                                    }
                                )
                            }
                            composable(PopFrameDestination.STAGE.route) {
                                StageScreen(
                                    uiState = uiState,
                                    onBoundsChange = viewModel::updateStageBounds,
                                    onSaveBounds = viewModel::saveStageBounds,
                                    onClearTargetApp = viewModel::clearStageTargetApp,
                                    onSaveCustomPreset = viewModel::saveCustomPreset,
                                    onDeleteCustomPreset = viewModel::deleteCustomPreset,
                                    onTestLaunchTargetApp = { app, bounds ->
                                        viewModel.launchApp(
                                            app = app,
                                            overrideMode = LaunchMode.FREEFORM,
                                            overrideBounds = bounds
                                        )
                                    },
                                    onCreateAppPair = viewModel::saveAppPair,
                                    onLaunchAppPair = viewModel::launchAppPair,
                                    onDeleteAppPair = viewModel::deleteAppPair
                                )
                            }
                            composable(PopFrameDestination.SETUP.route) {
                                SetupScreen(
                                    uiState = uiState,
                                    onRefreshDiagnostics = {
                                        viewModel.refreshSystemDiagnostics(
                                            isInMultiWindow = SystemWindowDiagnostics.isActivityInMultiWindow(context)
                                        )
                                    },
                                    onShowMessage = viewModel::emitMessage
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
