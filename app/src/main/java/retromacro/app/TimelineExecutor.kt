package retromacro.app

import android.os.SystemClock
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import retromacro.core.ExecutionGate
import retromacro.core.ExecutionReport
import retromacro.core.KeyAction
import retromacro.core.ScheduledKeyAction
import retromacro.core.TimelineRunner
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.LockSupport

data class TimelineItem(val offsetNanos: Long, val action: Int, val keyCode: Int)

/** Android adapter around the JVM-tested runner. Reports input evidence, never game success. */
class TimelineExecutor(private val injectFn: (KeyEvent) -> Boolean) {
    private val gate = ExecutionGate()
    private val pressedDownTimes = ConcurrentHashMap<Int, Long>()
    @Volatile var lastFailureCount = 0
        private set
    @Volatile var lastSource = 0
        private set
    @Volatile var lastDeviceId = Int.MIN_VALUE
        private set
    @Volatile var lastReport: ExecutionReport? = null
        private set

    fun generation(): Long = gate.generation()
    fun isRunning(): Boolean = gate.isRunning()
    fun cancelAndRelease() { gate.cancel() }

    fun execute(items: List<TimelineItem>, source: Int, deviceId: Int, generation: Long, latenessBudget: Long): String {
        require(latenessBudget in 1..1_000_000_000L) { "invalid lateness budget" }
        val ticket = gate.begin(generation)
        try {
            // Failed cleanup is retained and retried before admitting fresh key downs.
            for (key in pressedDownTimes.keys.toList()) injectTransition(KeyAction.UP, key, lastSource, lastDeviceId)
            check(pressedDownTimes.isEmpty()) { "Previous key cleanup failed; new timeline blocked" }
            lastSource = source
            lastDeviceId = deviceId
            val runner = TimelineRunner(SystemClock::elapsedRealtimeNanos, ::waitUntilNanos) {
                injectTransition(it.action, it.keyCode, source, deviceId)
            }
            val report = runner.run(items.map {
                ScheduledKeyAction(it.offsetNanos, if (it.action == KeyEvent.ACTION_DOWN) KeyAction.DOWN else KeyAction.UP, it.keyCode)
            }, ticket::isCancelled, latenessBudget)
            lastReport = report
            lastFailureCount = report.timings.count { !it.accepted }
            return reportJson(report, latenessBudget)
        } finally {
            gate.finish(ticket)
        }
    }

    private fun injectTransition(action: KeyAction, key: Int, source: Int, deviceId: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        if (action == KeyAction.DOWN) pressedDownTimes.putIfAbsent(key, now)
        val event = KeyEvent(pressedDownTimes[key] ?: now, now,
            if (action == KeyAction.DOWN) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            key, 0, 0, deviceId, 0, 0, source)
        val ok = runCatching { injectFn(event) }.getOrDefault(false)
        if (ok && action == KeyAction.UP) pressedDownTimes.remove(key)
        return ok
    }

    private fun reportJson(report: ExecutionReport, budget: Long): String = JSONObject().apply {
        put("schemaVersion", 1)
        put("evidence", "input_injection_only")
        put("outcome", report.outcome.name)
        put("requestedEvents", report.requestedEvents)
        put("durationNanos", report.durationNanos)
        put("maxLatenessNanos", report.maxLatenessNanos)
        put("latenessBudgetNanos", budget)
        put("cleanupFailures", report.cleanupFailures)
        put("source", lastSource)
        put("deviceId", lastDeviceId)
        put("events", JSONArray().apply {
            for (timing in report.timings) put(JSONObject().apply {
                put("scheduledNanos", timing.event.offsetNanos)
                put("actualNanos", timing.actualNanos)
                put("action", timing.event.action.name)
                put("keyCode", timing.event.keyCode)
                put("accepted", timing.accepted)
                put("cleanup", timing.cleanup)
            })
        })
    }.toString()

    private fun waitUntilNanos(target: Long, cancelled: () -> Boolean) {
        while (!cancelled()) {
            val remaining = target - SystemClock.elapsedRealtimeNanos()
            if (remaining <= 0) return
            if (remaining > 2_000_000L) {
                try {
                    Thread.sleep(minOf(16L, (remaining - 1_000_000L) / 1_000_000L))
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    gate.cancel()
                    return
                }
            } else LockSupport.parkNanos(remaining)
        }
    }
}
