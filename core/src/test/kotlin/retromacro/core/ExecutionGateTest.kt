package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class ExecutionGateTest {
    @Test fun `cancel rejects a timeline still being prepared`() {
        val gate = ExecutionGate()
        val generation = gate.generation()
        gate.cancel()
        assertThrows(IllegalStateException::class.java) { gate.begin(generation) }
        assertFalse(gate.isRunning())
    }

    @Test fun `running timeline observes cancellation and retains ownership until cleanup`() {
        val gate = ExecutionGate()
        val ticket = gate.begin(gate.generation())
        assertFalse(ticket.isCancelled())
        gate.cancel()
        assertTrue(ticket.isCancelled())
        assertTrue(gate.isRunning())
        assertThrows(IllegalStateException::class.java) { gate.begin(gate.generation()) }
        gate.finish(ticket)
        assertFalse(gate.isRunning())
        val next = gate.begin(gate.generation())
        assertFalse(next.isCancelled())
        assertTrue(ticket.isCancelled())
        gate.finish(next)
    }

    @Test fun `a concurrent start cannot reset cancellation`() {
        val gate = ExecutionGate()
        val generation = gate.generation()
        val ready = java.util.concurrent.CountDownLatch(1)
        val proceed = java.util.concurrent.CountDownLatch(1)
        val result = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val worker = Thread {
            ready.countDown()
            proceed.await()
            try { gate.begin(generation) } catch (t: Throwable) { result.set(t) }
        }
        worker.start()
        assertTrue(ready.await(2, java.util.concurrent.TimeUnit.SECONDS))
        gate.cancel()
        proceed.countDown()
        worker.join(2000)
        assertFalse(worker.isAlive)
        assertTrue(result.get() is IllegalStateException)
    }
}
