package retromacro.core

/** Admission and cancellation share one lock so cancellation can never be reset by start. */
class ExecutionGate {
    private var epoch = 0L
    private var active: Ticket? = null

    inner class Ticket internal constructor(private val generation: Long) {
        fun isCancelled(): Boolean = synchronized(this@ExecutionGate) { generation != epoch }
    }

    @Synchronized fun generation(): Long = epoch

    @Synchronized fun begin(expectedGeneration: Long): Ticket {
        check(expectedGeneration == epoch) { "Timeline was cancelled before execution" }
        check(active == null) { "TimelineExecutor is already running" }
        return Ticket(epoch).also { active = it }
    }

    @Synchronized fun cancel() { epoch++ }

    @Synchronized fun finish(ticket: Ticket) {
        check(active === ticket) { "Unknown execution ticket" }
        active = null
    }

    @Synchronized fun isRunning(): Boolean = active != null
}
