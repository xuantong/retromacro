package retromacro.app

import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import retromacro.core.GameContext
import retromacro.core.KeyAction
import retromacro.core.MacroAction
import retromacro.core.MacroProfiles
import retromacro.core.MacroScheduler
import retromacro.core.MacroTrigger
import retromacro.core.RetroArchGameResolver
import retromacro.core.RetroArchKeyboard
import retromacro.core.RetroPadButton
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
    fun trigger(trigger: MacroTrigger, source: String, force: Boolean = false): Boolean {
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
                runTrigger(trigger, source)
            } finally {
                busy.set(false)
            }
        }
        return true
    }

    /** Legacy call shape used by the UI/debug receiver: false=R3, true=L3. */
    fun trigger(mirror: Boolean, source: String, force: Boolean = false): Boolean =
        trigger(if (mirror) MacroTrigger.L3 else MacroTrigger.R3, source, force)

    fun cancel(reason: String) {
        log("cancel: $reason")
        runCatching { ShizukuManager.service?.cancel() }
            .onFailure { log("cancel failed: ${it.javaClass.simpleName}: ${it.message}") }
    }

    fun configFile(): File = File(CONFIG_PATH)

    /** Read the actual RA keyboard config and resolve the requested RetroPad buttons. */
    fun resolveKeyMap(buttons: Set<RetroPadButton>): Map<RetroPadButton, Int> {
        val file = configFile()
        val text = if (file.canRead()) {
            file.readText()
        } else {
            log("RA config direct read denied (scoped storage); reading via Shizuku UserService")
            ShizukuManager.readText(CONFIG_PATH)
        }
        val config = RetroArchKeyboard.parseConfig(text)
        return RetroArchKeyboard.resolveKeyMap(config, buttons)
    }

    fun describeKeyMap(): String = try {
        val needed = MacroProfiles.all
            .flatMap { p -> p.actions.flatMap { a -> MacroProfiles.requiredButtons(a) } }
            .toSet()
        val map = resolveKeyMap(needed)
        map.entries.joinToString(", ") { "${it.key}->${it.value}" }
    } catch (t: Throwable) {
        "RA config 读取/解析失败: ${t.javaClass.simpleName}: ${t.message}"
    }

    private fun runTrigger(trigger: MacroTrigger, source: String) {
        try {
            val game = RetroArchGameResolver().getCurrentGame()
            lastGame = game
            if (game == null) {
                log("$source: UDP GET_STATUS 没返回 PLAYING 游戏")
                return
            }
            val profile = MacroProfiles.find(game)
            if (profile == null) {
                log("$source: 当前游戏无匹配 profile core=${game.core} rom=${game.rom} crc=${game.crc32}")
                return
            }
            val action = profile.actionFor(trigger)
            if (action == null) {
                log("$source: trigger=${trigger.token} 未绑定 profile=${profile.id}")
                return
            }
            val service = ShizukuManager.service
            if (service == null) {
                log("$source: Shizuku UserService 未绑定")
                return
            }
            val keyMap = resolveKeyMap(MacroProfiles.requiredButtons(action))
            val timeline = MacroScheduler.compile(
                action.steps, profile.fps, mirrorHorizontal = action.mirrorHorizontal, keyMap = keyMap
            )
            val offsets = timeline.map { it.offsetNanos }.toLongArray()
            val actions = timeline.map {
                if (it.action == KeyAction.DOWN) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
            }.toIntArray()
            val keys = timeline.map { it.keyCode }.toIntArray()
            val started = SystemClock.elapsedRealtimeNanos()
            log("$source: execute profile=${profile.id} action=${action.id} " +
                    "mirror=${action.mirrorHorizontal} events=${timeline.size} " +
                    "keyMap=${keyMap.entries.joinToString(",")} deviceId=${deviceId()}")
            service.execute(offsets, actions, keys, InputDevice.SOURCE_KEYBOARD, deviceId())
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
            log("$source: timeline finished in ${elapsedMs}ms")
        } catch (t: Throwable) {
            log("$source error: ${t.javaClass.simpleName}: ${t.message}")
        }
    }
}
