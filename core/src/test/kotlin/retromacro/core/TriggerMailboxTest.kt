package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class TriggerMailboxTest {
    @Test fun `rapid presses keep exactly the latest pending trigger`() {
        val box = TriggerMailbox<String>()
        assertEquals(TriggerAdmission.START, box.offer("first"))
        assertEquals(TriggerAdmission.QUEUED, box.offer("second"))
        assertEquals(TriggerAdmission.REPLACED_PENDING, box.offer("third"))
        assertEquals("third", box.nextOrFinish())
        assertTrue(box.isRunning())
        assertNull(box.nextOrFinish())
        assertFalse(box.isRunning())
    }

    @Test fun `cancel discards pending work and retains active cleanup ownership`() {
        val box = TriggerMailbox<Int>()
        box.offer(1)
        box.offer(2)
        box.cancelPending()
        assertTrue(box.isRunning())
        assertNull(box.nextOrFinish())
        assertEquals(TriggerAdmission.START, box.offer(3))
    }
}
