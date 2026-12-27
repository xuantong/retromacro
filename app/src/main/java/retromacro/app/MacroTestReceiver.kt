package retromacro.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import retromacro.core.MacroTrigger
import retromacro.core.Guardian

/**
 * DEBUG-only diagnostic trigger; disabled by BuildConfig.DEBUG guard in release.
 *
 * adb shell am broadcast -a retromacro.app.TRIGGER_TEST --es trigger R1
 * adb shell am broadcast -a retromacro.app.TRIGGER_TEST --ez mirror false
 * adb shell am broadcast -a retromacro.app.TRIGGER_TEST --ez cancel true
 */
class MacroTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        if (intent?.action != ACTION_TEST) return
        intent.getStringExtra("facing")?.let { token ->
            val mode = runCatching { MacroRuntime.FacingMode.valueOf(token.uppercase()) }.getOrNull()
            if (mode == null) {
                MacroRuntime.log("debug-broadcast: unknown facing=$token")
                return
            }
            MacroRuntime.setFacingMode(mode)
            if (intent.getBooleanExtra("configureOnly", false)) return
        }
        if (intent.getBooleanExtra("cancel", false)) {
            MacroRuntime.cancel("debug broadcast")
            return
        }
        val explicit = intent.getStringExtra("trigger")
        val trigger = if (explicit != null) {
            MacroTrigger.fromToken(explicit) ?: run {
                MacroRuntime.log("debug-broadcast: unknown trigger=$explicit")
                return
            }
        } else {
            if (intent.getBooleanExtra("mirror", false)) MacroTrigger.L3 else MacroTrigger.R3
        }
        val hero = intent.getStringExtra("guardian")?.let { name ->
            Guardian.entries.firstOrNull { it.name == name } ?: return
        } ?: MacroRuntime.guardian()
        val estimate = intent.getStringExtra("estimate")?.let { value ->
            if (MacroRuntime.facingMode() != MacroRuntime.FacingMode.FOLLOW_INPUT) return
            retromacro.core.Facing.entries.firstOrNull { it.name == value } ?: return
        }
        val tempo = intent.getIntExtra("superFrames", 0)
        if (tempo !in 0..8 || (tempo != 0 && intent.getStringExtra("move") != "super")) return
        MacroRuntime.trigger(trigger, testSuperFrames = tempo, hero = hero, testEstimate = estimate, move = intent.getStringExtra("move"),
            source = intent.getStringExtra("requestLabel")?.take(80) ?: "debug-broadcast",
            force = intent.getBooleanExtra("force", false))
    }

    companion object {
        const val ACTION_TEST = "retromacro.app.TRIGGER_TEST"
    }
}
