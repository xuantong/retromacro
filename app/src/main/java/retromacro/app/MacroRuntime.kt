package retromacro.app

import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import retromacro.core.GameContext
import retromacro.core.KeyAction
import retromacro.core.MacroScheduler
import retromacro.core.RetroArchGameResolver
import retromacro.core.RetroArchKeyboard
import retromacro.core.RetroPadButton
import retromacro.core.Sf2Hadoken
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared app-process controller used by the AccessibilityService, the UI and
 * the debug broadcast receiver. Actual privileged key injection happens only
 * inside the Shizuku UserService.
 */
object MacroRuntime {
    const val CONFIG_PATH =
        "/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg"
    private const val PREFS = "retromacro"
    private const val KEY_DEVICE_ID = "keyboard_device_id"

    private lateinit var appContext: Context
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "retromacro-trigger").apply { isDaemon = true }
    }
    private val busy = AtomicBoolean(false)

    @Volatile
    var retroArchForeground: Boolean = false
        private set
    @Volatile
    var lastForegroundPackage: String? = null
        private set
    @Volatile
    var lastGame: GameContext? = null
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun log(message: String) {
        ProbeLog.append(appContext.filesDir, message)
    }

    fun deviceId(): Int =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_DEVICE_ID, 1)

    fun setDeviceId(value: Int) {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_DEVICE_ID, value).apply()
        log("keyboard deviceId=$value")
    }

    fun onForegroundPackage(packageName: String?) {
        lastForegroundPackage = packageName
        val now = packageName?.startsWith("com.retroarch") == true
        if (retroArchForeground && !now) {
            cancel("left RetroArch")
        }
        retroArchForeground = now
    }

    /** Manual diagnostics entry points bypass the foreground check, but never the UDP match. */
    fun trigger(mirror: Boolean, source: String, force: Boolean = false): Boolean {
        if (!force && !retroArchForeground) {
            log("$source blocked: RetroArch is not foreground")
            return false
        }
        if (!busy.compareAndSet(false, true)) {
            log("$source ignored: macro already running")
            return false
        }
        worker.execute {
            try {
                runTrigger(mirror, source)
            } finally {
                busy.set(false)
            }
        }
        return true
    }

    fun cancel(reason: String) {
        log("cancel: $reason")
        runCatching { ShizukuManager.service?.cancel() }
            .onFailure { log("cancel failed: ${it.javaClass.simpleName}: ${it.message}") }
    }

    fun configFile(): File = File(CONFIG_PATH)

    /** Read the actual RA keyboard config and resolve the four buttons used by SF2. */
    fun resolveSf2KeyMap(): Map<RetroPadButton, Int> {
        val file = configFile()
        val text = if (file.canRead()) {
            file.readText()
        } else {
            log("RA config direct read denied (scoped storage); reading via Shizuku UserService")
            ShizukuManager.readText(CONFIG_PATH)
        }
        val config = RetroArchKeyboard.parseConfig(text)
        return RetroArchKeyboard.resolveKeyMap(
            config,
            setOf(RetroPadButton.DOWN, RetroPadButton.LEFT, RetroPadButton.RIGHT, RetroPadButton.Y)
        )
    }

    fun describeKeyMap(): String = try {
        val map = resolveSf2KeyMap()
        map.entries.joinToString(", ") { "${it.key}->${it.value}" }
    } catch (t: Throwable) {
        "RA config 读取/解析失败: ${t.javaClass.simpleName}: ${t.message}"
    }

    private fun runTrigger(mirror: Boolean, source: String) {
        try {
            val game = RetroArchGameResolver().getCurrentGame()
            lastGame = game
            if (game == null) {
                log("$source: UDP GET_STATUS 没返回 PLAYING 游戏")
                return
            }
            val profile = Sf2Hadoken.profile
            if (!profile.matches(game)) {
                log("$source: 当前游戏不匹配 core=${game.core} rom=${game.rom} crc=${game.crc32}")
                return
            }
            val service = ShizukuManager.service
            if (service == null) {
                log("$source: Shizuku UserService 未绑定")
                return
            }
            val keyMap = resolveSf2KeyMap()
            val timeline = MacroScheduler.compile(
                profile.steps, profile.fps, mirrorHorizontal = mirror, keyMap = keyMap
            )
            val offsets = timeline.map { it.offsetNanos }.toLongArray()
            val actions = timeline.map {
                if (it.action == KeyAction.DOWN) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
            }.toIntArray()
            val keys = timeline.map { it.keyCode }.toIntArray()
            val started = SystemClock.elapsedRealtimeNanos()
            log("$source: execute mirror=$mirror events=${timeline.size} " +
                    "keyMap=${keyMap.entries.joinToString(",")} deviceId=${deviceId()}")
            service.execute(offsets, actions, keys, InputDevice.SOURCE_KEYBOARD, deviceId())
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
            log("$source: timeline finished in ${elapsedMs}ms")
        } catch (t: Throwable) {
            log("$source error: ${t.javaClass.simpleName}: ${t.message}")
        }
    }
}
