package retromacro.core

/** The built-in game profiles and the small amount of shared lookup logic. */
object MacroProfiles {
    val all: List<MacroProfile> = listOf(Sf2Hadoken.profile, GrdiansCombo.profile) + ArcadePack.games

    fun find(game: GameContext): MacroProfile? = all.firstOrNull { it.matches(game) }

    fun findById(id: String): MacroProfile? = all.firstOrNull { it.id == id }

    /** RetroPad buttons whose RA keyboard bindings are needed for this action. */
    fun requiredButtons(action: MacroAction, facing: Facing = Facing.RIGHT): Set<RetroPadButton> =
        action.steps.flatMap { step ->
            step.inputs.map { if (action.shouldMirror(facing)) it.mirrorHorizontal() else it }
        }.toSet()
}
