package retromacro.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import retromacro.core.MacroTrigger

/**
 * M1 input trigger + foreground gate.
 *
 * - XML and code both request key filtering; onKeyEvent always returns false (never swallow).
 * - R3 = Hadoken facing right, L3 = horizontally mirrored.
 * - Input device removal / interruption / switching away from RetroArch cancels and releases.
 */
class MacroAccessibilityService : AccessibilityService(), InputManager.InputDeviceListener {
    private var inputManager: InputManager? = null

    override fun onServiceConnected() {
        serviceInfo = serviceInfo.apply {
            flags = flags or FLAG_REQUEST_FILTER_KEY_EVENTS
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                @Suppress("DEPRECATION")
                motionEventSources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK
            }
        }
        inputManager = (getSystemService(Context.INPUT_SERVICE) as? InputManager)?.also {
            it.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        }
        MacroRuntime.log("MacroAccessibilityService connected flags=${serviceInfo.flags}")
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_GAMEPAD) == 0) return false

        // GameSir X5 Lite has no L3/R3: its four shoulder buttons (LB/RB/LT/RT)
        // are the macro triggers. RetroArch would otherwise map RB to a game
        // action and LT/RT to slow motion/fast forward. Consume all four
        // shoulder keys (DOWN and UP) so only the macro sees them; face
        // buttons/dpad/Start/Select return false and pass through unchanged.
        val shoulderTrigger = event.keyCode == KeyEvent.KEYCODE_BUTTON_R1 ||
                event.keyCode == KeyEvent.KEYCODE_BUTTON_L1 ||
                event.keyCode == KeyEvent.KEYCODE_BUTTON_R2 ||
                event.keyCode == KeyEvent.KEYCODE_BUTTON_L2

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_THUMBR -> {
                    MacroRuntime.log("trigger R3 keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    MacroRuntime.trigger(MacroTrigger.R3, source = "R3")
                }
                KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                    MacroRuntime.log("trigger L3 mirror keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    MacroRuntime.trigger(MacroTrigger.L3, source = "L3")
                }
                // GameSir X5 Lite has no clickable sticks (no R3/L3). Its LB/RB
                // produce KEYCODE_BUTTON_L1/R1; use them as the physical
                // forward/mirror triggers. RA config has player1 l/r_btn=nul,
                // so these are not gameplay buttons for this setup.
                KeyEvent.KEYCODE_BUTTON_R1 -> {
                    MacroRuntime.log("trigger R1 (X5 Lite forward) keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    MacroRuntime.trigger(MacroTrigger.R1, source = "R1")
                }
                KeyEvent.KEYCODE_BUTTON_L1 -> {
                    MacroRuntime.log("trigger L1 (X5 Lite mirror) keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    MacroRuntime.trigger(MacroTrigger.L1, source = "L1")
                }
                KeyEvent.KEYCODE_BUTTON_R2 -> {
                    MacroRuntime.log("trigger R2 (X5 Lite universal special 2) keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    MacroRuntime.trigger(MacroTrigger.R2, source = "R2")
                }
                KeyEvent.KEYCODE_BUTTON_L2 -> {
                    MacroRuntime.log("trigger L2 (X5 Lite guard A+B) keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    MacroRuntime.trigger(MacroTrigger.L2, source = "L2")
                }
                else -> MacroRuntime.log("gamepad DOWN keyCode=${event.keyCode} deviceId=${event.deviceId} " +
                        "source=0x${Integer.toHexString(event.source)}")
            }
        }
        return shoulderTrigger
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            // Oplus game assistant and similar system overlays fire their own
            // window-state events on top of RetroArch. Treating them as a real
            // app switch set retroArchForeground=false and made R3 a no-op on
            // this phone. Ignore these overlays; an actual launcher/other-app
            // window still updates the gate normally.
            if (pkg in IGNORED_OVERLAY_PACKAGES) return
            if (pkg != MacroRuntime.lastForegroundPackage) {
                MacroRuntime.onForegroundPackage(pkg)
                MacroRuntime.log("WINDOW $pkg")
            }
        }
    }

    override fun onInputDeviceAdded(deviceId: Int) {
        MacroRuntime.log("input device added id=$deviceId")
    }

    override fun onInputDeviceChanged(deviceId: Int) = Unit

    override fun onInputDeviceRemoved(deviceId: Int) {
        MacroRuntime.log("input device removed id=$deviceId -> cancel macro")
        MacroRuntime.cancel("input device removed id=$deviceId")
    }

    override fun onInterrupt() {
        MacroRuntime.log("AccessibilityService interrupted -> cancel macro")
        MacroRuntime.cancel("AccessibilityService interrupted")
    }

    override fun onDestroy() {
        runCatching { inputManager?.unregisterInputDeviceListener(this) }
        MacroRuntime.cancel("AccessibilityService destroyed")
        super.onDestroy()
    }

    companion object {
        private val IGNORED_OVERLAY_PACKAGES = setOf(
            "com.oplus.games",
            "com.coloros.smartsidebar",
            "com.android.systemui"
        )
    }
}
