package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class ZeldiaRecoveryTest {
    private val recovery = ZeldiaRecovery()

    @Test fun repeatUsesStartTimeAndSeparateWindows() {
        recovery.completed(GrdiansCombo.ID, MacroTrigger.L1, 1, 100)
        assertEquals(950_000_000L, recovery.remaining(MacroTrigger.L1, 1, 250_000_100))
        assertEquals(0L, recovery.remaining(MacroTrigger.L1, 1, 1_200_000_100))
        recovery.completed(GrdiansCombo.ID, MacroTrigger.R2, 1, 0)
        assertEquals(100_000_000L, recovery.remaining(MacroTrigger.R2, 1, 900_000_000))
    }

    @Test fun cancelOtherActionsAndOtherProfilesNeverInheritDelay() {
        recovery.completed(GrdiansCombo.ID, MacroTrigger.L1, 1, 0)
        assertEquals(0L, recovery.remaining(MacroTrigger.L1, 2, 1))
        assertEquals(1_199_999_999L, recovery.remaining(MacroTrigger.R2, 1, 1))
        assertEquals(0L, recovery.remaining(MacroTrigger.L2, 1, 1))
        recovery.completed("sf2", MacroTrigger.L1, 1, 0)
        assertEquals(0L, recovery.remaining(MacroTrigger.L1, 1, 1))
    }

    @Test fun latestDuringRecoveryDoesNotReleaseWorker() {
        val box = TriggerMailbox<Int>()
        box.offer(1)
        box.offer(2)
        box.offer(3)
        assertEquals(3, box.pollPending())
        assertNull(box.pollPending())
        assertTrue(box.isRunning())
        assertNull(box.nextOrFinish())
        assertFalse(box.isRunning())
    }
}
