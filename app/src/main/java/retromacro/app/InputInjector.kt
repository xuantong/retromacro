package retromacro.app

import android.view.InputEvent
import android.view.KeyEvent
import java.lang.reflect.Method

/**
 * Runs inside the UserService process, which has no hidden-API restrictions.
 * Android 14+ uses InputManagerGlobal; older releases use InputManager.getInstance().
 */
object InputInjector {
    @Volatile
    private var manager: Any? = null
    private var injectMethod: Method? = null
    @Volatile
    var lastError: String? = null
        private set

    @Synchronized
    private fun ensureInitialized(): Boolean {
        if (manager != null && injectMethod != null) return true

        try {
            val cls = Class.forName("android.hardware.input.InputManagerGlobal")
            val inst = cls.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
            val m = cls.getMethod("injectInputEvent", InputEvent::class.java, Integer.TYPE)
            m.isAccessible = true
            manager = inst
            injectMethod = m
            lastError = null
            return true
        } catch (t: Throwable) {
            lastError = "InputManagerGlobal: ${t.javaClass.simpleName}: ${t.message}"
        }

        try {
            val cls = Class.forName("android.hardware.input.InputManager")
            val inst = cls.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
            val m = cls.getDeclaredMethod("injectInputEvent", InputEvent::class.java, Integer.TYPE)
            m.isAccessible = true
            manager = inst
            injectMethod = m
            lastError = null
            return true
        } catch (t: Throwable) {
            lastError = (lastError ?: "") + "; InputManager: ${t.javaClass.simpleName}: ${t.message}"
            return false
        }
    }

    @Synchronized
    fun inject(event: KeyEvent): Boolean {
        if (!ensureInitialized()) return false
        return try {
            // ASYNC mode (0) avoids making the timeline wait for InputDispatcher.
            injectMethod?.invoke(manager, event, 0) as? Boolean ?: false
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            false
        }
    }

    /** Resolve reflection before the timeline clock starts; never consume a frame doing first-use setup. */
    fun prepare(): Boolean = ensureInitialized()

    fun describe(): String = if (manager != null) "injector=ready" else "injector=${lastError ?: "not initialized"}"
}
