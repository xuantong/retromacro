package retromacro.core

/**
 * M1's Street Fighter II macro profile: Ryu's light-punch Hadoken.
 *
 * "hadoken" faces right, "hadoken_mirror" is compiled with horizontal mirroring.
 * R3/R1 (and L3/L1 for mirror) are bound by triggerBindings for GameSir X5 Lite
 * (no L3/R3) as well as clickable-stick gamepads.
 */
object Sf2Hadoken {
    const val ID = "fbneo:sf2"
    const val TITLE = "Street Fighter II"
    const val FPS = 59.63
    const val TRIGGER_KEYCODE_NAME = "KEYCODE_BUTTON_THUMBR"
    const val MIRROR_TRIGGER_KEYCODE_NAME = "KEYCODE_BUTTON_THUMBL"

    private val steps = listOf(
        MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.DOWN)),
        MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.DOWN, RetroPadButton.RIGHT)),
        MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.RIGHT)),
        // FBNeo "Classic" scheme: Y is a punch (keyboard token 'a').
        MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.RIGHT, RetroPadButton.Y))
    )

    val profile = MacroProfile(
        id = ID,
        title = TITLE,
        fps = FPS,
        // RetroArch 1.22.2 returns fb_alpha at runtime; older/profile docs use fbneo.
        coreAliases = setOf("fb_alpha", "fbneo"),
        romPatterns = listOf("sf2", "sf2ce", "sf2hf"),
        actions = listOf(
            MacroAction("hadoken", "Hadoken (facing right)", steps, mirrorHorizontal = false),
            MacroAction("hadoken_mirror", "Hadoken (horizontal mirror)", steps, mirrorHorizontal = true)
        ),
        triggerBindings = mapOf(
            MacroTrigger.R3 to "hadoken",
            MacroTrigger.R1 to "hadoken",
            MacroTrigger.L3 to "hadoken_mirror",
            MacroTrigger.L1 to "hadoken_mirror",
            MacroTrigger.R2 to "hadoken_mirror"
        )
    )
}
