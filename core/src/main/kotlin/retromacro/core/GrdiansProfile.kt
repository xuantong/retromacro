package retromacro.core

/**
 * Guardians / Denjin Makai II (grdians.zip) on MAME 2003-Plus.
 *
 * The core reports its system as GET_STATUS PLAYING mame,grdians. With the
 * MAME2003-Plus Classic Gamepad layout RetroPad B maps to MAME Button1, which
 * is Attack for Zeldia. Four Attack presses (about 83 ms down, 117 ms gap)
 * produced a reproducible "03 HITS OVER" combo / 70 points in the phone test.
 *
 * Only Button1 is used in this action; no directions or other game buttons.
 * All four physical triggers are bound to it, including LB/RB (RetroPad L/R
 * -> MAME Button5/6), which grdians does not use, so the macro does not take
 * away any core game button.
 */
object GrdiansCombo {
    const val ID = "mame:grdians"
    const val TITLE = "Guardians / Denjin Makai II"
    const val FPS = 60.0
    const val ACTION_ATTACK_COMBO = "attack_combo"

    private val attackComboSteps = listOf(
        MacroStep(delay = 0, duration = 5, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 7, duration = 5, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 7, duration = 5, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 7, duration = 5, inputs = setOf(RetroPadButton.B))
    )

    val profile = MacroProfile(
        id = ID,
        title = TITLE,
        fps = FPS,
        // Verified actual GET_STATUS: "GET_STATUS PLAYING mame,grdians".
        coreAliases = setOf("mame"),
        romPatterns = listOf("grdians"),
        actions = listOf(
            MacroAction(ACTION_ATTACK_COMBO, "Zeldia Attack ×4 (3-hit combo)", attackComboSteps)
        ),
        triggerBindings = MacroTrigger.entries.associateWith { ACTION_ATTACK_COMBO }
    )
}
