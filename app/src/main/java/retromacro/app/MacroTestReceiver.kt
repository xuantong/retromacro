package retromacro.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * DEBUG-only diagnostic trigger; disabled by BuildConfig.DEBUG guard in release.
 *
 * adb shell am broadcast -a retromacro.app.TRIGGER_TEST --ez mirror false
 * adb shell am broadcast -a retromacro.app.TRIGGER_TEST --ez cancel true
 */
class MacroTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        if (intent?.action != ACTION_TEST) return
        if (intent.getBooleanExtra("cancel", false)) {
            MacroRuntime.cancel("debug broadcast")
            return
        }
        val mirror = intent.getBooleanExtra("mirror", false)
        MacroRuntime.trigger(mirror = mirror, source = "debug-broadcast", force = true)
    }

    companion object {
        const val ACTION_TEST = "retromacro.app.TRIGGER_TEST"
    }
}
