package retromacro.app

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku

/**
 * Small wrapper around Shizuku's permission + UserService bind lifecycle.
 * The UserService runs as UID 2000 (or 0) and performs the actual injection.
 */
object ShizukuManager {
    private const val REQUEST_CODE = 0x5348
    private lateinit var app: Context
    private var initialized = false
    private var args: Shizuku.UserServiceArgs? = null

    @Volatile
    var service: IUserService? = null
        private set

    @Volatile
    var state: String = "Shizuku: not initialized"
        private set

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service = IUserService.Stub.asInterface(binder)
                state = "Shizuku UserService: connected"
                MacroRuntime.log("Shizuku UserService connected: ${name?.className}")
                MacroRuntime.refreshForeground()
                MacroRuntime.clearHeldDirections()
                MacroRuntime.refreshDirectionBindings()
            } else {
                state = "Shizuku UserService: invalid binder"
                MacroRuntime.log("Shizuku UserService: invalid binder")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            MacroRuntime.backendLost()
            state = "Shizuku UserService: disconnected"
            MacroRuntime.log("Shizuku UserService disconnected")
        }
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        app = context.applicationContext
        try {
            args = Shizuku.UserServiceArgs(ComponentName(app.packageName, UserService::class.java.name))
                .daemon(false)
                .processNameSuffix("macro")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE)

            Shizuku.addBinderReceivedListenerSticky {
                MacroRuntime.log("Shizuku binder received")
                refresh()
                if (hasPermission()) bind()
            }
            Shizuku.addBinderDeadListener {
                service = null
                MacroRuntime.backendLost()
                state = "Shizuku: binder dead"
                MacroRuntime.log("Shizuku binder dead")
            }
            Shizuku.addRequestPermissionResultListener { requestCode, grantResult ->
                if (requestCode == REQUEST_CODE) {
                    if (grantResult == PackageManager.PERMISSION_GRANTED) {
                        state = "Shizuku: permission granted"
                        bind()
                    } else {
                        state = "Shizuku: permission denied"
                    }
                }
            }
        } catch (t: Throwable) {
            state = "Shizuku init error: ${t.javaClass.simpleName}: ${t.message}"
            MacroRuntime.log(state)
        }
        refresh()
    }

    fun refresh(): String {
        if (!initialized) {
            state = "Shizuku: not initialized"
            return state
        }
        return try {
            val version = Shizuku.getVersion()
            state = when {
                service != null -> "Shizuku UserService: connected"
                version < 11 -> "Shizuku: server version $version (need >=11)"
                hasPermission() -> "Shizuku: permission granted, UserService not bound"
                else -> "Shizuku: running (API $version), permission not granted"
            }
            state
        } catch (t: Throwable) {
            state = "Shizuku: not running / binder unavailable"
            state
        }
    }

    fun hasPermission(): Boolean = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (t: Throwable) {
        false
    }

    fun running() = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun liveService() = service?.takeIf { it.asBinder().isBinderAlive }

    fun requestPermission() {
        try {
            if (Shizuku.isPreV11()) {
                state = "Shizuku pre-v11 is not supported"
                return
            }
            if (hasPermission()) {
                bind()
            } else {
                state = "Shizuku: requesting permission ..."
                Shizuku.requestPermission(REQUEST_CODE)
            }
        } catch (t: Throwable) {
            state = "Shizuku requestPermission error: ${t.javaClass.simpleName}: ${t.message}"
            MacroRuntime.log(state)
        }
    }

    fun bind() {
        if (!hasPermission()) {
            requestPermission()
            return
        }
        val a = args ?: run {
            state = "Shizuku: UserServiceArgs missing"
            return
        }
        try {
            if (Shizuku.getVersion() < 10) {
                state = "Shizuku UserService needs API 10+"
                return
            }
            Shizuku.bindUserService(a, connection)
            state = "Shizuku UserService: binding ..."
            MacroRuntime.log("Shizuku bindUserService requested")
        } catch (t: Throwable) {
            state = "Shizuku bind error: ${t.javaClass.simpleName}: ${t.message}"
            MacroRuntime.log(state)
        }
    }

    fun unbind() {
        val a = args ?: return
        MacroRuntime.cancel("UserService unbind")
        runCatching {
            Shizuku.unbindUserService(a, connection, true)
            service = null
            MacroRuntime.backendLost()
            state = "Shizuku UserService: unbound"
            MacroRuntime.log("Shizuku unbindUserService")
        }.onFailure {
            state = "Shizuku unbind error: ${it.javaClass.simpleName}: ${it.message}"
        }
    }

    /** Read a file in the shell-UID UserService (bypasses scoped storage in the app UID). */
    fun readText(path: String): String {
        val s = service ?: throw IllegalStateException("Shizuku UserService 未绑定")
        return s.readText(path)
    }
}
