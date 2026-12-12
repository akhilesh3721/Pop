package com.example.system

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.QuickLaunchActivity
import com.example.R
import com.example.model.ActivePoppedApp
import com.example.model.NormalizedBounds
import com.example.model.PairLayoutMode
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Foreground overlay service that renders a sleek, draggable floating app icon bubble on screen.
 * Tapping the bubble resumes the popped app in its saved freeform window instead of killing or
 * restarting it, solving the Android issue where touching another app hides the pop-up window.
 */
class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleRoot: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleIconView: ImageView? = null
    private var countBadgeView: TextView? = null

    private var trayRoot: LinearLayout? = null
    private var trayParams: WindowManager.LayoutParams? = null
    private var isTrayVisible = false

    private var dismissTargetView: FrameLayout? = null
    private var dismissParams: WindowManager.LayoutParams? = null
    private var isDismissZoneShown = false

    private var edgeSnapAnimator: ValueAnimator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE_ALL -> {
                FloatingBubbleStore.clear()
                stopSelfSafely()
                return START_NOT_STICKY
            }
            ACTION_RESUME_TOP -> {
                FloatingBubbleStore.activeApps.value.firstOrNull()?.let { topApp ->
                    WindowLauncher.resumePoppedApp(applicationContext, topApp)
                }
                return START_STICKY
            }
            ACTION_TILE_TOP_TWO -> {
                val active = FloatingBubbleStore.activeApps.value
                if (active.size >= 2) {
                    WindowLauncher.tileActivePair(
                        context = applicationContext,
                        first = active[0],
                        second = active[1],
                        layoutMode = PairLayoutMode.POPUP_PLUS_MAIN
                    )
                }
                return START_STICKY
            }
            ACTION_REMOVE_APP -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME)
                if (!pkg.isNullOrBlank()) {
                    FloatingBubbleStore.remove(pkg)
                }
                if (FloatingBubbleStore.activeApps.value.isEmpty()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                refreshBubbleUi()
                updateForegroundNotification()
                return START_STICKY
            }
            ACTION_SHOW_OR_UPDATE -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME)
                val act = intent.getStringExtra(EXTRA_ACTIVITY_NAME)
                val label = intent.getStringExtra(EXTRA_APP_LABEL) ?: pkg.orEmpty()
                if (!pkg.isNullOrBlank()) {
                    val bounds = NormalizedBounds(
                        left = intent.getFloatExtra(EXTRA_LEFT, NormalizedBounds.DEFAULT_CENTER_POPUP.left),
                        top = intent.getFloatExtra(EXTRA_TOP, NormalizedBounds.DEFAULT_CENTER_POPUP.top),
                        right = intent.getFloatExtra(EXTRA_RIGHT, NormalizedBounds.DEFAULT_CENTER_POPUP.right),
                        bottom = intent.getFloatExtra(EXTRA_BOTTOM, NormalizedBounds.DEFAULT_CENTER_POPUP.bottom)
                    ).sanitized()
                    FloatingBubbleStore.addOrPromote(
                        ActivePoppedApp(
                            packageName = pkg,
                            activityName = act,
                            label = label,
                            bounds = bounds
                        )
                    )
                }
            }
        }

        if (!Settings.canDrawOverlays(this) || FloatingBubbleStore.activeApps.value.isEmpty()) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        startInForeground()
        ensureBubbleOverlayAttached()
        refreshBubbleUi()
        return START_STICKY
    }

    override fun onDestroy() {
        edgeSnapAnimator?.cancel()
        hideTray()
        hideDismissTarget()
        removeViewSafely(bubbleRoot)
        bubbleRoot = null
        super.onDestroy()
    }

    private fun stopSelfSafely() {
        hideTray()
        hideDismissTarget()
        removeViewSafely(bubbleRoot)
        bubbleRoot = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun startInForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateForegroundNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.bubble_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps floating pop-up resume bubbles active over other apps"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val active = FloatingBubbleStore.activeApps.value
        val topApp = active.firstOrNull()
        val title = if (active.size <= 1) {
            "Pop-Up Bubble: ${topApp?.label ?: "Active"}"
        } else {
            "PopFrame • ${active.size} Pop-Up Bubbles"
        }
        val text = "Tap the floating icon anytime to resume without restarting."

        val openAppIntent = PendingIntent.getActivity(
            this,
            2001,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resumeIntent = PendingIntent.getService(
            this,
            2002,
            Intent(this, FloatingBubbleService::class.java).setAction(ACTION_RESUME_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hideIntent = PendingIntent.getService(
            this,
            2003,
            Intent(this, FloatingBubbleService::class.java).setAction(ACTION_HIDE_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_popframe)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Resume", resumeIntent)

        if (active.size >= 2) {
            val tileIntent = PendingIntent.getService(
                this,
                2004,
                Intent(this, FloatingBubbleService::class.java).setAction(ACTION_TILE_TOP_TWO),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Both Open", tileIntent)
        }

        return builder
            .addAction(0, "Hide", hideIntent)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureBubbleOverlayAttached() {
        if (bubbleRoot != null) return

        val bubbleSizePx = dp(58)
        val badgeSizePx = dp(20)
        val containerSizePx = bubbleSizePx + dp(8)

        val root = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        // Outer glowing cyan ring + dark obsidian disc
        val circleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#EE111827"))
            setStroke(dp(2.5f), Color.parseColor("#00D1FF"))
        }

        val iconHolder = FrameLayout(this).apply {
            background = circleBg
            elevation = dp(10).toFloat()
            layoutParams = FrameLayout.LayoutParams(bubbleSizePx, bubbleSizePx).apply {
                gravity = Gravity.CENTER
            }
        }

        val iconView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = dp(10)
            setPadding(pad, pad, pad, pad)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            contentDescription = "Resume popped app"
        }
        iconHolder.addView(iconView)
        root.addView(iconHolder)

        // Coral-amber count badge when multiple popped apps are active
        val badgeBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#FF7A45"))
            setStroke(dp(1.5f), Color.parseColor("#0B101B"))
        }
        val badge = TextView(this).apply {
            background = badgeBg
            setTextColor(Color.parseColor("#0B101B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            visibility = View.GONE
            elevation = dp(12).toFloat()
            layoutParams = FrameLayout.LayoutParams(badgeSizePx, badgeSizePx).apply {
                gravity = Gravity.TOP or Gravity.END
            }
        }
        root.addView(badge)

        val screen = WindowLauncher.getScreenSizePx(this)
        val params = WindowManager.LayoutParams(
            containerSizePx,
            containerSizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screen.width - containerSizePx - dp(10)
            y = (screen.height * 0.34f).roundToInt()
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var isDragging = false
        var longPressTriggered = false

        val longPressRunnable = Runnable {
            if (!isDragging) {
                longPressTriggered = true
                toggleTray()
            }
        }

        root.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    edgeSnapAnimator?.cancel()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    isDragging = false
                    longPressTriggered = false
                    view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start()
                    view.postDelayed(longPressRunnable, 420L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isDragging = true
                        view.removeCallbacks(longPressRunnable)
                        hideTray()
                        showDismissTarget()
                    }
                    if (isDragging) {
                        val curScreen = WindowLauncher.getScreenSizePx(this@FloatingBubbleService)
                        params.x = (startX + dx).roundToInt()
                            .coerceIn(-dp(4), curScreen.width - containerSizePx + dp(4))
                        params.y = (startY + dy).roundToInt()
                            .coerceIn(dp(28), curScreen.height - containerSizePx - dp(24))
                        updateViewLayoutSafely(root, params)
                        highlightDismissTarget(isInsideDismissZone(event.rawX, event.rawY))
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.removeCallbacks(longPressRunnable)
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110).start()

                    if (isDragging) {
                        val shouldDismiss = isInsideDismissZone(event.rawX, event.rawY)
                        hideDismissTarget()
                        if (shouldDismiss) {
                            dismissTopOrAll()
                        } else {
                            snapBubbleToNearestEdge(root, params, containerSizePx)
                        }
                    } else if (!longPressTriggered) {
                        onBubbleTapped()
                    }
                    true
                }

                else -> false
            }
        }

        bubbleRoot = root
        bubbleParams = params
        bubbleIconView = iconView
        countBadgeView = badge

        runCatching {
            windowManager.addView(root, params)
        }.onFailure {
            stopSelfSafely()
        }
    }

    private fun onBubbleTapped() {
        val active = FloatingBubbleStore.activeApps.value
        if (active.isEmpty()) {
            stopSelfSafely()
            return
        }
        if (active.size == 1) {
            hideTray()
            val app = active.first()
            pulseBubble()
            WindowLauncher.resumePoppedApp(applicationContext, app)
        } else {
            toggleTray()
        }
    }

    private fun pulseBubble() {
        bubbleRoot?.let { view ->
            view.animate()
                .scaleX(1.12f)
                .scaleY(1.12f)
                .setDuration(90)
                .withEndAction {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }
                .start()
        }
    }

    private fun dismissTopOrAll() {
        val active = FloatingBubbleStore.activeApps.value
        if (active.size <= 1) {
            FloatingBubbleStore.clear()
            stopSelfSafely()
        } else {
            FloatingBubbleStore.remove(active.first().packageName)
            refreshBubbleUi()
            updateForegroundNotification()
        }
    }

    private fun refreshBubbleUi() {
        val active = FloatingBubbleStore.activeApps.value
        val topApp = active.firstOrNull() ?: return

        val appIcon = runCatching {
            packageManager.getApplicationIcon(topApp.packageName)
        }.getOrNull()

        if (appIcon != null) {
            bubbleIconView?.setImageDrawable(appIcon)
        } else {
            bubbleIconView?.setImageResource(R.drawable.ic_tile_popframe)
        }

        countBadgeView?.apply {
            if (active.size > 1) {
                text = active.size.toString()
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }

        if (isTrayVisible) {
            hideTray()
            showTray()
        }
    }

    private fun toggleTray() {
        if (isTrayVisible) hideTray() else showTray()
    }

    private fun showTray() {
        val active = FloatingBubbleStore.activeApps.value
        val bParams = bubbleParams ?: return
        if (active.isEmpty()) return

        hideTray()

        val trayBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#F2111827"))
            setStroke(dp(1.5f), Color.parseColor("#2D3B55"))
        }

        val tray = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = trayBg
            elevation = dp(12).toFloat()
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        // Active popped app icons (tap any icon to resume immediately!)
        active.forEach { app ->
            val itemWrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(6), dp(4), dp(6), dp(4))
                setOnClickListener {
                    hideTray()
                    FloatingBubbleStore.addOrPromote(app)
                    refreshBubbleUi()
                    pulseBubble()
                    WindowLauncher.resumePoppedApp(applicationContext, app)
                }
            }

            val iconImg = ImageView(this).apply {
                val drawable = runCatching { packageManager.getApplicationIcon(app.packageName) }.getOrNull()
                if (drawable != null) setImageDrawable(drawable) else setImageResource(R.drawable.ic_tile_popframe)
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
                contentDescription = "Resume ${app.label}"
            }

            val labelView = TextView(this).apply {
                text = app.label.take(8)
                setTextColor(Color.parseColor("#F1F5F9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                maxLines = 1
                gravity = Gravity.CENTER
            }

            itemWrap.addView(iconImg)
            itemWrap.addView(labelView)
            tray.addView(itemWrap)
        }

        // Keep Both Open (⊞) simultaneous tile button when 2+ apps are active
        if (active.size >= 2) {
            tray.addView(
                createTrayActionButton(
                    symbol = "⊞",
                    bgColor = "#003647",
                    textColor = "#00D1FF",
                    description = "Keep top 2 apps open simultaneously"
                ) {
                    hideTray()
                    pulseBubble()
                    WindowLauncher.tileActivePair(
                        context = applicationContext,
                        first = active[0],
                        second = active[1],
                        layoutMode = PairLayoutMode.POPUP_PLUS_MAIN
                    )
                }
            )
        }

        // Quick Add (+) button to open QuickLaunchActivity
        tray.addView(
            createTrayActionButton(
                symbol = "+",
                bgColor = "#1A2336",
                textColor = "#00D1FF",
                description = "Pop open another app"
            ) {
                hideTray()
                val picker = Intent(this, QuickLaunchActivity::class.java).apply {
                    action = QuickLaunchActivity.ACTION_QUICK_POPUP
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(picker)
            }
        )

        // Close All (×) button
        tray.addView(
            createTrayActionButton(
                symbol = "×",
                bgColor = "#45141A",
                textColor = "#F87171",
                description = "Hide floating bubbles"
            ) {
                FloatingBubbleStore.clear()
                stopSelfSafely()
            }
        )

        val screen = WindowLauncher.getScreenSizePx(this)
        val trayY = (bParams.y + dp(70)).coerceIn(dp(40), screen.height - dp(120))
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = trayY
        }

        trayRoot = tray
        trayParams = params
        isTrayVisible = true

        runCatching {
            windowManager.addView(tray, params)
        }
    }

    private fun createTrayActionButton(
        symbol: String,
        bgColor: String,
        textColor: String,
        description: String,
        onClick: () -> Unit
    ): TextView {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(bgColor))
        }
        return TextView(this).apply {
            text = symbol
            setTextColor(Color.parseColor(textColor))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = bg
            contentDescription = description
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun hideTray() {
        if (!isTrayVisible) return
        removeViewSafely(trayRoot)
        trayRoot = null
        trayParams = null
        isTrayVisible = false
    }

    private fun showDismissTarget() {
        if (isDismissZoneShown) return

        val sizePx = dp(60)
        val circleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#CC1E293B"))
            setStroke(dp(2f), Color.parseColor("#FF7A45"))
        }

        val target = FrameLayout(this).apply {
            background = circleBg
            elevation = dp(8).toFloat()
        }
        val xText = TextView(this).apply {
            text = "×"
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        target.addView(xText)

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(42)
        }

        dismissTargetView = target
        dismissParams = params
        isDismissZoneShown = true

        runCatching {
            windowManager.addView(target, params)
        }
    }

    private fun highlightDismissTarget(active: Boolean) {
        val target = dismissTargetView ?: return
        val bg = target.background as? GradientDrawable ?: return
        if (active) {
            bg.setColor(Color.parseColor("#E6DC2626"))
            bg.setStroke(dp(2.5f), Color.WHITE)
            target.animate().scaleX(1.18f).scaleY(1.18f).setDuration(90).start()
        } else {
            bg.setColor(Color.parseColor("#CC1E293B"))
            bg.setStroke(dp(2f), Color.parseColor("#FF7A45"))
            target.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
        }
    }

    private fun hideDismissTarget() {
        if (!isDismissZoneShown) return
        removeViewSafely(dismissTargetView)
        dismissTargetView = null
        dismissParams = null
        isDismissZoneShown = false
    }

    private fun isInsideDismissZone(rawX: Float, rawY: Float): Boolean {
        val screen = WindowLauncher.getScreenSizePx(this)
        val centerX = screen.width / 2f
        val centerY = screen.height - dp(72).toFloat()
        val dist = hypot((rawX - centerX).toDouble(), (rawY - centerY).toDouble())
        return dist <= dp(76)
    }

    private fun snapBubbleToNearestEdge(
        view: View,
        params: WindowManager.LayoutParams,
        widthPx: Int
    ) {
        val screen = WindowLauncher.getScreenSizePx(this)
        val margin = dp(10)
        val midX = params.x + widthPx / 2
        val targetX = if (midX < screen.width / 2) {
            margin
        } else {
            screen.width - widthPx - margin
        }

        edgeSnapAnimator?.cancel()
        edgeSnapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 260L
            interpolator = OvershootInterpolator(0.8f)
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                updateViewLayoutSafely(view, params)
            }
            start()
        }
    }

    private fun updateViewLayoutSafely(view: View, params: WindowManager.LayoutParams) {
        if (view.isAttachedToWindow) {
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun removeViewSafely(view: View?) {
        if (view != null && view.isAttachedToWindow) {
            runCatching { windowManager.removeView(view) }
        }
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val CHANNEL_ID = "popframe_floating_bubbles"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_SHOW_OR_UPDATE = "com.example.action.SHOW_OR_UPDATE_BUBBLE"
        const val ACTION_REMOVE_APP = "com.example.action.REMOVE_BUBBLE_APP"
        const val ACTION_RESUME_TOP = "com.example.action.RESUME_TOP_BUBBLE"
        const val ACTION_TILE_TOP_TWO = "com.example.action.TILE_TOP_TWO_BUBBLES"
        const val ACTION_HIDE_ALL = "com.example.action.HIDE_ALL_BUBBLES"

        const val EXTRA_PACKAGE_NAME = "extra_pkg"
        const val EXTRA_ACTIVITY_NAME = "extra_act"
        const val EXTRA_APP_LABEL = "extra_label"
        const val EXTRA_LEFT = "extra_left"
        const val EXTRA_TOP = "extra_top"
        const val EXTRA_RIGHT = "extra_right"
        const val EXTRA_BOTTOM = "extra_bottom"

        fun showOrUpdateBubble(
            context: Context,
            packageName: String,
            activityName: String?,
            label: String,
            bounds: NormalizedBounds
        ) {
            if (!Settings.canDrawOverlays(context)) return
            val clean = bounds.sanitized()
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_SHOW_OR_UPDATE
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_ACTIVITY_NAME, activityName)
                putExtra(EXTRA_APP_LABEL, label)
                putExtra(EXTRA_LEFT, clean.left)
                putExtra(EXTRA_TOP, clean.top)
                putExtra(EXTRA_RIGHT, clean.right)
                putExtra(EXTRA_BOTTOM, clean.bottom)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun removeBubble(context: Context, packageName: String) {
            FloatingBubbleStore.remove(packageName)
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_REMOVE_APP
                putExtra(EXTRA_PACKAGE_NAME, packageName)
            }
            runCatching { context.startService(intent) }
        }

        fun hideAllBubbles(context: Context) {
            FloatingBubbleStore.clear()
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_HIDE_ALL
            }
            runCatching { context.startService(intent) }
        }
    }
}
