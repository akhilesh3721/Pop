package com.example.system

import android.app.Activity
import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.R
import com.example.model.SystemWindowStatus

object SystemWindowDiagnostics {

    const val COMBINED_ADB_COMMAND =
        "adb shell \"settings put global force_resizable_activities 1 && settings put global enable_freeform_support 1 && settings put global enable_non_resizable_multi_window 1\""

    const val ADB_FORCE_RESIZABLE = "adb shell settings put global force_resizable_activities 1"
    const val ADB_ENABLE_FREEFORM = "adb shell settings put global enable_freeform_support 1"
    const val ADB_NON_RESIZABLE_MW = "adb shell settings put global enable_non_resizable_multi_window 1"

    fun inspect(context: Context, isInMultiWindowNow: Boolean = false): SystemWindowStatus {
        val resolver = context.contentResolver

        val devEnabled = readGlobalInt(resolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) == 1
        val freeformEnabled = readGlobalInt(resolver, "enable_freeform_support") == 1
        val forceResizableEnabled = readGlobalInt(resolver, "force_resizable_activities") == 1
        val nonResizableMwEnabled = readGlobalInt(resolver, "enable_non_resizable_multi_window") == 1

        val hasFreeformFeature =
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
        val canDrawOverlays = Settings.canDrawOverlays(context)

        return SystemWindowStatus(
            androidVersionRelease = Build.VERSION.RELEASE ?: "Android",
            apiLevel = Build.VERSION.SDK_INT,
            developerOptionsEnabled = devEnabled,
            freeformSupportEnabled = freeformEnabled,
            forceResizableEnabled = forceResizableEnabled,
            nonResizableMultiWindowEnabled = nonResizableMwEnabled,
            deviceSupportsFreeformFeature = hasFreeformFeature,
            isRunningInMultiWindowNow = isInMultiWindowNow,
            overlayPermissionGranted = canDrawOverlays
        )
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun openOverlayPermissionSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
    }

    private fun readGlobalInt(
        resolver: android.content.ContentResolver,
        key: String
    ): Int = runCatching {
        Settings.Global.getInt(resolver, key, 0)
    }.getOrDefault(0)

    fun openDeveloperOptions(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            openAboutPhone(context)
        }
    }

    fun openAboutPhone(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /**
     * Prompts the Android 13+ system dialog to add PopFrame's Quick Settings Tile directly.
     */
    fun requestAddQuickSettingsTile(
        context: Context,
        onResult: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult("Pull down Quick Settings, tap Edit, and drag 'Pop-Up App' into your tiles.")
            return
        }
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager == null) {
            onResult("Open Quick Settings edit mode to add the Pop-Up App tile.")
            return
        }
        val component = ComponentName(context, PopUpTileService::class.java)
        val icon = Icon.createWithResource(context, R.drawable.ic_tile_popframe)
        val label = context.getString(R.string.tile_label)
        runCatching {
            statusBarManager.requestAddTileService(
                component,
                label,
                icon,
                context.mainExecutor
            ) { resultCode ->
                val msg = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "Pop-Up App tile added to Quick Settings!"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "Pop-Up App tile is already in your Quick Settings."
                    else ->
                        "Tile request dismissed. You can add it anytime from Quick Settings."
                }
                onResult(msg)
            }
        }.onFailure {
            onResult("Open Quick Settings edit mode to add the Pop-Up App tile.")
        }
    }

    fun isActivityInMultiWindow(context: Context): Boolean {
        return (context as? Activity)?.isInMultiWindowMode == true
    }
}
