package retromacro.app

import android.content.ComponentName
import android.annotation.SuppressLint
import android.os.Process

/** Metadata-only query in the shell/root process; no accessibility screen content is read. */
object ForegroundProbe {
    @Volatile var lastError: String? = null
        private set

    // This API is blocked in the target-SDK app process. It is only called by
    // the Shizuku UserService, whose shell/root process permits hidden APIs.
    @SuppressLint("BlockedPrivateApi")
    fun packageName(): String = try {
        check(Process.myUid() == 0 || Process.myUid() == 2000) { "Focused task probe requires shell/root UserService" }
        val manager = Class.forName("android.app.ActivityTaskManager").getDeclaredMethod("getService")
            .apply { isAccessible = true }.invoke(null)
        val method = manager.javaClass.methods.firstOrNull {
            it.parameterCount == 0 && it.name in setOf("getFocusedRootTaskInfo", "getFocusedStackInfo")
        } ?: error("Focused task API unavailable")
        val task = method.apply { isAccessible = true }.invoke(manager)
        val component = task?.javaClass?.getField("topActivity")?.get(task) as? ComponentName
        lastError = null
        component?.packageName.orEmpty()
    } catch (error: Exception) {
        lastError = "${error.javaClass.simpleName}: ${error.cause?.message ?: error.message}"
        ""
    }
}
