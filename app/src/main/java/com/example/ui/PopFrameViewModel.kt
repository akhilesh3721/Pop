package com.example.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InstalledAppsRepository
import com.example.data.PopFramePreferencesRepository
import com.example.data.PopFrameSettings
import com.example.model.ActivePoppedApp
import com.example.model.AppFilter
import com.example.model.AppPairConfig
import com.example.model.BuiltInPresets
import com.example.model.InstalledAppInfo
import com.example.model.LaunchMode
import com.example.model.LaunchResult
import com.example.model.NormalizedBounds
import com.example.model.PairLayoutMode
import com.example.model.SystemWindowStatus
import com.example.model.ThemePreference
import com.example.model.WindowPreset
import com.example.shizuku.ShizukuBridge
import com.example.shizuku.ShizukuStatus
import com.example.system.FloatingBubbleService
import com.example.system.FloatingBubbleStore
import com.example.system.SamsungPopupWindowService
import com.example.system.SystemWindowDiagnostics
import com.example.system.WindowLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PopFrameUiState(
    val isLoadingApps: Boolean = true,
    val allApps: List<InstalledAppInfo> = emptyList(),
    val filteredApps: List<InstalledAppInfo> = emptyList(),
    val pinnedApps: List<InstalledAppInfo> = emptyList(),
    val allPresets: List<WindowPreset> = BuiltInPresets.all,
    val activeBubbles: List<ActivePoppedApp> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val settings: PopFrameSettings = PopFrameSettings(),
    val systemStatus: SystemWindowStatus? = null,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val stageBounds: NormalizedBounds = BuiltInPresets.all.first().bounds,
    val stageTargetAppPackage: String? = null,
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400
) {
    val stageTargetApp: InstalledAppInfo?
        get() = stageTargetAppPackage?.let { pkg -> allApps.firstOrNull { it.packageName == pkg } }

    fun effectiveBoundsFor(packageName: String): NormalizedBounds {
        return settings.perAppBounds[packageName] ?: settings.defaultBounds
    }
}

sealed interface PopFrameEvent {
    data class ShowMessage(
        val message: String,
        val actionLabel: String? = null,
        val goToSetup: Boolean = false
    ) : PopFrameEvent

    data object NavigateToStage : PopFrameEvent
}

class PopFrameViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val appsRepository = InstalledAppsRepository(appContext)
    private val prefsRepository = PopFramePreferencesRepository(appContext)

    private val allAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedFilterFlow = MutableStateFlow(AppFilter.ALL)

    private val _uiState = MutableStateFlow(PopFrameUiState())
    val uiState: StateFlow<PopFrameUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<PopFrameEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PopFrameEvent> = _events.asSharedFlow()

    private var hasInitializedStageBounds = false

    init {
        ShizukuBridge.initialize(appContext)
        refreshSystemDiagnostics()
        loadInstalledApps()
        observeCombinedState()
        observeShizukuStatus()
    }

    private fun observeShizukuStatus() {
        viewModelScope.launch {
            ShizukuBridge.status.collect { status ->
                _uiState.update { it.copy(shizukuStatus = status) }
            }
        }
    }

    /**
     * Performs all list filtering, pinning, and preset merging on Dispatchers.Default
     * so the main Compose UI thread only receives ready-to-render immutable snapshots.
     */
    private fun observeCombinedState() {
        viewModelScope.launch {
            combine(
                allAppsFlow,
                prefsRepository.settingsFlow,
                searchQueryFlow,
                selectedFilterFlow,
                FloatingBubbleStore.activeApps
            ) { apps, settings, query, filter, bubbles ->
                val pinnedSet = settings.pinnedPackages
                val pinned = apps.filter { it.packageName in pinnedSet }
                val cleanQuery = query.trim().lowercase()
                val filtered = apps.filter { app ->
                    val matchesFilter = when (filter) {
                        AppFilter.ALL -> true
                        AppFilter.PINNED -> app.packageName in pinnedSet
                        AppFilter.USER -> !app.isSystemApp
                        AppFilter.SYSTEM -> app.isSystemApp
                    }
                    val matchesQuery = cleanQuery.isEmpty() ||
                        app.label.lowercase().contains(cleanQuery) ||
                        app.packageName.lowercase().contains(cleanQuery)
                    matchesFilter && matchesQuery
                }
                CombinedSnapshot(
                    allApps = apps,
                    filteredApps = filtered,
                    pinnedApps = pinned,
                    allPresets = BuiltInPresets.all + settings.customPresets,
                    settings = settings,
                    searchQuery = query,
                    selectedFilter = filter,
                    activeBubbles = bubbles
                )
            }
                .flowOn(Dispatchers.Default)
                .collect { snap ->
                    _uiState.update { current ->
                        val updatedStageBounds = if (!hasInitializedStageBounds) {
                            hasInitializedStageBounds = true
                            snap.settings.defaultBounds
                        } else {
                            current.stageBounds
                        }
                        current.copy(
                            allApps = snap.allApps,
                            filteredApps = snap.filteredApps,
                            pinnedApps = snap.pinnedApps,
                            allPresets = snap.allPresets,
                            settings = snap.settings,
                            searchQuery = snap.searchQuery,
                            selectedFilter = snap.selectedFilter,
                            activeBubbles = snap.activeBubbles,
                            stageBounds = updatedStageBounds
                        )
                    }
                }
        }
    }

    private data class CombinedSnapshot(
        val allApps: List<InstalledAppInfo>,
        val filteredApps: List<InstalledAppInfo>,
        val pinnedApps: List<InstalledAppInfo>,
        val allPresets: List<WindowPreset>,
        val settings: PopFrameSettings,
        val searchQuery: String,
        val selectedFilter: AppFilter,
        val activeBubbles: List<ActivePoppedApp>
    )

    fun loadInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = appsRepository.loadLaunchableApps()
            val screen = WindowLauncher.getScreenSizePx(appContext)
            allAppsFlow.value = apps
            _uiState.update {
                it.copy(
                    isLoadingApps = false,
                    screenWidthPx = screen.width,
                    screenHeightPx = screen.height
                )
            }
        }
    }

    fun refreshSystemDiagnostics(isInMultiWindow: Boolean = false) {
        val status = SystemWindowDiagnostics.inspect(appContext, isInMultiWindow)
        val shizuku = ShizukuBridge.refreshStatus(appContext)
        val screen = WindowLauncher.getScreenSizePx(appContext)
        _uiState.update {
            it.copy(
                systemStatus = status,
                shizukuStatus = shizuku,
                screenWidthPx = screen.width,
                screenHeightPx = screen.height
            )
        }
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun selectFilter(filter: AppFilter) {
        selectedFilterFlow.value = filter
    }

    fun selectPreset(preset: WindowPreset) {
        viewModelScope.launch {
            prefsRepository.selectPreset(preset)
            _uiState.update {
                if (it.stageTargetAppPackage == null) {
                    it.copy(stageBounds = preset.bounds)
                } else {
                    it
                }
            }
        }
    }

    fun setLaunchMode(mode: LaunchMode) {
        viewModelScope.launch {
            prefsRepository.setDefaultLaunchMode(mode)
        }
    }

    fun setFloatingBubbleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setFloatingBubbleEnabled(enabled)
            if (!enabled) {
                FloatingBubbleService.hideAllBubbles(appContext)
            }
        }
    }

    fun setUseShizukuPopupForApps(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setUseShizukuPopupForApps(enabled)
        }
    }

    fun requestShizukuPermission() {
        val ok = ShizukuBridge.requestPermission()
        if (!ok) {
            _events.tryEmit(PopFrameEvent.ShowMessage("Start Shizuku via Wireless Debugging first"))
        }
    }

    fun enableSystemFlagsViaShizuku() {
        viewModelScope.launch {
            _events.emit(PopFrameEvent.ShowMessage("Applying force-resizable flags via Shizuku…"))
            val ok = ShizukuBridge.enableSystemFlags(appContext)
            refreshSystemDiagnostics()
            if (ok) {
                _events.emit(PopFrameEvent.ShowMessage("All 3 Force-Resizable & Freeform flags enabled!"))
            } else {
                _events.emit(PopFrameEvent.ShowMessage("Could not apply flags. Check Shizuku connection."))
            }
        }
    }

    fun openWebPopup(title: String, url: String) {
        if (!SystemWindowDiagnostics.canDrawOverlays(appContext)) {
            _events.tryEmit(PopFrameEvent.ShowMessage("Allow 'Display over other apps' first"))
            SystemWindowDiagnostics.openOverlayPermissionSettings(appContext)
            return
        }
        val ok = SamsungPopupWindowService.openWebPopup(appContext, title, url)
        if (ok) {
            _events.tryEmit(PopFrameEvent.ShowMessage("Opened $title in always-on-top pop-up"))
        } else {
            _events.tryEmit(PopFrameEvent.ShowMessage("Could not open floating pop-up window"))
        }
    }

    fun openNotesPopup() {
        if (!SystemWindowDiagnostics.canDrawOverlays(appContext)) {
            _events.tryEmit(PopFrameEvent.ShowMessage("Allow 'Display over other apps' first"))
            SystemWindowDiagnostics.openOverlayPermissionSettings(appContext)
            return
        }
        SamsungPopupWindowService.openQuickNotesPopup(appContext)
        _events.tryEmit(PopFrameEvent.ShowMessage("Opened Quick Notes always-on-top window"))
    }

    fun closeSamsungPopup() {
        SamsungPopupWindowService.closePopup(appContext)
        _events.tryEmit(PopFrameEvent.ShowMessage("Closed active pop-up window"))
    }

    fun launchAppInSamsungPopup(app: InstalledAppInfo) {
        if (!SystemWindowDiagnostics.canDrawOverlays(appContext)) {
            _events.tryEmit(PopFrameEvent.ShowMessage("Allow 'Display over other apps' first"))
            SystemWindowDiagnostics.openOverlayPermissionSettings(appContext)
            return
        }
        if (ShizukuBridge.refreshStatus(appContext) != ShizukuStatus.READY) {
            _events.tryEmit(PopFrameEvent.ShowMessage("Connect Shizuku in the Pop-Ups tab to run any app always-on-top"))
            return
        }
        SamsungPopupWindowService.openShizukuAppPopup(
            context = appContext,
            packageName = app.packageName,
            activityName = app.activityName,
            label = app.label
        )
        _events.tryEmit(PopFrameEvent.ShowMessage("Popped ${app.label} in Samsung-style always-on-top window"))
    }

    fun resumePoppedBubble(app: ActivePoppedApp) {
        val result = WindowLauncher.resumePoppedApp(appContext, app)
        if (result is LaunchResult.Failure) {
            _events.tryEmit(PopFrameEvent.ShowMessage(result.message))
        }
    }

    fun dismissPoppedBubble(packageName: String) {
        FloatingBubbleService.removeBubble(appContext, packageName)
    }

    fun hideAllBubbles() {
        FloatingBubbleService.hideAllBubbles(appContext)
        _events.tryEmit(PopFrameEvent.ShowMessage("Hidden floating resume bubbles"))
    }

    fun tileActiveBubbles(layoutMode: PairLayoutMode = PairLayoutMode.POPUP_PLUS_MAIN) {
        val active = _uiState.value.activeBubbles
        if (active.size < 2) {
            _events.tryEmit(PopFrameEvent.ShowMessage("Pop at least 2 apps to keep both open simultaneously"))
            return
        }
        val result = WindowLauncher.tileActivePair(
            context = appContext,
            first = active[0],
            second = active[1],
            layoutMode = layoutMode
        )
        handleLaunchResult(result)
    }

    fun launchDualAppsSimultaneously(
        topPopUpApp: InstalledAppInfo,
        bottomMainApp: InstalledAppInfo,
        layoutMode: PairLayoutMode = PairLayoutMode.POPUP_PLUS_MAIN
    ) {
        val result = WindowLauncher.launchAppPair(
            context = appContext,
            primaryApp = topPopUpApp,
            secondaryApp = bottomMainApp,
            layoutMode = layoutMode,
            showFloatingBubble = _uiState.value.settings.floatingBubbleEnabled
        )
        handleLaunchResult(result)
    }

    fun cycleThemePreference() {
        val current = _uiState.value.settings.themePreference
        val next = when (current) {
            ThemePreference.DARK -> ThemePreference.LIGHT
            ThemePreference.LIGHT -> ThemePreference.SYSTEM
            ThemePreference.SYSTEM -> ThemePreference.DARK
        }
        viewModelScope.launch {
            prefsRepository.setThemePreference(next)
        }
    }

    fun togglePinned(packageName: String) {
        viewModelScope.launch {
            prefsRepository.togglePinnedPackage(packageName)
        }
    }

    fun updateStageBounds(bounds: NormalizedBounds) {
        _uiState.update { it.copy(stageBounds = bounds.sanitized()) }
    }

    fun openAppInStageEditor(app: InstalledAppInfo) {
        val existing = _uiState.value.effectiveBoundsFor(app.packageName)
        _uiState.update {
            it.copy(
                stageTargetAppPackage = app.packageName,
                stageBounds = existing
            )
        }
        _events.tryEmit(PopFrameEvent.NavigateToStage)
    }

    fun clearStageTargetApp() {
        _uiState.update {
            it.copy(
                stageTargetAppPackage = null,
                stageBounds = it.settings.defaultBounds
            )
        }
    }

    fun saveStageBounds() {
        val state = _uiState.value
        val bounds = state.stageBounds.sanitized()
        viewModelScope.launch {
            val targetPkg = state.stageTargetAppPackage
            if (targetPkg != null) {
                prefsRepository.setAppCustomBounds(targetPkg, bounds)
                val appName = state.stageTargetApp?.label ?: targetPkg
                _events.emit(PopFrameEvent.ShowMessage("Saved custom window frame for $appName"))
            } else {
                prefsRepository.updateDefaultBounds(bounds)
                _events.emit(PopFrameEvent.ShowMessage("Updated default pop-up window frame"))
            }
        }
    }

    fun resetAppCustomBounds(packageName: String, label: String) {
        viewModelScope.launch {
            prefsRepository.setAppCustomBounds(packageName, null)
            _events.emit(PopFrameEvent.ShowMessage("$label now uses default window geometry"))
        }
    }

    fun saveCustomPreset(name: String) {
        val bounds = _uiState.value.stageBounds.sanitized()
        viewModelScope.launch {
            prefsRepository.addCustomPreset(name, bounds)
            _events.emit(PopFrameEvent.ShowMessage("Saved preset \"${name.trim().ifEmpty { "Custom Frame" }}\""))
        }
    }

    fun deleteCustomPreset(preset: WindowPreset) {
        if (preset.isBuiltIn) return
        viewModelScope.launch {
            prefsRepository.deleteCustomPreset(preset.id)
            _events.emit(PopFrameEvent.ShowMessage("Removed preset \"${preset.name}\""))
        }
    }

    fun launchApp(
        app: InstalledAppInfo,
        overrideMode: LaunchMode? = null,
        overrideBounds: NormalizedBounds? = null
    ) {
        val state = _uiState.value
        val mode = overrideMode ?: state.settings.defaultLaunchMode

        // When Shizuku is connected + overlay granted + enabled, use true always-on-top Samsung Pop-Up!
        if (mode == LaunchMode.FREEFORM &&
            overrideBounds == null &&
            state.settings.useShizukuPopupForApps &&
            state.shizukuStatus == ShizukuStatus.READY &&
            SystemWindowDiagnostics.canDrawOverlays(appContext)
        ) {
            SamsungPopupWindowService.openShizukuAppPopup(
                context = appContext,
                packageName = app.packageName,
                activityName = app.activityName,
                label = app.label
            )
            _events.tryEmit(PopFrameEvent.ShowMessage("Popped ${app.label} (Always-On-Top via Shizuku)"))
            return
        }

        val bounds = overrideBounds ?: state.effectiveBoundsFor(app.packageName)
        val result = WindowLauncher.launchApp(
            context = appContext,
            packageName = app.packageName,
            activityName = app.activityName,
            appLabel = app.label,
            bounds = bounds,
            mode = mode,
            showFloatingBubble = state.settings.floatingBubbleEnabled
        )
        handleLaunchResult(result)
    }

    fun pinShortcutToHome(app: InstalledAppInfo) {
        val state = _uiState.value
        val bounds = state.effectiveBoundsFor(app.packageName)
        val ok = WindowLauncher.pinPopUpShortcutToHome(
            context = appContext,
            app = app,
            bounds = bounds,
            mode = state.settings.defaultLaunchMode
        )
        viewModelScope.launch {
            if (ok) {
                _events.emit(PopFrameEvent.ShowMessage("Requested home shortcut for ${app.label}"))
            } else {
                _events.emit(PopFrameEvent.ShowMessage("Your launcher does not support pinned shortcuts"))
            }
        }
    }

    fun saveAppPair(
        name: String,
        primaryApp: InstalledAppInfo,
        secondaryApp: InstalledAppInfo,
        layoutMode: PairLayoutMode
    ) {
        val cleanName = name.trim().ifEmpty { "${primaryApp.label} + ${secondaryApp.label}" }
        val pair = AppPairConfig(
            id = "pair_${System.currentTimeMillis()}",
            name = cleanName,
            primaryPackage = primaryApp.packageName,
            secondaryPackage = secondaryApp.packageName,
            layoutMode = layoutMode
        )
        viewModelScope.launch {
            prefsRepository.addAppPair(pair)
            _events.emit(PopFrameEvent.ShowMessage("Saved app pair \"$cleanName\""))
        }
    }

    fun deleteAppPair(pairId: String) {
        viewModelScope.launch {
            prefsRepository.deleteAppPair(pairId)
        }
    }

    fun launchAppPair(pair: AppPairConfig) {
        val state = _uiState.value
        val apps = state.allApps
        val primary = apps.firstOrNull { it.packageName == pair.primaryPackage }
        val secondary = apps.firstOrNull { it.packageName == pair.secondaryPackage }
        if (primary == null || secondary == null) {
            _events.tryEmit(PopFrameEvent.ShowMessage("One of the paired apps is no longer installed"))
            return
        }
        val result = WindowLauncher.launchAppPair(
            context = appContext,
            primaryApp = primary,
            secondaryApp = secondary,
            layoutMode = pair.layoutMode,
            showFloatingBubble = state.settings.floatingBubbleEnabled
        )
        handleLaunchResult(result)
    }

    fun emitMessage(message: String) {
        _events.tryEmit(PopFrameEvent.ShowMessage(message))
    }

    private fun handleLaunchResult(result: LaunchResult) {
        when (result) {
            is LaunchResult.Success -> {
                if (result.mode == LaunchMode.FREEFORM && !result.freeformFlagsActive) {
                    _events.tryEmit(
                        PopFrameEvent.ShowMessage(
                            message = "Launched ${result.appLabel}. Enable Freeform in Setup if it opened fullscreen.",
                            actionLabel = "Setup",
                            goToSetup = true
                        )
                    )
                } else {
                    _events.tryEmit(
                        PopFrameEvent.ShowMessage("Popped ${result.appLabel}")
                    )
                }
            }
            is LaunchResult.Failure -> {
                _events.tryEmit(PopFrameEvent.ShowMessage(result.message))
            }
        }
    }
}
