package retromacro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroSchedulerTest {
    private val keyMap = mapOf(
        RetroPadButton.UP to 1,
        RetroPadButton.DOWN to 2,
        RetroPadButton.LEFT to 3,
        RetroPadButton.RIGHT to 4,
        RetroPadButton.A to 5,
        RetroPadButton.B to 6,
        RetroPadButton.X to 7,
        RetroPadButton.Y to 8
    )

    private fun stateAt(timeline: List<ScheduledKeyAction>, t: Long): Set<Int> {
        val down = mutableSetOf<Int>()
        for (a in timeline.filter { it.offsetNanos <= t }
            .sortedWith(compareBy<ScheduledKeyAction> { it.offsetNanos }.thenBy { if (it.action == KeyAction.UP) 0 else 1 })) {
            if (a.action == KeyAction.DOWN) down += a.keyCode else down -= a.keyCode
        }
        return down
    }

    @Test
    fun `hadoken sample keeps shared direction held`() {
        val steps = listOf(
            MacroStep(0, 2, setOf(RetroPadButton.DOWN)),
            MacroStep(0, 2, setOf(RetroPadButton.DOWN, RetroPadButton.RIGHT)),
            MacroStep(0, 2, setOf(RetroPadButton.RIGHT)),
            MacroStep(0, 2, setOf(RetroPadButton.RIGHT, RetroPadButton.Y))
        )
        val t = MacroScheduler.compile(steps, 60.0, false, keyMap)
        assertEquals(listOf(0L, 33_333_333L, 66_666_667L, 100_000_000L, 133_333_333L), t.map { it.offsetNanos }.distinct())

        assertTrue(stateAt(t, 10) == setOf(2))
        assertTrue(stateAt(t, 40_000_000) == setOf(2, 4))
        assertTrue(stateAt(t, 70_000_000) == setOf(4))
        assertTrue(stateAt(t, 120_000_000) == setOf(4, 8))
        assertTrue(stateAt(t, 200_000_000).isEmpty())

        // DOWN must never be released before it is actually replaced.
        val downUp = t.first { it.action == KeyAction.UP && it.keyCode == 2 }.offsetNanos
        assertEquals(66_666_667L, downUp)
    }

    @Test
    fun `delay releases previous inputs then waits before next press`() {
        val steps = listOf(
            MacroStep(0, 2, setOf(RetroPadButton.DOWN)),
            MacroStep(1, 1, setOf(RetroPadButton.RIGHT))
        )
        val t = MacroScheduler.compile(steps, 100.0, false, keyMap) // 10 ms/frame
        assertEquals(20_000_000L, t.first { it.action == KeyAction.UP && it.keyCode == 2 }.offsetNanos)
        assertEquals(30_000_000L, t.first { it.action == KeyAction.DOWN && it.keyCode == 4 }.offsetNanos)
        assertEquals(40_000_000L, t.first { it.action == KeyAction.UP && it.keyCode == 4 }.offsetNanos)
    }

    @Test
    fun `mirror swaps left and right only`() {
        val steps = listOf(MacroStep(0, 1, setOf(RetroPadButton.LEFT, RetroPadButton.A)))
        val normal = MacroScheduler.compile(steps, 1000.0, false, keyMap)
        val mirrored = MacroScheduler.compile(steps, 1000.0, true, keyMap)
        assertTrue(normal.any { it.action == KeyAction.DOWN && it.keyCode == 3 })
        assertTrue(mirrored.any { it.action == KeyAction.DOWN && it.keyCode == 4 })
        assertTrue(mirrored.none { it.action == KeyAction.DOWN && it.keyCode == 3 })
        assertTrue(mirrored.any { it.action == KeyAction.DOWN && it.keyCode == 5 })
    }

    @Test
    fun `unknown input fails loudly rather than silently dropping`() {
        val steps = listOf(MacroStep(0, 1, setOf(RetroPadButton.UP)))
        assertThrows(IllegalArgumentException::class.java) {
            MacroScheduler.compile(steps, 60.0, false, mapOf(RetroPadButton.UP to 1).minus(RetroPadButton.UP))
        }
    }

    @Test
    fun `invalid duration and invalid fps are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MacroScheduler.compile(listOf(MacroStep(0, 0, setOf(RetroPadButton.A))), 60.0, false, keyMap)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MacroScheduler.compile(listOf(MacroStep(0, 1, setOf(RetroPadButton.A))), 0.0, false, keyMap)
        }
    }

    @Test
    fun `over 5 seconds is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            MacroScheduler.compile(listOf(MacroStep(0, 301, setOf(RetroPadButton.A))), 60.0, false, keyMap)
        }
    }
}
