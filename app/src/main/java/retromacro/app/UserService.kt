package retromacro.app

import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import java.io.File
import retromacro.core.TimelineValidation
import kotlin.system.exitProcess

/**
 * Shizuku UserService (UID 2000 via adb backend). No Android Service declaration is needed:
 * Shizuku instantiates this AIDL Stub class in its own privileged process.
 */
class UserService : IUserService.Stub() {
    private val executor = TimelineExecutor { event -> InputInjector.inject(event) }
    private data class HeldDirection(val downTime: Long, val source: Int, val deviceId: Int)
    private val directionLock = Any()
    private val heldDirections = mutableMapOf<Int, HeldDirection>()

    override fun execute(
        offsetsNanos: LongArray,
        actions: IntArray,
        keyCodes: IntArray,
        source: Int,
        deviceId: Int,
        generation: Long,
        latenessBudgetNanos: Long
    ): String {
        TimelineValidation.validate(offsetsNanos, actions, keyCodes)
        check(InputInjector.prepare()) { "Input injector unavailable: ${InputInjector.lastError}" }
        val items = offsetsNanos.indices.map { i ->
            TimelineItem(offsetsNanos[i], actions[i], keyCodes[i])
        }
        Log.i(TAG, "execute events=${items.size} source=$source deviceId=$deviceId")
        val report = executor.execute(items, source, deviceId, generation, latenessBudgetNanos)
        Log.i(TAG, "execute outcome=${executor.lastReport?.outcome} failures=${executor.lastFailureCount} lateNs=${executor.lastReport?.maxLatenessNanos}")
        return report
    }

    override fun cancel() {
        Log.i(TAG, "cancel requested")
        executor.cancelAndRelease()
        releaseAllDirectionKeys()
    }

    override fun getCancellationGeneration(): Long = executor.generation()
    override fun getForegroundPackage(): String = ForegroundProbe.packageName()

    override fun installedArcadeGames(): Array<String> =
        ArcadeLaunch.games.keys.filter { File(ArcadeLaunch.rom(it)).isFile }.toTypedArray()

    override fun getInfo(): String =
        "pid=${android.os.Process.myPid()} uid=${android.os.Process.myUid()} " +
            "running=${executor.isRunning()} outcome=${executor.lastReport?.outcome ?: "none"} failures=${executor.lastFailureCount} " +
            "directions=${synchronized(directionLock) { heldDirections.size }} " +
            "foregroundError=${ForegroundProbe.lastError ?: "none"} " +
            InputInjector.describe()

    override fun readText(path: String): String {
        val file = File(path)
        require(file.length() <= 1_000_000L) { "file too large: ${file.length()}" }
        Log.i(TAG, "readText len=${file.length()} path=$path")
        return file.readText()
    }

    override fun holdDirectionKey(keyCode: Int, source: Int, deviceId: Int) {
        synchronized(directionLock) {
            if (heldDirections.containsKey(keyCode)) return
            val now = SystemClock.uptimeMillis()
            val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode,
                    0, 0, deviceId, 0, 0, source)
            val ok = runCatching { InputInjector.inject(down) }.getOrDefault(false)
            if (ok) heldDirections[keyCode] = HeldDirection(now, source, deviceId)
            Log.i(TAG, "holdDirection key=$keyCode ok=$ok held=${heldDirections.size}")
            check(ok) { "Direction injection failed: key=$keyCode ${InputInjector.lastError}" }
        }
    }

    override fun releaseDirectionKey(keyCode: Int) {
        synchronized(directionLock) {
            val held = heldDirections.remove(keyCode) ?: return
            val now = SystemClock.uptimeMillis()
            val up = KeyEvent(held.downTime, now, KeyEvent.ACTION_UP, keyCode,
                    0, 0, held.deviceId, 0, 0, held.source)
            runCatching { InputInjector.inject(up) }
            Log.i(TAG, "releaseDirection key=$keyCode held=${heldDirections.size}")
        }
    }

    override fun releaseAllDirectionKeys() {
        synchronized(directionLock) {
            if (heldDirections.isEmpty()) return
            val now = SystemClock.uptimeMillis()
            for ((keyCode, held) in heldDirections.entries.toList()) {
                val up = KeyEvent(held.downTime, now, KeyEvent.ACTION_UP, keyCode,
                        0, 0, held.deviceId, 0, 0, held.source)
                runCatching { InputInjector.inject(up) }
            }
            Log.i(TAG, "releaseAllDirections count=${heldDirections.size}")
            heldDirections.clear()
        }
    }

    override fun destroy() {
        Log.i(TAG, "destroy")
        executor.cancelAndRelease()
        releaseAllDirectionKeys()
        exitProcess(0)
    }

    companion object {
        private const val TAG = "RetroMacroUserService"
    }
}
