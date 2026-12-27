package retromacro.core

enum class TriggerAdmission { START, QUEUED, REPLACED_PENDING }

/** One active request and at most one latest pending request; never an unbounded combo queue. */
class TriggerMailbox<T> {
    private var running = false
    private var pending: T? = null

    @Synchronized fun offer(request: T): TriggerAdmission {
        if (!running) {
            running = true
            return TriggerAdmission.START
        }
        val result = if (pending == null) TriggerAdmission.QUEUED else TriggerAdmission.REPLACED_PENDING
        pending = request
        return result
    }

    @Synchronized fun nextOrFinish(): T? {
        val next = pending
        pending = null
        if (next == null) running = false
        return next
    }

    @Synchronized fun pollPending(): T? = pending.also { pending = null }
    @Synchronized fun cancelPending() { pending = null }
    @Synchronized fun isRunning(): Boolean = running
}
