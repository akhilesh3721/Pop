package com.example.model

import androidx.compose.runtime.Immutable

/**
 * Normalized screen coordinates in [0f, 1f] so window geometry adapts cleanly
 * across phones, foldables, tablets, and orientation changes.
 */
@Immutable
data class NormalizedBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val widthFraction: Float get() = (right - left).coerceIn(MIN_SIZE_FRACTION, 1f)
    val heightFraction: Float get() = (bottom - top).coerceIn(MIN_SIZE_FRACTION, 1f)

    fun sanitized(): NormalizedBounds {
        val w = (right - left).coerceIn(MIN_SIZE_FRACTION, 1f)
        val h = (bottom - top).coerceIn(MIN_SIZE_FRACTION, 1f)
        val l = left.coerceIn(0f, 1f - w)
        val t = top.coerceIn(0f, 1f - h)
        return NormalizedBounds(l, t, l + w, t + h)
    }

    companion object {
        const val MIN_SIZE_FRACTION = 0.28f

        val DEFAULT_CENTER_POPUP = NormalizedBounds(
            left = 0.10f,
            top = 0.14f,
            right = 0.90f,
            bottom = 0.72f
        )
    }
}

enum class LaunchMode(val label: String) {
    FREEFORM("Pop-Up Window"),
    SPLIT_ADJACENT("Split Screen")
}

enum class PairLayoutMode(val label: String) {
    POPUP_PLUS_MAIN("Pop-Up + Main"),
    TOP_BOTTOM("Top / Bottom"),
    LEFT_RIGHT("Left / Right"),
    CASCADE_FLOAT("Cascading Float")
}

enum class AppFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    USER("User"),
    SYSTEM("System")
}

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

@Immutable
data class WindowPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val bounds: NormalizedBounds,
    val isBuiltIn: Boolean = true
)

object BuiltInPresets {
    val all: List<WindowPreset> = listOf(
        WindowPreset(
            id = "center_pop",
            name = "Center Pop",
            subtitle = "Balanced floating card",
            bounds = NormalizedBounds(0.08f, 0.15f, 0.92f, 0.75f)
        ),
        WindowPreset(
            id = "mini_float",
            name = "Mini Float",
            subtitle = "Compact top-right overlay",
            bounds = NormalizedBounds(0.32f, 0.08f, 0.96f, 0.50f)
        ),
        WindowPreset(
            id = "pip_corner",
            name = "Corner PiP",
            subtitle = "Bottom-right quick peek",
            bounds = NormalizedBounds(0.38f, 0.48f, 0.96f, 0.88f)
        ),
        WindowPreset(
            id = "top_half",
            name = "Top Half",
            subtitle = "Upper floating split",
            bounds = NormalizedBounds(0.03f, 0.05f, 0.97f, 0.49f)
        ),
        WindowPreset(
            id = "bottom_half",
            name = "Bottom Half",
            subtitle = "Lower thumb-reach deck",
            bounds = NormalizedBounds(0.03f, 0.51f, 0.97f, 0.94f)
        ),
        WindowPreset(
            id = "tall_side",
            name = "Side Strip",
            subtitle = "Right companion pane",
            bounds = NormalizedBounds(0.34f, 0.08f, 0.97f, 0.90f)
        )
    )

    fun findById(id: String): WindowPreset? = all.firstOrNull { it.id == id }
}

/**
 * Lightweight, Compose-@Immutable app metadata. Icons are loaded lazily off-thread via AppIconCache
 * to keep memory usage minimal and list scrolling at 60/120 FPS.
 */
@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystemApp: Boolean,
    val targetSdkVersion: Int,
    val isExplicitlyResizable: Boolean
)

@Immutable
data class AppPairConfig(
    val id: String,
    val name: String,
    val primaryPackage: String,
    val secondaryPackage: String,
    val layoutMode: PairLayoutMode
)

@Immutable
data class ActivePoppedApp(
    val packageName: String,
    val activityName: String?,
    val label: String,
    val bounds: NormalizedBounds
)

@Immutable
data class SystemWindowStatus(
    val androidVersionRelease: String,
    val apiLevel: Int,
    val developerOptionsEnabled: Boolean,
    val freeformSupportEnabled: Boolean,
    val forceResizableEnabled: Boolean,
    val nonResizableMultiWindowEnabled: Boolean,
    val deviceSupportsFreeformFeature: Boolean,
    val isRunningInMultiWindowNow: Boolean,
    val overlayPermissionGranted: Boolean
) {
    val activeFlagCount: Int
        get() = listOf(
            freeformSupportEnabled,
            forceResizableEnabled,
            nonResizableMultiWindowEnabled
        ).count { it }

    val isFullyReady: Boolean
        get() = (freeformSupportEnabled || deviceSupportsFreeformFeature) && forceResizableEnabled
}

sealed interface LaunchResult {
    data class Success(val appLabel: String, val mode: LaunchMode, val freeformFlagsActive: Boolean) : LaunchResult
    data class Failure(val message: String) : LaunchResult
}
