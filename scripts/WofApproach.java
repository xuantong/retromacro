import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import java.lang.reflect.Method;

/** Shell-only test helper for stepping right from a stationary, right-facing fixture. */
public final class WofApproach {
    public static void main(String[] args) throws Exception {
        int ms = Integer.parseInt(args[0]);
        if (ms < 1 || ms > 1500) throw new IllegalArgumentException("duration");
        Class<?> manager = Class.forName("android.hardware.input.InputManagerGlobal");
        Object instance = manager.getMethod("getInstance").invoke(null);
        Method inject = manager.getMethod("injectInputEvent", InputEvent.class, int.class);
        long down = SystemClock.uptimeMillis();
        try {
            send(instance, inject, down, KeyEvent.ACTION_DOWN);
            SystemClock.sleep(ms);
        } finally {
            send(instance, inject, down, KeyEvent.ACTION_UP);
        }
    }

    private static void send(Object instance, Method inject, long down, int action) throws Exception {
        KeyEvent event = new KeyEvent(down, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_DPAD_RIGHT,
                0, 0, 1, 0, 0, InputDevice.SOURCE_KEYBOARD);
        if (!Boolean.TRUE.equals(inject.invoke(instance, event, 0))) {
            throw new IllegalStateException("Direction rejected");
        }
    }
}
