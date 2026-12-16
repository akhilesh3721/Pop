package com.example.shizuku

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.hardware.display.VirtualDisplayConfig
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
 * Shizuku UserService running inside the no-root ADB/shell process (uid=2000, com.android.shell).
 * Uses a com.android.shell package context (so AppOps uid/package checks pass) and tries
 * progressive VirtualDisplay flag tiers for maximum compatibility across Android 11-16 ROMs.
 */
class PopFrameShizukuService : IPopFrameShizukuService.Stub() {

    private val virtualDisplays = SparseArray<VirtualDisplay>()
    private var displayCounter = 1

    @Volatile
    private var lastErrorMessage: String = ""

    init {
        exemptHiddenApis()
    }

    override fun destroy() {
        releaseAllDisplays()
        exitProcess(0)
    }

    override fun getLastError(): String = lastErrorMessage

    override fun enableSystemWindowFlags(): Boolean {
        val commands = listOf(
            arrayOf("settings", "put", "global", "force_resizable_activities", "1"),
            arrayOf("settings", "put", "global", "enable_freeform_support", "1"),
            arrayOf("settings", "put", "global", "enable_non_resizable_multi_window", "1")
        )
        var allOk = true
        for (cmd in commands) {
            if (!runShellCommand(cmd)) allOk = false
        }
        return allOk
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    override fun createVirtualDisplay(surface: Surface?, width: Int, height: Int, dpi: Int): Int {
        if (surface == null || !surface.isValid) {
            lastErrorMessage = "Invalid Surface"
            return -1
        }
        val safeW = width.coerceIn(240, 2400)
        val safeH = height.coerceIn(240, 2400)
        val safeDpi = dpi.coerceIn(120, 640)

        val ctx = obtainShellContext()
        if (ctx == null) {
            lastErrorMessage = "Failed to obtain com.android.shell context"
            return -1
        }
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        if (dm == null) {
            lastErrorMessage = "DisplayManager unavailable"
            return -1
        }

        val name = "PopFrameVD_${displayCounter++}"
        val errors = mutableListOf<String>()

        // Progressive flag tiers from most capable to most permissive for uid=2000 (com.android.shell)
        val flagTiers = listOf(
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH or
                VIRTUAL_DISPLAY_FLAG_TRUSTED,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
            0
        )

        var created: VirtualDisplay? = null
        for (flags in flagTiers) {
            created = tryCreateVirtualDisplay(dm, name, safeW, safeH, safeDpi, surface, flags, errors)
            if (created != null && (created.display?.displayId ?: -1) > 0) {
                break
            } else {
                created?.release()
                created = null
            }
        }

        if (created == null) {
            lastErrorMessage = errors.lastOrNull() ?: "VirtualDisplay creation denied by ROM"
            return -1
        }

        val displayId = created.display?.displayId ?: -1
        if (displayId <= 0) {
            created.release()
            lastErrorMessage = "Invalid VirtualDisplay ID ($displayId)"
            return -1
        }

        lastErrorMessage = ""
        synchronized(virtualDisplays) {
            virtualDisplays.put(displayId, created)
        }
        return displayId
    }

    private fun tryCreateVirtualDisplay(
        dm: DisplayManager,
        name: String,
        width: Int,
        height: Int,
        dpi: Int,
        surface: Surface,
        flags: Int,
        errors: MutableList<String>
    ): VirtualDisplay? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val viaConfig = runCatching {
                val cfg = VirtualDisplayConfig.Builder(name, width, height, dpi)
                    .setSurface(surface)
                    .setFlags(flags)
                    .build()
                dm.createVirtualDisplay(cfg)
            }.onFailure { err ->
                errors.add("flags=$flags: ${err.javaClass.simpleName}: ${err.message}")
            }.getOrNull()
            if (viaConfig != null) return viaConfig
        }

        return runCatching {
            dm.createVirtualDisplay(name, width, height, dpi, surface, flags)
        }.onFailure { err ->
            errors.add("flags=$flags: ${err.javaClass.simpleName}: ${err.message}")
        }.getOrNull()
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
                if (surface != null && surface.isValid) {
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
        val ok = runShellCommand(cmd)
        if (!ok) {
            lastErrorMessage = "am start --display $displayId failed for $safePkg"
        }
        return ok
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

    /**
     * Returns a Context whose package name is "com.android.shell" (matching uid=2000).
     * Using the raw systemContext ("android", uid=1000) causes AppOpsManager.checkPackage
     * SecurityExceptions inside DisplayManagerService on Android 12-16.
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun obtainShellContext(): Context? {
        val sysCtx = runCatching {
            val atClass = Class.forName("android.app.ActivityThread")
            var currentThread = atClass.getMethod("currentActivityThread").invoke(null)
            if (currentThread == null) {
                currentThread = atClass.getMethod("systemMain").invoke(null)
            }
            atClass.getMethod("getSystemContext").invoke(currentThread) as? Context
        }.getOrNull() ?: return null

        return runCatching {
            sysCtx.createPackageContext(
                "com.android.shell",
                Context.CONTEXT_IGNORE_SECURITY
            )
        }.getOrDefault(sysCtx)
    }

    /**
     * Unlocks hidden framework reflection (ActivityThread, InputEvent.setDisplayId,
     * InputManagerGlobal) inside the uid=2000 Shizuku UserService process on Android 9-16.
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun exemptHiddenApis() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        runCatching {
            val forName = Class::class.java.getDeclaredMethod("forName", String::class.java)
            val getDeclaredMethod = Class::class.java.getDeclaredMethod(
                "getDeclaredMethod",
                String::class.java,
                emptyArray<Class<*>>().javaClass
            )
            val vmRuntimeClass = forName.invoke(null, "dalvik.system.VMRuntime") as Class<*>
            val getRuntime = getDeclaredMethod.invoke(
                vmRuntimeClass,
                "getRuntime",
                emptyArray<Class<*>>()
            ) as java.lang.reflect.Method
            val setHiddenApiExemptions = getDeclaredMethod.invoke(
                vmRuntimeClass,
                "setHiddenApiExemptions",
                arrayOf(emptyArray<String>().javaClass)
            ) as java.lang.reflect.Method
            val runtime = getRuntime.invoke(null)
            setHiddenApiExemptions.invoke(runtime, arrayOf("L"))
        }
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
            process.waitFor() == 0
        }.getOrDefault(false)
    }

    companion object {
        private const val VIRTUAL_DISPLAY_FLAG_TRUSTED = 1 shl 10
        private const val VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH = 1 shl 6
        private const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }
}
