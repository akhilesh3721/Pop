package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import com.example.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus(val label: String) {
    NOT_INSTALLED("Not Installed"),
    NOT_RUNNING("Not Running"),
    PERMISSION_REQUIRED("Needs Permission"),
    READY("Connected & Ready")
}

/**
 * Manages live Shizuku availability, permission requests, and binding to PopFrameShizukuService.
 */
object ShizukuBridge {

    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE_SHIZUKU = 7401

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var service: IPopFrameShizukuService? = null

    @Volatile
    private var pendingBind: CompletableDeferred<IPopFrameShizukuService?>? = null

    private var listenersRegistered = false

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatusInternal()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        refreshStatusInternal()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                refreshStatusInternal()
            }
        }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val iface = if (binder != null && binder.pingBinder()) {
                IPopFrameShizukuService.Stub.asInterface(binder)
            } else {
                null
            }
            service = iface
            pendingBind?.complete(iface)
            pendingBind = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    fun initialize(context: Context) {
        if (!listenersRegistered) {
            listenersRegistered = true
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
            }
        }
        refreshStatus(context)
    }

    fun refreshStatus(context: Context): ShizukuStatus {
        val installed = isShizukuInstalled(context)
        if (!installed) {
            _status.value = ShizukuStatus.NOT_INSTALLED
            return ShizukuStatus.NOT_INSTALLED
        }
        return refreshStatusInternal()
    }

    private fun refreshStatusInternal(): ShizukuStatus {
        val next = runCatching {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.isPreV11()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.READY
            } else {
                ShizukuStatus.PERMISSION_REQUIRED
            }
        }.getOrDefault(ShizukuStatus.NOT_RUNNING)
        _status.value = next
        return next
    }

    fun isShizukuInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun requestPermission(): Boolean {
        return runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                    _status.value = ShizukuStatus.READY
                    true
                } else {
                    Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                    true
                }
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun openShizukuAppOrStore(context: Context) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launchIntent) }
            return
        }
        val playIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(playIntent) }
    }

    suspend fun getOrBindService(context: Context): IPopFrameShizukuService? {
        service?.takeIf { runCatching { it.asBinder().pingBinder() }.getOrDefault(false) }?.let {
            return it
        }
        if (refreshStatus(context) != ShizukuStatus.READY) return null

        val deferred = CompletableDeferred<IPopFrameShizukuService?>()
        pendingBind = deferred

        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, PopFrameShizukuService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_vd")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val bound = runCatching {
            Shizuku.bindUserService(args, userServiceConnection)
            true
        }.getOrDefault(false)

        if (!bound) {
            pendingBind = null
            return null
        }

        return withTimeoutOrNull(4500L) {
            deferred.await()
        }
    }

    suspend fun enableSystemFlags(context: Context): Boolean = withContext(Dispatchers.IO) {
        val svc = getOrBindService(context) ?: return@withContext false
        runCatching { svc.enableSystemWindowFlags() }.getOrDefault(false)
    }
}
