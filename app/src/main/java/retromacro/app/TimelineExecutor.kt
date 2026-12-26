package retromacro.app

import android.os.SystemClock
import android.view.KeyEvent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport

data class TimelineItem(val offsetNanos: Long, val action: Int, val keyCode: Int)

/**
 * Executes an absolute-offset timeline on one dedicated Binder thread.
 * The entire sequence arrives in one IPC (IUserService.execute).
 * pressedDownTimes is used by releaseAll so cancellation/exception never leaves a stuck key.
 */
class TimelineExecutor(private val injectFn: (KeyEvent) -> Boolean) {
    private val cancelled = AtomicBoolean(false)
    private val running = AtomicBoolean(false)
    private val pressedDownTimes = ConcurrentHashMap<Int, Long>()

    @Volatile
    var lastFailureCount: Int = 0
        private set

    @Volatile
    var lastSource: Int = 0
        private set

    @Volatile
    var lastDeviceId: Int = -2147483648
        private set

    fun execute(items: List<TimelineItem>, source: Int, deviceId: Int) {
        if (!running.compareAndSet(false, true)) {
            throw IllegalStateException("TimelineExecutor is already running")
        }
        cancelled.set(false)
        lastFailureCount = 0
        lastSource = source
        lastDeviceId = deviceId
        val startNanos = SystemClock.elapsedRealtimeNanos()
        try {
            for (item in items) {
                if (cancelled.get()) break
                waitUntilNanos(startNanos + item.offsetNanos)
                if (cancelled.get()) break

                val nowMs = SystemClock.uptimeMillis()
                val downTime = if (item.action == KeyEvent.ACTION_DOWN) {
                    pressedDownTimes[item.keyCode] = nowMs
                    nowMs
                } else {
                    pressedDownTimes.remove(item.keyCode) ?: nowMs
                }
                val event = KeyEvent(
                    downTime, nowMs, item.action, item.keyCode,
                    0, 0, deviceId, 0, 0, source
                )
                val ok = runCatching { injectFn(event) }.getOrDefault(false)
                if (!ok) lastFailureCount++
            }
        } finally {
            releaseAll(source, deviceId)
            running.set(false)
        }
    }

    /**
     * Sets the cooperative cancel flag. The executing thread wakes from waitUntilNanos
     * (<= ~16ms), exits its loop and releases every pressed key in finally.
     */
    fun cancelAndRelease() {
        cancelled.set(true)
    }

    fun isRunning(): Boolean = running.get()

    private fun releaseAll(source: Int, deviceId: Int) {
        if (pressedDownTimes.isEmpty()) return
        val nowMs = SystemClock.uptimeMillis()
        for ((keyCode, downTime) in pressedDownTimes.entries.toList()) {
            pressedDownTimes.remove(keyCode)
            val up = KeyEvent(
                downTime, nowMs, KeyEvent.ACTION_UP, keyCode,
                0, 0, deviceId, 0, 0, source
            )
            runCatching { injectFn(up) }
        }
    }

    private fun waitUntilNanos(targetNanos: Long) {
        while (!cancelled.get()) {
            val remaining = targetNanos - SystemClock.elapsedRealtimeNanos()
            if (remaining <= 0L) return
            if (remaining > 2_000_000L) {
                try {
                    Thread.sleep((remaining - 1_000_000L) / 1_000_000L)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            } else {
                LockSupport.parkNanos(remaining)
            }
        }
    }
}
