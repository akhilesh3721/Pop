package com.example.system

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.QuickLaunchActivity
import com.example.model.InstalledAppInfo
import com.example.model.LaunchMode
import com.example.model.LaunchResult
import com.example.model.NormalizedBounds
import com.example.model.PairLayoutMode
import kotlin.math.roundToInt

object WindowLauncher {

    private const val KEY_LAUNCH_WINDOWING_MODE = "android.activity.windowingMode"
    private const val WINDOWING_MODE_FREEFORM = 5

    data class ScreenSizePx(val width: Int, val height: Int)

    fun getScreenSizePx(context: Context): ScreenSizePx {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) {
                return ScreenSizePx(bounds.width(), bounds.height())
            }
        }
        val metrics = context.resources.displayMetrics
        return ScreenSizePx(
            width = metrics.widthPixels.coerceAtLeast(720),
            height = metrics.heightPixels.coerceAtLeast(1280)
        )
    }

    fun toPixelRect(context: Context, bounds: NormalizedBounds): Rect {
        val clean = bounds.sanitized()
        val screen = getScreenSizePx(context)
        val left = (clean.left * screen.width).roundToInt().coerceIn(0, screen.width - 100)
        val top = (clean.top * screen.height).roundToInt().coerceIn(0, screen.height - 100)
        val right = (clean.right * screen.width).roundToInt().coerceIn(left + 100, screen.width)
        val bottom = (clean.bottom * screen.height).roundToInt().coerceIn(top + 100, screen.height)
        return Rect(left, top, right, bottom)
    }

    fun launchApp(
        context: Context,
        packageName: String,
        activityName: String?,
        appLabel: String,
        bounds: NormalizedBounds,
        mode: LaunchMode
    ): LaunchResult {
        val pm = context.packageManager
        val intent = if (!activityName.isNullOrBlank()) {
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(packageName, activityName)
            }
        } else {
            pm.getLaunchIntentForPackage(packageName)
        } ?: return LaunchResult.Failure("Could not find a launchable entry for $appLabel.")

        val status = SystemWindowDiagnostics.inspect(context)
        val rect = toPixelRect(context, bounds)

        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        )

        val optionsBundle: Bundle? = when (mode) {
            LaunchMode.FREEFORM -> {
                val options = ActivityOptions.makeBasic()
                options.launchBounds = rect
                options.toBundle().apply {
                    putInt(KEY_LAUNCH_WINDOWING_MODE, WINDOWING_MODE_FREEFORM)
                }
            }
            LaunchMode.SPLIT_ADJACENT -> {
                ActivityOptions.makeBasic().toBundle()
            }
        }

        return runCatching {
            context.startActivity(intent, optionsBundle)
            LaunchResult.Success(
                appLabel = appLabel,
                mode = mode,
                freeformFlagsActive = status.isFullyReady
            )
        }.getOrElse { error ->
            // Fallback without freeform bundle extra if OEM blocks custom windowing keys
            runCatching {
                val fallbackOptions = ActivityOptions.makeBasic().apply {
                    if (mode == LaunchMode.FREEFORM) {
                        launchBounds = rect
                    }
                }.toBundle()
                context.startActivity(intent, fallbackOptions)
                LaunchResult.Success(
                    appLabel = appLabel,
                    mode = mode,
                    freeformFlagsActive = status.isFullyReady
                )
            }.getOrElse {
                LaunchResult.Failure("Unable to open $appLabel: ${error.localizedMessage ?: "Permission blocked"}")
            }
        }
    }

    fun launchAppPair(
        context: Context,
        primaryApp: InstalledAppInfo,
        secondaryApp: InstalledAppInfo,
        layoutMode: PairLayoutMode
    ): LaunchResult {
        val (firstBounds, secondBounds) = pairBoundsFor(layoutMode)

        val first = launchApp(
            context = context,
            packageName = primaryApp.packageName,
            activityName = primaryApp.activityName,
            appLabel = primaryApp.label,
            bounds = firstBounds,
            mode = LaunchMode.FREEFORM
        )
        if (first is LaunchResult.Failure) return first

        val second = launchApp(
            context = context,
            packageName = secondaryApp.packageName,
            activityName = secondaryApp.activityName,
            appLabel = secondaryApp.label,
            bounds = secondBounds,
            mode = LaunchMode.FREEFORM
        )
        return when (second) {
            is LaunchResult.Failure -> second
            is LaunchResult.Success -> LaunchResult.Success(
                appLabel = "${primaryApp.label} + ${secondaryApp.label}",
                mode = LaunchMode.FREEFORM,
                freeformFlagsActive = second.freeformFlagsActive
            )
        }
    }

    fun pairBoundsFor(layoutMode: PairLayoutMode): Pair<NormalizedBounds, NormalizedBounds> {
        return when (layoutMode) {
            PairLayoutMode.TOP_BOTTOM -> {
                NormalizedBounds(0.03f, 0.05f, 0.97f, 0.49f) to
                    NormalizedBounds(0.03f, 0.51f, 0.97f, 0.94f)
            }
            PairLayoutMode.LEFT_RIGHT -> {
                NormalizedBounds(0.02f, 0.08f, 0.49f, 0.90f) to
                    NormalizedBounds(0.51f, 0.08f, 0.98f, 0.90f)
            }
            PairLayoutMode.CASCADE_FLOAT -> {
                NormalizedBounds(0.05f, 0.09f, 0.80f, 0.62f) to
                    NormalizedBounds(0.20f, 0.34f, 0.95f, 0.87f)
            }
        }
    }

    fun pinPopUpShortcutToHome(
        context: Context,
        app: InstalledAppInfo,
        bounds: NormalizedBounds,
        mode: LaunchMode
    ): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return false
        }
        val clean = bounds.sanitized()
        val launchIntent = Intent(context, QuickLaunchActivity::class.java).apply {
            action = QuickLaunchActivity.ACTION_QUICK_POPUP
            putExtra(QuickLaunchActivity.EXTRA_PACKAGE_NAME, app.packageName)
            putExtra(QuickLaunchActivity.EXTRA_ACTIVITY_NAME, app.activityName)
            putExtra(QuickLaunchActivity.EXTRA_APP_LABEL, app.label)
            putExtra(QuickLaunchActivity.EXTRA_LEFT, clean.left)
            putExtra(QuickLaunchActivity.EXTRA_TOP, clean.top)
            putExtra(QuickLaunchActivity.EXTRA_RIGHT, clean.right)
            putExtra(QuickLaunchActivity.EXTRA_BOTTOM, clean.bottom)
            putExtra(QuickLaunchActivity.EXTRA_MODE, mode.name)
        }

        val iconBitmap = renderBadgedShortcutBitmap(app.icon)
        val shortcut = ShortcutInfoCompat.Builder(context, "popframe_${app.packageName}")
            .setShortLabel("${app.label} Pop")
            .setLongLabel("${app.label} (Pop-Up Window)")
            .setIcon(IconCompat.createWithBitmap(iconBitmap))
            .setIntent(launchIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    private fun renderBadgedShortcutBitmap(drawable: Drawable?): Bitmap {
        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Draw app icon scaled slightly inside
        if (drawable != null) {
            drawable.setBounds(12, 12, size - 12, size - 12)
            drawable.draw(canvas)
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111827.toInt() }
            canvas.drawRoundRect(RectF(8f, 8f, size - 8f, size - 8f), 36f, 36f, bgPaint)
        }

        // Draw PopFrame mini cyan window badge in bottom-right corner
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F172A.toInt() }
        val badgeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00D1FF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val badgeRect = RectF(size - 72f, size - 72f, size - 10f, size - 10f)
        canvas.drawRoundRect(badgeRect, 16f, 16f, badgeBg)
        canvas.drawRoundRect(badgeRect, 16f, 16f, badgeStroke)

        val innerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF7A45.toInt() }
        canvas.drawCircle(size - 52f, size - 54f, 5f, innerDot)

        return bitmap
    }
}
