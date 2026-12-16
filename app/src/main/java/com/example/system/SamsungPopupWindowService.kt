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
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.shizuku.IPopFrameShizukuService
import com.example.shizuku.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * True Samsung One UI–style Always-On-Top Floating Pop-Up Window Service.
 *
 * Renders an interactive, draggable, resizable, opacity-adjustable, minimizable-to-bubble
 * overlay window (`TYPE_APPLICATION_OVERLAY`) that NEVER minimizes or closes when you touch
 * a fullscreen app or game behind it.
 *
 * Powers BOTH modes:
 * 1. Shizuku True App Mode: runs any installed Android app inside a Shizuku VirtualDisplay
 *    projected onto a live TextureView with direct display-targeted touch & back key injection.
 * 2. Zero-Setup Mini Window Mode: runs any Web app (YouTube, Maps, Google, Chat, custom URL)
 *    or built-in offline Quick Notes / Calculator inside the exact same Samsung-style frame.
 */
class SamsungPopupWindowService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var windowManager: WindowManager

    private var windowRoot: FrameLayout? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var contentContainer: FrameLayout? = null
    private var controlBar: LinearLayout? = null
    private var opacityRow: LinearLayout? = null
    private var titleView: TextView? = null
    private var focusToggleView: TextView? = null

    private var miniBubbleView: FrameLayout? = null
    private var miniBubbleParams: WindowManager.LayoutParams? = null
    private var isMinimizedToBubble = false
    private var isExpandedSize = false
    private var isKeyboardFocused = false
    private var currentAlpha = 1.0f

    // Saved compact dimensions for Expand/Restore toggle
    private var savedWidthPx = 0
    private var savedHeightPx = 0

    // Content Mode state
    private var currentMode = MODE_WEB
    private var currentTitle = "PopFrame"
    private var currentUrl = "https://www.google.com"
    private var currentPackageName: String? = null
    private var currentActivityName: String? = null

    // WebView content
    private var webView: WebView? = null

    // Shizuku VirtualDisplay content
    private var shizukuTextureView: TextureView? = null
    private var shizukuSurface: Surface? = null
    private var shizukuService: IPopFrameShizukuService? = null
    private var virtualDisplayId: Int = -1
    private var shizukuTouchDownTime: Long = 0L
    private val inputExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    private var bubbleSnapAnimator: ValueAnimator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CLOSE -> {
                stopSelfSafely()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MINIMIZE -> {
                if (isMinimizedToBubble) restoreFromBubble() else minimizeToBubble()
                return START_STICKY
            }
            ACTION_OPEN_WEB -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                val url = sanitizeUrl(intent.getStringExtra(EXTRA_URL).orEmpty())
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Mini Browser" }
                currentMode = MODE_WEB
                currentTitle = title
                currentUrl = url
                currentPackageName = null
                currentActivityName = null
                startInForeground()
                ensurePopupWindowAttached()
                restoreFromBubble()
                mountWebViewContent(url)
                return START_STICKY
            }
            ACTION_OPEN_NOTES -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                currentMode = MODE_NOTES
                currentTitle = "Quick Notes"
                currentPackageName = null
                currentActivityName = null
                startInForeground()
                ensurePopupWindowAttached()
                restoreFromBubble()
                mountQuickNotesContent()
                return START_STICKY
            }
            ACTION_OPEN_SHIZUKU_APP -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: return START_NOT_STICKY
                val act = intent.getStringExtra(EXTRA_ACTIVITY_NAME)
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { pkg }
                currentMode = MODE_SHIZUKU_APP
                currentTitle = title
                currentPackageName = pkg
                currentActivityName = act
                startInForeground()
                ensurePopupWindowAttached()
                restoreFromBubble()
                mountShizukuAppContent(pkg, act, title)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        bubbleSnapAnimator?.cancel()
        teardownCurrentContent()
        removeViewSafely(windowRoot)
        removeViewSafely(miniBubbleView)
        windowRoot = null
        miniBubbleView = null
        inputExecutor.shutdownNow()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopSelfSafely() {
        teardownCurrentContent()
        removeViewSafely(windowRoot)
        removeViewSafely(miniBubbleView)
        windowRoot = null
        miniBubbleView = null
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

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Samsung-Style Floating Pop-Up Window",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps always-on-top resizable pop-up windows active over other apps"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openMain = PendingIntent.getActivity(
            this,
            3001,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleMin = PendingIntent.getService(
            this,
            3002,
            Intent(this, SamsungPopupWindowService::class.java).setAction(ACTION_TOGGLE_MINIMIZE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val closeIntent = PendingIntent.getService(
            this,
            3003,
            Intent(this, SamsungPopupWindowService::class.java).setAction(ACTION_CLOSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_popframe)
            .setContentTitle("Pop-Up Window: $currentTitle")
            .setContentText("Always on top • Tap handle for opacity & minimize")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openMain)
            .addAction(0, if (isMinimizedToBubble) "Restore" else "Bubble", toggleMin)
            .addAction(0, "Close", closeIntent)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensurePopupWindowAttached() {
        if (windowRoot != null) {
            titleView?.text = currentTitle
            updateForegroundNotification()
            return
        }

        val screen = WindowLauncher.getScreenSizePx(this)
        val initW = (screen.width * 0.80f).roundToInt().coerceIn(dp(260), screen.width - dp(24))
        val initH = (screen.height * 0.46f).roundToInt().coerceIn(dp(280), screen.height - dp(120))
        savedWidthPx = initW
        savedHeightPx = initH

        val frameBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(Color.parseColor("#F50F172A"))
            setStroke(dp(1.5f), Color.parseColor("#00D1FF"))
        }

        val root = FrameLayout(this).apply {
            background = frameBg
            elevation = dp(14).toFloat()
            clipToOutline = true
        }

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // 1. Samsung-Style Top Handle Bar (drag to move, tap to expand control bar)
        val headerBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FF111827"))
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        val handleRow = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(26)
            )
        }

        val title = TextView(this).apply {
            text = currentTitle
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.START or Gravity.CENTER_VERTICAL
            )
        }
        titleView = title
        handleRow.addView(title)

        // Centered glowing Samsung-style drag handle pill
        val pill = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(4).toFloat()
                setColor(Color.parseColor("#00D1FF"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(44), dp(5), Gravity.CENTER)
        }
        handleRow.addView(pill)

        // Quick inline minimize & close icons on the right
        val quickRightRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            )
        }
        quickRightRow.addView(
            createMiniHeaderIcon("−", "#CBD5E1") { minimizeToBubble() }
        )
        quickRightRow.addView(
            createMiniHeaderIcon("×", "#F87171") { stopSelfSafely() }
        )
        handleRow.addView(quickRightRow)
        headerBar.addView(handleRow)

        // 2. Expandable Samsung Pop-Up Toolbar (Back, Opacity, Keyboard, Minimize, Expand, Close)
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(4), dp(6), dp(4), dp(4))
        }
        toolbar.addView(createToolbarButton("←", "Back") { handleBackAction() })
        toolbar.addView(createToolbarButton("◐", "Opacity") { toggleOpacitySlider() })
        val kbBtn = createToolbarButton("⌨", "Type") { toggleKeyboardFocus() }
        focusToggleView = kbBtn
        toolbar.addView(kbBtn)
        toolbar.addView(createToolbarButton("◫", "Bubble") { minimizeToBubble() })
        toolbar.addView(createToolbarButton("⤢", "Size") { toggleExpandWindow() })
        toolbar.addView(createToolbarButton("×", "Close", accentRed = true) { stopSelfSafely() })
        controlBar = toolbar
        headerBar.addView(toolbar)

        // 3. Samsung-Style Opacity Slider Row
        val opRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        val opLabel = TextView(this).apply {
            text = "Opacity"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, 0, dp(8), 0)
        }
        val seekBar = SeekBar(this).apply {
            max = 65 // maps 0..65 -> 35%..100% alpha
            progress = 65
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    currentAlpha = (35 + value) / 100f
                    windowRoot?.alpha = currentAlpha
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        opRow.addView(opLabel)
        opRow.addView(seekBar)
        opacityRow = opRow
        headerBar.addView(opRow)

        mainColumn.addView(headerBar)

        // Thin cyan divider
        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#3300D1FF"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        }
        mainColumn.addView(divider)

        // 4. Main Content Container (WebView / Quick Notes / Shizuku VirtualDisplay TextureView)
        val contentHost = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#FF0B101B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        contentContainer = contentHost
        mainColumn.addView(contentHost)
        root.addView(mainColumn)

        // 5. Bottom-Right Coral-Amber Corner Resize Grip
        val resizeGrip = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(34), dp(34), Gravity.BOTTOM or Gravity.END)
        }
        val gripPill = TextView(this).apply {
            text = "◢"
            setTextColor(Color.parseColor("#FF7A45"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.BOTTOM or Gravity.END
            setPadding(0, 0, dp(5), dp(3))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        resizeGrip.addView(gripPill)
        root.addView(resizeGrip)

        val params = WindowManager.LayoutParams(
            initW,
            initH,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((screen.width - initW) / 2).coerceAtLeast(dp(12))
            y = (screen.height * 0.14f).roundToInt()
        }

        // Release keyboard focus automatically if the user taps outside the pop-up window!
        root.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE && isKeyboardFocused) {
                setKeyboardFocus(false)
            }
            false
        }

        // Smooth drag-to-move & tap-to-toggle-controls on Header Bar
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var dragDownX = 0f
        var dragDownY = 0f
        var startWinX = 0
        var startWinY = 0
        var isMoving = false

        headerBar.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragDownX = event.rawX
                    dragDownY = event.rawY
                    startWinX = params.x
                    startWinY = params.y
                    isMoving = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - dragDownX
                    val dy = event.rawY - dragDownY
                    if (!isMoving && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isMoving = true
                    }
                    if (isMoving) {
                        val curScreen = WindowLauncher.getScreenSizePx(this@SamsungPopupWindowService)
                        params.x = (startWinX + dx).roundToInt()
                            .coerceIn(-params.width / 2, curScreen.width - params.width / 2)
                        params.y = (startWinY + dy).roundToInt()
                            .coerceIn(dp(24), curScreen.height - dp(72))
                        updateViewLayoutSafely(root, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isMoving) {
                        toggleControlBar()
                    }
                    true
                }
                else -> false
            }
        }

        // Smooth bottom-right Corner Resize Drag
        var resDownX = 0f
        var resDownY = 0f
        var startW = 0
        var startH = 0
        resizeGrip.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    resDownX = event.rawX
                    resDownY = event.rawY
                    startW = params.width
                    startH = params.height
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val curScreen = WindowLauncher.getScreenSizePx(this@SamsungPopupWindowService)
                    val newW = (startW + (event.rawX - resDownX)).roundToInt()
                        .coerceIn(dp(210), curScreen.width - dp(12))
                    val newH = (startH + (event.rawY - resDownY)).roundToInt()
                        .coerceIn(dp(220), curScreen.height - dp(80))
                    params.width = newW
                    params.height = newH
                    savedWidthPx = newW
                    savedHeightPx = newH
                    isExpandedSize = false
                    updateViewLayoutSafely(root, params)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    resizeActiveVirtualDisplayIfNeeded()
                    true
                }
                else -> false
            }
        }

        windowRoot = root
        windowParams = params

        runCatching {
            windowManager.addView(root, params)
        }.onFailure {
            stopSelfSafely()
        }
    }

    private fun createMiniHeaderIcon(symbol: String, colorHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            setTextColor(Color.parseColor(colorHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(26))
            setOnClickListener { onClick() }
        }
    }

    private fun createToolbarButton(
        symbol: String,
        label: String,
        accentRed: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(Color.parseColor(if (accentRed) "#45141A" else "#1A2336"))
        }
        return TextView(this).apply {
            text = "$symbol $label"
            setTextColor(Color.parseColor(if (accentRed) "#F87171" else "#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = bg
            setPadding(dp(7), dp(5), dp(7), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun toggleControlBar() {
        val bar = controlBar ?: return
        val show = bar.visibility != View.VISIBLE
        bar.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) {
            opacityRow?.visibility = View.GONE
        }
    }

    private fun toggleOpacitySlider() {
        val row = opacityRow ?: return
        row.visibility = if (row.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    private fun toggleKeyboardFocus() {
        setKeyboardFocus(!isKeyboardFocused)
    }

    private fun setKeyboardFocus(focused: Boolean) {
        val root = windowRoot ?: return
        val params = windowParams ?: return
        isKeyboardFocused = focused
        params.flags = if (focused) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }
        updateViewLayoutSafely(root, params)
        focusToggleView?.setTextColor(
            Color.parseColor(if (focused) "#00D1FF" else "#E2E8F0")
        )
    }

    private fun toggleExpandWindow() {
        val root = windowRoot ?: return
        val params = windowParams ?: return
        val screen = WindowLauncher.getScreenSizePx(this)
        if (!isExpandedSize) {
            savedWidthPx = params.width
            savedHeightPx = params.height
            params.width = screen.width - dp(16)
            params.height = (screen.height * 0.72f).roundToInt()
            params.x = dp(8)
            params.y = dp(42)
            isExpandedSize = true
        } else {
            params.width = savedWidthPx.coerceAtLeast(dp(260))
            params.height = savedHeightPx.coerceAtLeast(dp(280))
            params.x = ((screen.width - params.width) / 2).coerceAtLeast(dp(8))
            isExpandedSize = false
        }
        updateViewLayoutSafely(root, params)
        resizeActiveVirtualDisplayIfNeeded()
    }

    private fun handleBackAction() {
        when (currentMode) {
            MODE_WEB -> {
                if (webView?.canGoBack() == true) {
                    webView?.goBack()
                }
            }
            MODE_SHIZUKU_APP -> {
                val vdId = virtualDisplayId
                val svc = shizukuService
                if (vdId > 0 && svc != null) {
                    inputExecutor.execute {
                        runCatching { svc.injectKeyEvent(vdId, KeyEvent.KEYCODE_BACK) }
                    }
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun minimizeToBubble() {
        if (isMinimizedToBubble) return
        setKeyboardFocus(false)
        windowRoot?.visibility = View.GONE
        isMinimizedToBubble = true
        updateForegroundNotification()

        if (miniBubbleView != null) {
            miniBubbleView?.visibility = View.VISIBLE
            return
        }

        val sizePx = dp(56)
        val circleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#F0111827"))
            setStroke(dp(2.5f), Color.parseColor("#00D1FF"))
        }

        val bubble = FrameLayout(this).apply {
            background = circleBg
            elevation = dp(10).toFloat()
        }

        val iconView = ImageView(this).apply {
            val pkg = currentPackageName
            val drawable = pkg?.let {
                runCatching { packageManager.getApplicationIcon(it) }.getOrNull()
            }
            if (drawable != null) {
                setImageDrawable(drawable)
                setPadding(dp(10), dp(10), dp(10), dp(10))
            } else {
                setImageResource(R.drawable.ic_tile_popframe)
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            contentDescription = "Restore $currentTitle pop-up window"
        }
        bubble.addView(iconView)

        val screen = WindowLauncher.getScreenSizePx(this)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screen.width - sizePx - dp(10)
            y = (screen.height * 0.25f).roundToInt()
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        bubble.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    bubbleSnapAnimator?.cancel()
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        dragging = true
                    }
                    if (dragging) {
                        val curScreen = WindowLauncher.getScreenSizePx(this@SamsungPopupWindowService)
                        params.x = (startX + dx).roundToInt().coerceIn(0, curScreen.width - sizePx)
                        params.y = (startY + dy).roundToInt().coerceIn(dp(28), curScreen.height - sizePx - dp(24))
                        updateViewLayoutSafely(bubble, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                    if (!dragging) {
                        restoreFromBubble()
                    } else {
                        val curScreen = WindowLauncher.getScreenSizePx(this@SamsungPopupWindowService)
                        val targetX = if (params.x + sizePx / 2 < curScreen.width / 2) dp(10) else curScreen.width - sizePx - dp(10)
                        bubbleSnapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
                            duration = 240L
                            interpolator = OvershootInterpolator(0.8f)
                            addUpdateListener { anim ->
                                params.x = anim.animatedValue as Int
                                updateViewLayoutSafely(bubble, params)
                            }
                            start()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        miniBubbleView = bubble
        miniBubbleParams = params
        runCatching { windowManager.addView(bubble, params) }
    }

    private fun restoreFromBubble() {
        isMinimizedToBubble = false
        removeViewSafely(miniBubbleView)
        miniBubbleView = null
        miniBubbleParams = null
        windowRoot?.visibility = View.VISIBLE
        windowRoot?.alpha = currentAlpha
        updateForegroundNotification()
    }

    private fun teardownCurrentContent() {
        // Release WebView cleanly
        webView?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
        }
        webView = null

        // Release Shizuku VirtualDisplay cleanly
        val vdId = virtualDisplayId
        val svc = shizukuService
        virtualDisplayId = -1
        if (vdId > 0 && svc != null) {
            serviceScope.launch(Dispatchers.IO) {
                runCatching { svc.releaseVirtualDisplay(vdId) }
            }
        }
        shizukuSurface?.release()
        shizukuSurface = null
        shizukuTextureView = null

        contentContainer?.removeAllViews()
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun mountWebViewContent(url: String) {
        teardownCurrentContent()
        val host = contentContainer ?: return

        val wv = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#FF0B101B"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    // Enable keyboard input smoothly if the user interacts with the WebView
                    if (!isKeyboardFocused) setKeyboardFocus(true)
                }
                false
            }
        }

        webView = wv
        host.addView(wv)
        wv.loadUrl(url)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun mountQuickNotesContent() {
        teardownCurrentContent()
        val host = contentContainer ?: return

        val prefs = getSharedPreferences("popframe_quick_notes", Context.MODE_PRIVATE)
        val savedText = prefs.getString("note_body", "") ?: ""

        val noteEditor = EditText(this).apply {
            setText(savedText)
            hint = "Write quick notes while using any app behind this window…"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.parseColor("#F1F5F9"))
            setBackgroundColor(Color.parseColor("#FF0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN && !isKeyboardFocused) {
                    setKeyboardFocus(true)
                }
                false
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    prefs.edit().putString("note_body", s?.toString().orEmpty()).apply()
                }
            })
        }

        host.addView(noteEditor)
        setKeyboardFocus(true)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun mountShizukuAppContent(packageName: String, activityName: String?, label: String) {
        teardownCurrentContent()
        val host = contentContainer ?: return

        val statusLabel = TextView(this).apply {
            text = "Starting $label in always-on-top window…"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val textureView = TextureView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                val safeW = width.coerceAtLeast(320)
                val safeH = height.coerceAtLeast(320)
                st.setDefaultBufferSize(safeW, safeH)
                val surface = Surface(st)
                shizukuSurface = surface

                serviceScope.launch {
                    val svc = ShizukuBridge.getOrBindService(applicationContext)
                    shizukuService = svc
                    if (svc == null) {
                        statusLabel.text = "Shizuku is not connected.\nOpen Shizuku → Start via Wireless Debugging, then authorize PopFrame."
                        return@launch
                    }

                    val dpi = (resources.displayMetrics.densityDpi * 0.72f).roundToInt().coerceIn(160, 420)
                    val createdId = withContext(Dispatchers.IO) {
                        runCatching { svc.createVirtualDisplay(surface, safeW, safeH, dpi) }.getOrDefault(-1)
                    }

                    if (createdId <= 0) {
                        val reason = withContext(Dispatchers.IO) {
                            runCatching { svc.lastError }.getOrDefault("")
                        }
                        android.util.Log.w("PopFrameVD", "VirtualDisplay fallback: $reason")
                        WindowLauncher.launchApp(
                            context = applicationContext,
                            packageName = packageName,
                            activityName = activityName,
                            appLabel = label,
                            bounds = com.example.model.NormalizedBounds.DEFAULT_CENTER_POPUP,
                            mode = com.example.model.LaunchMode.FREEFORM,
                            showFloatingBubble = true
                        )
                        Toast.makeText(
                            applicationContext,
                            "Popped $label in native floating window",
                            Toast.LENGTH_SHORT
                        ).show()
                        stopSelfSafely()
                        return@launch
                    }

                    virtualDisplayId = createdId
                    val launched = withContext(Dispatchers.IO) {
                        runCatching { svc.launchAppOnDisplay(createdId, packageName, activityName) }
                            .getOrDefault(false)
                    }
                    if (launched) {
                        statusLabel.visibility = View.GONE
                    } else {
                        WindowLauncher.launchApp(
                            context = applicationContext,
                            packageName = packageName,
                            activityName = activityName,
                            appLabel = label,
                            bounds = com.example.model.NormalizedBounds.DEFAULT_CENTER_POPUP,
                            mode = com.example.model.LaunchMode.FREEFORM,
                            showFloatingBubble = true
                        )
                        Toast.makeText(
                            applicationContext,
                            "Popped $label in native floating window",
                            Toast.LENGTH_SHORT
                        ).show()
                        stopSelfSafely()
                    }
                }
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                st.setDefaultBufferSize(width.coerceAtLeast(320), height.coerceAtLeast(320))
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                shizukuSurface?.release()
                shizukuSurface = null
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
        }

        // Forward real touch coordinates in strict FIFO order directly into the VirtualDisplay!
        textureView.setOnTouchListener { _, event ->
            val vdId = virtualDisplayId
            val svc = shizukuService
            if (vdId <= 0 || svc == null) return@setOnTouchListener false

            val action = event.actionMasked
            val now = SystemClock.uptimeMillis()
            if (action == MotionEvent.ACTION_DOWN) {
                shizukuTouchDownTime = now
            }
            val downTime = if (shizukuTouchDownTime > 0L) shizukuTouchDownTime else now
            val x = event.x
            val y = event.y

            inputExecutor.execute {
                runCatching {
                    svc.injectTouchEvent(vdId, action, x, y, downTime, now)
                }
            }
            true
        }

        shizukuTextureView = textureView
        host.addView(textureView)
        host.addView(statusLabel)
    }

    private fun resizeActiveVirtualDisplayIfNeeded() {
        if (currentMode != MODE_SHIZUKU_APP) return
        val vdId = virtualDisplayId
        val svc = shizukuService
        val tv = shizukuTextureView
        if (vdId <= 0 || svc == null || tv == null) return

        val w = tv.width.coerceAtLeast(320)
        val h = tv.height.coerceAtLeast(320)
        val dpi = (resources.displayMetrics.densityDpi * 0.72f).roundToInt().coerceIn(160, 420)
        serviceScope.launch(Dispatchers.IO) {
            runCatching { svc.resizeVirtualDisplay(vdId, null, w, h, dpi) }
        }
    }

    private fun updateForegroundNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun sanitizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.removePrefix("http://")
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${android.net.Uri.encode(trimmed)}"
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
        private const val CHANNEL_ID = "popframe_samsung_popup"
        private const val NOTIFICATION_ID = 4205

        private const val MODE_WEB = 1
        private const val MODE_NOTES = 2
        private const val MODE_SHIZUKU_APP = 3

        const val ACTION_OPEN_WEB = "com.example.action.SAMSUNG_POPUP_WEB"
        const val ACTION_OPEN_NOTES = "com.example.action.SAMSUNG_POPUP_NOTES"
        const val ACTION_OPEN_SHIZUKU_APP = "com.example.action.SAMSUNG_POPUP_SHIZUKU"
        const val ACTION_TOGGLE_MINIMIZE = "com.example.action.SAMSUNG_POPUP_MINIMIZE"
        const val ACTION_CLOSE = "com.example.action.SAMSUNG_POPUP_CLOSE"

        const val EXTRA_URL = "extra_url"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PACKAGE_NAME = "extra_pkg"
        const val EXTRA_ACTIVITY_NAME = "extra_act"

        fun openWebPopup(context: Context, title: String, url: String): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, SamsungPopupWindowService::class.java).apply {
                action = ACTION_OPEN_WEB
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URL, url)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun openQuickNotesPopup(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, SamsungPopupWindowService::class.java).apply {
                action = ACTION_OPEN_NOTES
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun openShizukuAppPopup(
            context: Context,
            packageName: String,
            activityName: String?,
            label: String
        ): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, SamsungPopupWindowService::class.java).apply {
                action = ACTION_OPEN_SHIZUKU_APP
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_ACTIVITY_NAME, activityName)
                putExtra(EXTRA_TITLE, label)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun closePopup(context: Context) {
            val intent = Intent(context, SamsungPopupWindowService::class.java).apply {
                action = ACTION_CLOSE
            }
            runCatching { context.startService(intent) }
        }
    }
}
