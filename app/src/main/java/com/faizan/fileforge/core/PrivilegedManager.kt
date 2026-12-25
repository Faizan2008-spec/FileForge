package com.faizan.fileforge.core

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.faizan.fileforge.BuildConfig
import com.faizan.fileforge.IPrivilegedFsService
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import rikka.shizuku.Shizuku

object PrivilegedManager {
    private const val REQ_CODE = 1007

    private val _rootAvailable = MutableStateFlow(false)
    val rootAvailable: StateFlow<Boolean> = _rootAvailable

    private val _shizukuReady = MutableStateFlow(false)
    val shizukuReady: StateFlow<Boolean> = _shizukuReady

    private val _shizukuRunning = MutableStateFlow(false)
    val shizukuRunning: StateFlow<Boolean> = _shizukuRunning

    @Volatile
    var shizukuService: IPrivilegedFsService? = null
        private set

    private var appContext: Context? = null
    private var bound = false

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        _shizukuRunning.value = true
        if (hasShizukuPermission()) bindShizukuService()
    }

    private val binderDead = Shizuku.OnBinderDeadListener {
        _shizukuRunning.value = false
        _shizukuReady.value = false
        shizukuService = null
        bound = false
    }

    private val permResult = Shizuku.OnRequestPermissionResultListener { code, grantResult ->
        if (code == REQ_CODE && grantResult == PackageManager.PERMISSION_GRANTED) {
            bindShizukuService()
        }
    }

    private val serviceConn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                shizukuService = IPrivilegedFsService.Stub.asInterface(service)
                _shizukuReady.value = true
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shizukuService = null
            _shizukuReady.value = false
        }
    }

    private fun userServiceArgs(context: Context): Shizuku.UserServiceArgs {
        return Shizuku.UserServiceArgs(
            ComponentName(context.packageName, PrivilegedFsService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("pfs")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceived)
            Shizuku.addBinderDeadListener(binderDead)
            Shizuku.addRequestPermissionResultListener(permResult)
            _shizukuRunning.value = Shizuku.pingBinder()
            if (_shizukuRunning.value && hasShizukuPermission()) {
                bindShizukuService()
            }
        }
    }

    fun checkRoot(): Boolean {
        val ok = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        _rootAvailable.value = ok
        return ok
    }

    fun hasShizukuPermission(): Boolean {
        return runCatching {
            if (Shizuku.isPreV11()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun requestShizukuPermission() {
        runCatching {
            if (!Shizuku.pingBinder()) {
                _shizukuRunning.value = false
                return
            }
            _shizukuRunning.value = true
            if (hasShizukuPermission()) {
                bindShizukuService()
            } else {
                Shizuku.requestPermission(REQ_CODE)
            }
        }
    }

    fun bindShizukuService() {
        val ctx = appContext ?: return
        if (bound) return
        runCatching {
            Shizuku.bindUserService(userServiceArgs(ctx), serviceConn)
            bound = true
        }
    }

    fun destroy() {
        val ctx = appContext
        runCatching {
            if (bound && ctx != null) {
                Shizuku.unbindUserService(userServiceArgs(ctx), serviceConn, true)
                bound = false
            }
            Shizuku.removeBinderReceivedListener(binderReceived)
            Shizuku.removeBinderDeadListener(binderDead)
            Shizuku.removeRequestPermissionResultListener(permResult)
        }
    }
}
