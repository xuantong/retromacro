package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class TimelineRunnerTest {
    private val items = listOf(
        ScheduledKeyAction(0, KeyAction.DOWN, 54), ScheduledKeyAction(10, KeyAction.UP, 54),
        ScheduledKeyAction(20, KeyAction.DOWN, 54), ScheduledKeyAction(30, KeyAction.UP, 54)
    )

    private class Rig {
        var now = 100L
        var cancelled = false
        var wait: (Long) -> Unit = { now = maxOf(now, it) }
        var accept: (ScheduledKeyAction) -> Boolean = { true }
        val sent = mutableListOf<ScheduledKeyAction>()
        fun run(items: List<ScheduledKeyAction>, budget: Long = 5): ExecutionReport =
            TimelineRunner({ now }, { target, _ -> wait(target) }, {
                sent += it
                accept(it)
            }).run(items, { cancelled }, budget)
    }

    @Test fun `normal execution records every transition and exact timing`() {
        val rig = Rig()
        val report = rig.run(items)
        assertEquals(ExecutionOutcome.COMPLETED_INPUT, report.outcome)
        assertEquals(items, rig.sent)
        assertEquals(listOf(0L, 10L, 20L, 30L), report.timings.map { it.actualNanos })
        assertEquals(0L, report.maxLatenessNanos)
        assertEquals(30L, report.durationNanos)
    }

    @Test fun `stall before first event does not inject a catchup burst`() {
        val rig = Rig()
        rig.wait = { rig.now = it + 6 }
        val report = rig.run(items)
        assertEquals(ExecutionOutcome.TIMING_OVERRUN, report.outcome)
        assertEquals(6L, report.maxLatenessNanos)
        assertTrue(rig.sent.isEmpty())
    }

    @Test fun `stall while a key is held releases it and skips the rest`() {
        val rig = Rig()
        rig.wait = { rig.now = if (it > 100) it + 20 else it }
        val report = rig.run(items)
        assertEquals(ExecutionOutcome.TIMING_OVERRUN, report.outcome)
        assertEquals(listOf(KeyAction.DOWN, KeyAction.UP), rig.sent.map { it.action })
        assertTrue(report.timings.last().cleanup)
        assertEquals(0, report.cleanupFailures)
    }

    @Test fun `cancel during wait releases held keys without another down`() {
        val rig = Rig()
        rig.wait = { rig.now = it; if (it > 100) rig.cancelled = true }
        val report = rig.run(items)
        assertEquals(ExecutionOutcome.CANCELLED, report.outcome)
        assertEquals(2, rig.sent.size)
        assertTrue(report.timings.last().cleanup)
    }

    @Test fun `cancel before start injects nothing`() {
        val rig = Rig().apply { cancelled = true }
        assertEquals(ExecutionOutcome.CANCELLED, rig.run(items).outcome)
        assertTrue(rig.sent.isEmpty())
    }

    @Test fun `failed up is retried by cleanup and never reported complete`() {
        val rig = Rig()
        var ups = 0
        rig.accept = { it.action != KeyAction.UP || ++ups > 1 }
        val report = rig.run(items)
        assertEquals(ExecutionOutcome.INJECTION_FAILED, report.outcome)
        assertEquals(3, rig.sent.size)
        assertEquals(0, report.cleanupFailures)
        assertTrue(report.timings.last().cleanup)
        assertTrue(report.timings.last().accepted)
    }

    @Test fun `failed down is also released in case the backend partially accepted it`() {
        val rig = Rig()
        rig.accept = { it.action == KeyAction.UP }
        val report = rig.run(items)
        assertEquals(ExecutionOutcome.INJECTION_FAILED, report.outcome)
        assertEquals(listOf(KeyAction.DOWN, KeyAction.UP), rig.sent.map { it.action })
    }

    @Test fun `cleanup failures are visible`() {
        val rig = Rig()
        rig.accept = { false }
        val report = rig.run(items)
        assertEquals(ExecutionOutcome.INJECTION_FAILED, report.outcome)
        assertEquals(1, report.cleanupFailures)
    }

    @Test fun `simultaneous chord is not treated as overdue`() {
        val rig = Rig()
        val chord = listOf(ScheduledKeyAction(0, KeyAction.DOWN, 52), ScheduledKeyAction(0, KeyAction.DOWN, 54),
            ScheduledKeyAction(10, KeyAction.UP, 52), ScheduledKeyAction(10, KeyAction.UP, 54))
        assertEquals(ExecutionOutcome.COMPLETED_INPUT, rig.run(chord).outcome)
        assertEquals(chord, rig.sent)
    }

    @Test fun `exact lateness budget aborts instead of compressing a whole frame`() {
        val rig = Rig()
        rig.wait = { rig.now = it + 5 }
        assertEquals(ExecutionOutcome.TIMING_OVERRUN, rig.run(items).outcome)
        assertTrue(rig.sent.isEmpty())
    }
}
