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
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import retromacro.core.MacroTrigger
import retromacro.core.ControllerDirections

/**
 * M1 input trigger + foreground gate.
 *
 * - Shoulder triggers are consumed only while RetroArch is foreground.
 * - Profile bindings choose the action for each physical trigger.
 * - Input device removal / interruption / switching away from RetroArch cancels and releases.
 */
class MacroAccessibilityService : AccessibilityService(), InputManager.InputDeviceListener {
    private var inputManager: InputManager? = null
    private val deviceDirections = mutableMapOf<Int, Int>()
    private val consumedKeys = mutableSetOf<Pair<Int, Int>>()
    private var capturing = false

    private fun updateCapture() {
        if (android.os.Build.VERSION.SDK_INT < 34) return
        val enable = MacroRuntime.canRelayDirections()
        if (capturing == enable) return
        // Android diverts joystick events away from the game while subscribed.
        deviceDirections.clear()
        if (!enable) MacroRuntime.updateDirectionMask(0)
        serviceInfo = serviceInfo.apply {
            @Suppress("DEPRECATION")
            motionEventSources = if (enable) InputDevice.SOURCE_JOYSTICK else 0
        }
        capturing = enable
        MacroRuntime.log("joystick relay=$enable")
    }

    override fun onServiceConnected() {
        serviceInfo = serviceInfo.apply {
            flags = flags or FLAG_REQUEST_FILTER_KEY_EVENTS
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                @Suppress("DEPRECATION")
                motionEventSources = 0
            }
        }
        inputManager = (getSystemService(Context.INPUT_SERVICE) as? InputManager)?.also {
            it.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        }
        instance = this
        capturing = false
        updateCapture()
        MacroRuntime.log("MacroAccessibilityService connected flags=${serviceInfo.flags}")
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD) return false
        val identity = event.deviceId to event.keyCode
        if (event.action == KeyEvent.ACTION_UP && consumedKeys.remove(identity)) return true
        if (event.action == KeyEvent.ACTION_DOWN && identity in consumedKeys) return true
        val triggerKey = event.keyCode in setOf(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_BUTTON_THUMBL)
        if (!triggerKey) return false
        if (ShizukuManager.liveService() == null) return false
        if (!MacroRuntime.verifyForegroundNow()) return false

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
                    dispatchMacro(MacroTrigger.R3, "R3")
                }
                KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                    MacroRuntime.log("trigger L3 mirror keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    dispatchMacro(MacroTrigger.L3, "L3")
                }
                // GameSir X5 Lite has no clickable sticks (no R3/L3). Its LB/RB
                // produce KEYCODE_BUTTON_L1/R1; use them as the physical
                // forward/mirror triggers. RA config has player1 l/r_btn=nul,
                // so these are not gameplay buttons for this setup.
                KeyEvent.KEYCODE_BUTTON_R1 -> {
                    MacroRuntime.log("trigger R1 keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    dispatchMacro(MacroTrigger.R1, "R1")
                }
                KeyEvent.KEYCODE_BUTTON_L1 -> {
                    MacroRuntime.log("trigger L1 keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    dispatchMacro(MacroTrigger.L1, "L1")
                }
                KeyEvent.KEYCODE_BUTTON_R2 -> {
                    MacroRuntime.log("trigger R2 keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    dispatchMacro(MacroTrigger.R2, "R2")
                }
                KeyEvent.KEYCODE_BUTTON_L2 -> {
                    MacroRuntime.log("trigger L2 keyCode=${event.keyCode} deviceId=${event.deviceId}")
                    dispatchMacro(MacroTrigger.L2, "L2")
                }
                else -> MacroRuntime.log("gamepad DOWN keyCode=${event.keyCode} deviceId=${event.deviceId} " +
                        "source=0x${Integer.toHexString(event.source)}")
            }
        }
        if (shoulderTrigger && event.action == KeyEvent.ACTION_DOWN) consumedKeys.add(identity)
        return shoulderTrigger
    }

    private fun dispatchMacro(trigger: MacroTrigger, source: String) {
        // Runtime pauses relay during execution, then restores the latest physical state.
        MacroRuntime.trigger(trigger, source = source)
    }

    /**
     * RetroArch 1.22.2's Android driver did not act on GameSir X5 Lite
     * ABS_HAT0X/Y or left-stick axes in our tests, but AccessibilityService
     * does receive those MotionEvents (source 0x1000010, SOURCE_JOYSTICK).
     * Relay HAT and left-stick directions as keyboard arrow down/up events.
     * mask bits: 0=up, 1=down, 2=left, 3=right.
     */
    override fun onMotionEvent(event: MotionEvent) {
        if (!capturing) return
        val source = event.source
        if ((source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
            val hatx = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val haty = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val sx = event.getAxisValue(MotionEvent.AXIS_X)
            val sy = event.getAxisValue(MotionEvent.AXIS_Y)
            deviceDirections.remove(event.deviceId)
            deviceDirections[event.deviceId] = ControllerDirections.mask(hatx, haty, sx, sy)
            relayDirections()
        }
        super.onMotionEvent(event)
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
            if (ShizukuManager.liveService() != null) MacroRuntime.refreshForeground()
            else if (MacroRuntime.isRetroArch(pkg)) MacroRuntime.notifyDisconnected()
        }
    }

    override fun onInputDeviceAdded(deviceId: Int) {
        MacroRuntime.log("input device added id=$deviceId")
    }

    override fun onInputDeviceChanged(deviceId: Int) = Unit

    override fun onInputDeviceRemoved(deviceId: Int) {
        deviceDirections.remove(deviceId)
        consumedKeys.removeAll { it.first == deviceId }
        MacroRuntime.log("input device removed id=$deviceId -> cancel macro")
        MacroRuntime.cancel("input device removed id=$deviceId")
    }

    override fun onInterrupt() {
        deviceDirections.clear()
        MacroRuntime.log("AccessibilityService interrupted -> cancel macro")
        MacroRuntime.cancel("AccessibilityService interrupted")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        runCatching { inputManager?.unregisterInputDeviceListener(this) }
        MacroRuntime.cancel("AccessibilityService destroyed")
        super.onDestroy()
    }

    private fun relayDirections() {
        // Newest non-neutral device wins, avoiding contradictory inputs from two pads.
        MacroRuntime.updateDirectionMask(deviceDirections.values.lastOrNull { it != 0 } ?: 0)
    }

    companion object {
        @Volatile private var instance: MacroAccessibilityService? = null
        val connected get() = instance != null
        private val main = Handler(Looper.getMainLooper())
        fun refreshCapture() {
            main.post { instance?.updateCapture() }
        }
        private val IGNORED_OVERLAY_PACKAGES = setOf(
            "com.oplus.games",
            "com.coloros.smartsidebar",
            "com.android.systemui"
        )
    }
}
