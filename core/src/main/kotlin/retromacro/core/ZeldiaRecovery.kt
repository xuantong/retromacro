package retromacro.core

/** Worker-owned, opt-in estimates for the stage-one Zeldia fixture at normal speed. */
class ZeldiaRecovery {
    private var previous: MacroTrigger? = null
    private var generation = -1L
    private var readyAt = 0L

    fun completed(profile: String, trigger: MacroTrigger, epoch: Long, startedNanos: Long) {
        val gapMs = when {
            profile != GrdiansCombo.ID -> 0L
            trigger == MacroTrigger.L1 -> 1200L
            trigger == MacroTrigger.R2 -> 1000L
            else -> 0L
        }
        previous = trigger
        generation = epoch
        readyAt = startedNanos + gapMs * 1_000_000
    }

    fun remaining(trigger: MacroTrigger, epoch: Long, now: Long): Long =
        if (trigger != previous || epoch != generation) 0L else (readyAt - now).coerceAtLeast(0)
}
