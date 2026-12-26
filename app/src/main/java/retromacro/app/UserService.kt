package retromacro.app

import android.util.Log
import java.io.File
import kotlin.system.exitProcess

/**
 * Shizuku UserService (UID 2000 via adb backend). No Android Service declaration is needed:
 * Shizuku instantiates this AIDL Stub class in its own privileged process.
 */
class UserService : IUserService.Stub() {
    private val executor = TimelineExecutor { event -> InputInjector.inject(event) }

    override fun execute(
        offsetsNanos: LongArray,
        actions: IntArray,
        keyCodes: IntArray,
        source: Int,
        deviceId: Int
    ) {
        require(offsetsNanos.size == actions.size && actions.size == keyCodes.size) {
            "timeline arrays must have the same length"
        }
        val items = offsetsNanos.indices.map { i ->
            TimelineItem(offsetsNanos[i], actions[i], keyCodes[i])
        }
        Log.i(TAG, "execute events=${items.size} source=$source deviceId=$deviceId")
        executor.execute(items, source, deviceId)
        Log.i(TAG, "execute done failures=${executor.lastFailureCount}")
    }

    override fun cancel() {
        Log.i(TAG, "cancel requested")
        executor.cancelAndRelease()
    }

    override fun getInfo(): String =
        "pid=${android.os.Process.myPid()} uid=${android.os.Process.myUid()} " +
            "running=${executor.isRunning()} failures=${executor.lastFailureCount} " +
            InputInjector.describe()

    override fun readText(path: String): String {
        val file = File(path)
        require(file.length() <= 1_000_000L) { "file too large: ${file.length()}" }
        Log.i(TAG, "readText len=${file.length()} path=$path")
        return file.readText()
    }

    override fun destroy() {
        Log.i(TAG, "destroy")
        executor.cancelAndRelease()
        exitProcess(0)
    }

    companion object {
        private const val TAG = "RetroMacroUserService"
    }
}
