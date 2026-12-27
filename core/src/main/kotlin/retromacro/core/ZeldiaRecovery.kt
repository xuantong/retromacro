package retromacro.core

/** Start-to-start times at normal speed. Non-Zeldia values are provisional. */
class ZeldiaRecovery {
    private val specials = setOf(GrdiansCombo.ACTION_SPECIAL_LR, GrdiansCombo.ACTION_SPECIAL_DU)
    private var previousHero: Guardian? = null
    private var generation = -1L
    private var readyAt = 0L

    fun completed(profile: String, trigger: MacroTrigger, epoch: Long, startedNanos: Long,
                  hero: Guardian = Guardian.ZELDIA, move: String = GrdiansCombo.profile.triggerBindings.getValue(trigger)) {
        val gapMs = when {
            profile != GrdiansCombo.ID -> 0L
            move == GrdiansCombo.ACTION_SPECIAL_LR -> 1200L
            move == GrdiansCombo.ACTION_SPECIAL_DU -> 1000L
            else -> 0L
        }
        previousHero = hero
        generation = epoch
        readyAt = startedNanos + gapMs * 1_000_000
    }

    fun remaining(trigger: MacroTrigger, epoch: Long, now: Long, hero: Guardian = Guardian.ZELDIA,
                  move: String = GrdiansCombo.profile.triggerBindings.getValue(trigger)): Long =
        if (move !in specials || hero != previousHero || epoch != generation) 0L else (readyAt - now).coerceAtLeast(0)
}
