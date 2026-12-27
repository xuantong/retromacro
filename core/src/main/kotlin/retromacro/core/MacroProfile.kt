package retromacro.core

/** Physical trigger tokens supported by MacroAccessibilityService. */
enum class MacroTrigger(val token: String) {
    R3("R3"),
    L3("L3"),
    R1("R1"),
    L1("L1"),
    R2("R2"),
    L2("L2");

    companion object {
        fun fromToken(token: String): MacroTrigger? =
            entries.firstOrNull { it.token == token.trim().uppercase() }
    }
}

/**
 * One named macro action. A profile may contain several (for example SF2's
 * forward and mirrored Hadoken) and trigger bindings choose which one runs.
 */
enum class Facing { LEFT, RIGHT }

data class MacroAction(
    val id: String,
    val title: String,
    val steps: List<MacroStep>,
    val mirrorHorizontal: Boolean = false,
    val relativeToFacing: Boolean = false
) {
    fun shouldMirror(facing: Facing): Boolean = mirrorHorizontal xor (relativeToFacing && facing == Facing.LEFT)
}

/**
 * Data-driven game profile: game matching + all macro actions + trigger bindings.
 * Profiles are plain Kotlin data so they can move to JSON/file loading later
 * without changing the runtime's selection logic.
 */
data class MacroProfile(
    val id: String,
    val title: String,
    val fps: Double,
    val coreAliases: Set<String>,
    val romPatterns: List<String>,
    val actions: List<MacroAction>,
    val crc32Patterns: List<String> = emptyList(),
    val triggerBindings: Map<MacroTrigger, String> = emptyMap()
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

    fun action(id: String): MacroAction? = actions.firstOrNull { it.id == id }

    fun actionFor(trigger: MacroTrigger): MacroAction? =
        triggerBindings[trigger]?.let { action(it) }
}
