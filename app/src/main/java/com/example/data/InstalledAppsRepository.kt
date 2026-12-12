package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsRepository(private val context: Context) {

    suspend fun loadLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        }

        val seenPackages = HashSet<String>()
        resolveInfos
            .asSequence()
            .filter { info ->
                val pkg = info.activityInfo?.packageName ?: return@filter false
                pkg != context.packageName && seenPackages.add(pkg)
            }
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val appInfo = activityInfo.applicationInfo
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                    .ifEmpty { activityInfo.packageName }
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()

                // Apps targeting API 24+ default to resizable unless explicitly locked;
                // apps targeting API 36+ on large screens are forced resizable by the platform.
                val likelyResizable = appInfo.targetSdkVersion >= Build.VERSION_CODES.N

                InstalledAppInfo(
                    packageName = activityInfo.packageName,
                    activityName = activityInfo.name,
                    label = label,
                    icon = icon,
                    isSystemApp = isSystem,
                    targetSdkVersion = appInfo.targetSdkVersion,
                    isExplicitlyResizable = likelyResizable
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
