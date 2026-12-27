package retromacro.core

import org.junit.Assert.assertThrows
import org.junit.Test

class TimelineValidationTest {
    @Test fun `all shipped actions produce valid balanced timelines`() {
        for (profile in MacroProfiles.all) for (action in profile.actions) {
            val keys = RetroPadButton.entries.associateWith { it.ordinal + 1 }
            val timeline = MacroScheduler.compile(action.steps, profile.fps, action.mirrorHorizontal, keys)
            TimelineValidation.validate(timeline.map { it.offsetNanos }.toLongArray(),
                timeline.map { if (it.action == KeyAction.DOWN) 0 else 1 }.toIntArray(),
                timeline.map { it.keyCode }.toIntArray())
        }
    }

    @Test fun `invalid sizes and empty timelines fail`() {
        invalid(longArrayOf(), intArrayOf(), intArrayOf())
        invalid(longArrayOf(0), intArrayOf(), intArrayOf(1))
        val size = TimelineValidation.MAX_EVENTS + 1
        invalid(LongArray(size), IntArray(size), IntArray(size) { 1 })
    }

    @Test fun `negative descending and oversized offsets fail`() {
        invalid(longArrayOf(-1, 1), intArrayOf(0, 1), intArrayOf(1, 1))
        invalid(longArrayOf(10, 9), intArrayOf(0, 1), intArrayOf(1, 1))
        invalid(longArrayOf(0, MacroScheduler.MAX_TOTAL_NANOS + 1), intArrayOf(0, 1), intArrayOf(1, 1))
        invalid(longArrayOf(0, Long.MAX_VALUE), intArrayOf(0, 1), intArrayOf(1, 1))
    }

    @Test fun `unbalanced duplicate and invalid transitions fail`() {
        invalid(longArrayOf(0), intArrayOf(0), intArrayOf(1))
        invalid(longArrayOf(0), intArrayOf(1), intArrayOf(1))
        invalid(longArrayOf(0, 1), intArrayOf(0, 0), intArrayOf(1, 1))
        invalid(longArrayOf(0, 1), intArrayOf(0, 2), intArrayOf(1, 1))
        invalid(longArrayOf(0, 1), intArrayOf(0, 1), intArrayOf(0, 0))
    }

    @Test fun `same timestamp release and repress and exact duration limit work`() {
        TimelineValidation.validate(longArrayOf(0, 10, 10, MacroScheduler.MAX_TOTAL_NANOS),
            intArrayOf(0, 1, 0, 1), intArrayOf(1, 1, 1, 1))
    }

    private fun invalid(offsets: LongArray, actions: IntArray, keys: IntArray) {
        assertThrows(IllegalArgumentException::class.java) { TimelineValidation.validate(offsets, actions, keys) }
    }
}
