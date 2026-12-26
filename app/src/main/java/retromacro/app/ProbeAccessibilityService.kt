package retromacro.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.InputDevice
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * M0.5 Q4 probe: receive gamepad key events without consuming them.
 * Check `adb logcat -s RetroMacroProbe` or the in-app event log.
 */
class ProbeAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
            // Also try requesting joystick motion events on API 34+. Keys are the main
            // requirement for Q4; motion source is harmless if unsupported.
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                @Suppress("DEPRECATION")
                motionEventSources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK
            }
        }
        ProbeLog.append(filesDir, "SERVICE_CONNECTED flags=${serviceInfo.flags}")
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val kind = if ((event.source and InputDevice.SOURCE_GAMEPAD) != 0) "GAMEPAD_KEY" else "OTHER_KEY"
        ProbeLog.append(filesDir,
            "$kind action=${event.action} keyCode=${event.keyCode} " +
            "repeat=${event.repeatCount} deviceId=${event.deviceId} " +
            "source=0x${Integer.toHexString(event.source)}")
        return false // never consume the event; let RetroArch receive it
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            ProbeLog.append(filesDir, "WINDOW ${event.packageName}")
        }
    }

    override fun onInterrupt() {
        ProbeLog.append(filesDir, "SERVICE_INTERRUPT")
    }
}
