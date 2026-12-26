package retromacro.core

/**
 * A single-game MVP macro profile. The schema mirrors retroarch/v1's important fields,
 * but this object is built in code for M1; JSON import/export is M2 work.
 */
data class MacroProfile(
    val id: String,
    val title: String,
    val fps: Double,
    val coreAliases: Set<String>,
    val romPatterns: List<String>,
    val crc32Patterns: List<String> = emptyList(),
    val steps: List<MacroStep>
) {
    fun matches(context: GameContext): Boolean {
        val core = context.core.trim().lowercase()
        val rom = context.romStem.trim().lowercase()
        val coreMatches = coreAliases.any { core == it.trim().lowercase() }
        val romMatches = romPatterns.any { pattern ->
            rom == pattern.trim().lowercase().removeSuffix(".zip")
        }
        val crcMatches = crc32Patterns.isEmpty() ||
            context.crc32?.lowercase() in crc32Patterns.map { it.lowercase() }
        return coreMatches && romMatches && crcMatches
    }
}

/**
 * M1's only built-in macro: Ryu's light-punch Hadoken facing right.
 * R3 triggers this profile as-is, L3 compiles it with horizontal mirroring.
 */
object Sf2Hadoken {
    const val ID = "fbneo:sf2"
    const val TITLE = "Street Fighter II"
    const val FPS = 59.63
    const val TRIGGER_KEYCODE_NAME = "KEYCODE_BUTTON_THUMBR"
    const val MIRROR_TRIGGER_KEYCODE_NAME = "KEYCODE_BUTTON_THUMBL"

    val profile = MacroProfile(
        id = ID,
        title = TITLE,
        fps = FPS,
        // RetroArch 1.22.2 returns fb_alpha at runtime; older/profile docs use fbneo.
        coreAliases = setOf("fb_alpha", "fbneo"),
        romPatterns = listOf("sf2", "sf2ce", "sf2hf"),
        crc32Patterns = emptyList(),
        steps = listOf(
            MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.DOWN)),
            MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.DOWN, RetroPadButton.RIGHT)),
            MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.RIGHT)),
            // FBNeo "Classic" scheme: Y is a punch (keyboard token 'a').
            MacroStep(delay = 0, duration = 2, inputs = setOf(RetroPadButton.RIGHT, RetroPadButton.Y))
        )
    )
}
