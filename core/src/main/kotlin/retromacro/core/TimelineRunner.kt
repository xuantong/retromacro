package retromacro.core

enum class ExecutionOutcome { COMPLETED_INPUT, CANCELLED, TIMING_OVERRUN, INJECTION_FAILED, CLEANUP_FAILED }

data class EventTiming(
    val event: ScheduledKeyAction,
    val actualNanos: Long,
    val accepted: Boolean,
    val cleanup: Boolean = false
)

/** COMPLETED_INPUT describes injected input only; it is never proof of an in-game move. */
data class ExecutionReport(
    val outcome: ExecutionOutcome,
    val requestedEvents: Int,
    val timings: List<EventTiming>,
    val durationNanos: Long,
    val maxLatenessNanos: Long,
    val cleanupFailures: Int
)

/** Pure execution engine with a replaceable clock, waiter and input backend. */
class TimelineRunner(
    private val nowNanos: () -> Long,
    private val waitUntil: (Long, () -> Boolean) -> Unit,
    private val inject: (ScheduledKeyAction) -> Boolean
) {
    fun run(items: List<ScheduledKeyAction>, isCancelled: () -> Boolean, maxLatenessNanos: Long): ExecutionReport {
        require(maxLatenessNanos > 0) { "lateness budget must be positive" }
        TimelineValidation.validate(items.map { it.offsetNanos }.toLongArray(),
            items.map { if (it.action == KeyAction.DOWN) 0 else 1 }.toIntArray(),
            items.map { it.keyCode }.toIntArray())
        val started = nowNanos()
        val held = linkedSetOf<Int>()
        val timings = mutableListOf<EventTiming>()
        var outcome = ExecutionOutcome.COMPLETED_INPUT
        var maxLate = 0L
        var cleanupFailures = 0
        try {
            for (item in items) {
                if (isCancelled()) { outcome = ExecutionOutcome.CANCELLED; break }
                waitUntil(started + item.offsetNanos, isCancelled)
                if (isCancelled()) { outcome = ExecutionOutcome.CANCELLED; break }
                val actual = nowNanos() - started
                val late = (actual - item.offsetNanos).coerceAtLeast(0L)
                maxLate = maxOf(maxLate, late)
                // Never squeeze overdue DOWN/UP transitions into a catch-up burst.
                if (late >= maxLatenessNanos) { outcome = ExecutionOutcome.TIMING_OVERRUN; break }
                if (item.action == KeyAction.DOWN) held.add(item.keyCode)
                val ok = runCatching { inject(item) }.getOrDefault(false)
                timings += EventTiming(item, actual, ok)
                if (!ok) { outcome = ExecutionOutcome.INJECTION_FAILED; break }
                if (item.action == KeyAction.UP) held.remove(item.keyCode)
            }
        } finally {
            for (key in held) {
                val actual = nowNanos() - started
                val up = ScheduledKeyAction(actual, KeyAction.UP, key)
                val ok = runCatching { inject(up) }.getOrDefault(false)
                timings += EventTiming(up, actual, ok, cleanup = true)
                if (!ok) cleanupFailures++
            }
        }
        if (outcome == ExecutionOutcome.COMPLETED_INPUT && cleanupFailures > 0) outcome = ExecutionOutcome.CLEANUP_FAILED
        return ExecutionReport(outcome, items.size, timings, nowNanos() - started, maxLate, cleanupFailures)
    }
}
