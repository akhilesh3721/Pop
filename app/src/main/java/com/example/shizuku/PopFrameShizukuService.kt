package com.example.shizuku

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Build
import android.os.SystemClock
import android.util.SparseArray
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import kotlin.system.exitProcess

/**
 * Shizuku UserService running inside the no-root ADB/shell process (via Wireless Debugging).
 * Creates trusted VirtualDisplays for true always-on-top Samsung-style app windows, launches
 * arbitrary apps onto those displays, injects display-targeted touch/key events, and toggles
 * global force-resizable flags with one tap.
 */
class PopFrameShizukuService : IPopFrameShizukuService.Stub() {

    private val virtualDisplays = SparseArray<VirtualDisplay>()
    private var displayCounter = 1

    override fun destroy() {
        releaseAllDisplays()
        exitProcess(0)
    }

    override fun enableSystemWindowFlags(): Boolean {
        val commands = listOf(
            arrayOf("settings", "put", "global", "force_resizable_activities", "1"),
            arrayOf("settings", "put", "global", "enable_freeform_support", "1"),
            arrayOf("settings", "put", "global", "enable_non_resizable_multi_window", "1")
        )
        var allOk = true
        for (cmd in commands) {
            val ok = runShellCommand(cmd)
            if (!ok) allOk = false
        }
        return allOk
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    override fun createVirtualDisplay(surface: Surface?, width: Int, height: Int, dpi: Int): Int {
        if (surface == null) return -1
        val safeW = width.coerceIn(240, 2400)
        val safeH = height.coerceIn(240, 2400)
        val safeDpi = dpi.coerceIn(120, 640)

        val ctx = obtainSystemContext() ?: return -1
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return -1

        val name = "PopFrameVD_${displayCounter++}"
        val trustedFlags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            VIRTUAL_DISPLAY_FLAG_TRUSTED or
            VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH

        val vd = runCatching {
            dm.createVirtualDisplay(name, safeW, safeH, safeDpi, surface, trustedFlags)
        }.getOrNull() ?: runCatching {
            val fallbackFlags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
            dm.createVirtualDisplay(name, safeW, safeH, safeDpi, surface, fallbackFlags)
        }.getOrNull() ?: return -1

        val displayId = vd.display?.displayId ?: return -1
        synchronized(virtualDisplays) {
            virtualDisplays.put(displayId, vd)
        }
        return displayId
    }

    override fun resizeVirtualDisplay(
        displayId: Int,
        surface: Surface?,
        width: Int,
        height: Int,
        dpi: Int
    ) {
        val safeW = width.coerceIn(240, 2400)
        val safeH = height.coerceIn(240, 2400)
        val safeDpi = dpi.coerceIn(120, 640)
        synchronized(virtualDisplays) {
            val vd = virtualDisplays.get(displayId) ?: return
            runCatching {
                if (surface != null) {
                    vd.surface = surface
                }
                vd.resize(safeW, safeH, safeDpi)
            }
        }
    }

    override fun releaseVirtualDisplay(displayId: Int) {
        synchronized(virtualDisplays) {
            val vd = virtualDisplays.get(displayId)
            if (vd != null) {
                virtualDisplays.remove(displayId)
                runCatching { vd.release() }
            }
        }
    }

    override fun launchAppOnDisplay(
        displayId: Int,
        packageName: String?,
        activityName: String?
    ): Boolean {
        if (displayId <= 0 || packageName.isNullOrBlank()) return false
        val safePkg = packageName.trim()
        val safeAct = activityName?.trim().orEmpty()

        val cmd = if (safeAct.isNotEmpty()) {
            arrayOf(
                "am", "start",
                "--display", displayId.toString(),
                "-a", "android.intent.action.MAIN",
                "-c", "android.intent.category.LAUNCHER",
                "-f", "0x10200000",
                "-n", "$safePkg/$safeAct"
            )
        } else {
            arrayOf(
                "am", "start",
                "--display", displayId.toString(),
                "-a", "android.intent.action.MAIN",
                "-c", "android.intent.category.LAUNCHER",
                "-f", "0x10200000",
                safePkg
            )
        }
        return runShellCommand(cmd)
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    override fun injectTouchEvent(
        displayId: Int,
        action: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long
    ): Boolean {
        if (displayId <= 0) return false
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        return try {
            setEventDisplayId(event, displayId)
            injectViaInputManager(event)
        } finally {
            event.recycle()
        }
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    override fun injectKeyEvent(displayId: Int, keyCode: Int): Boolean {
        if (displayId <= 0) return false
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now + 20, KeyEvent.ACTION_UP, keyCode, 0)
        down.source = InputDevice.SOURCE_KEYBOARD
        up.source = InputDevice.SOURCE_KEYBOARD

        val injected = runCatching {
            setEventDisplayId(down, displayId)
            setEventDisplayId(up, displayId)
            injectViaInputManager(down) && injectViaInputManager(up)
        }.getOrDefault(false)

        if (injected) return true
        return runShellCommand(arrayOf("input", "-d", displayId.toString(), "keyevent", keyCode.toString()))
    }

    private fun releaseAllDisplays() {
        synchronized(virtualDisplays) {
            for (i in 0 until virtualDisplays.size()) {
                runCatching { virtualDisplays.valueAt(i)?.release() }
            }
            virtualDisplays.clear()
        }
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun obtainSystemContext(): Context? {
        return runCatching {
            val atClass = Class.forName("android.app.ActivityThread")
            var currentThread = atClass.getMethod("currentActivityThread").invoke(null)
            if (currentThread == null) {
                currentThread = atClass.getMethod("systemMain").invoke(null)
            }
            atClass.getMethod("getSystemContext").invoke(currentThread) as? Context
        }.getOrNull()
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun setEventDisplayId(event: InputEvent, displayId: Int) {
        runCatching {
            InputEvent::class.java
                .getMethod("setDisplayId", Int::class.javaPrimitiveType)
                .invoke(event, displayId)
        }
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun injectViaInputManager(event: InputEvent): Boolean {
        // Android 14+ (API 34+) moved singleton to InputManagerGlobal
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val globalOk = runCatching {
                val cls = Class.forName("android.hardware.input.InputManagerGlobal")
                val instance = cls.getMethod("getInstance").invoke(null)
                val method = cls.getMethod(
                    "injectInputEvent",
                    InputEvent::class.java,
                    Int::class.javaPrimitiveType
                )
                method.invoke(instance, event, INJECT_INPUT_EVENT_MODE_ASYNC) as? Boolean ?: true
            }.getOrNull()
            if (globalOk != null) return globalOk
        }

        // Android 7-13 fallback: InputManager.getInstance()
        return runCatching {
            val cls = Class.forName("android.hardware.input.InputManager")
            val instance = cls.getMethod("getInstance").invoke(null)
            val method = cls.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType
            )
            method.invoke(instance, event, INJECT_INPUT_EVENT_MODE_ASYNC) as? Boolean ?: true
        }.getOrDefault(false)
    }

    private fun runShellCommand(command: Array<String>): Boolean {
        return runCatching {
            val process = ProcessBuilder(*command)
                .redirectErrorStream(true)
                .start()
            val exitCode = process.waitFor()
            exitCode == 0
        }.getOrDefault(false)
    }

    companion object {
        private const val VIRTUAL_DISPLAY_FLAG_TRUSTED = 1 shl 10
        private const val VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH = 1 shl 6
        private const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }
}
