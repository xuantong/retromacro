package retromacro.core

/** Logical RetroPad buttons. These are never Android key codes. */
enum class RetroPadButton(val token: String) {
    UP("UP"),
    DOWN("DOWN"),
    LEFT("LEFT"),
    RIGHT("RIGHT"),
    A("A"),
    B("B"),
    X("X"),
    Y("Y"),
    LB("LB"),
    RB("RB"),
    START("START"),
    SELECT("SELECT"),
    L3("L3"),
    R3("R3");

    fun mirrorHorizontal(): RetroPadButton = when (this) {
        LEFT -> RIGHT
        RIGHT -> LEFT
        else -> this
    }

    companion object {
        private val byToken = entries.associateBy { it.token }

        fun fromToken(token: String): RetroPadButton =
            byToken[token.trim().uppercase()]
                ?: throw IllegalArgumentException("Unknown RetroPad button: $token")
    }
}

/** One step of a macro. delay and duration are in emulated frames. */
data class MacroStep(
    val delay: Int,
    val duration: Int,
    val inputs: Set<RetroPadButton> = emptySet()
)

data class GameContext(
    val core: String,
    val rom: String,
    val crc32: String? = null
) {
    /**
     * RetroArch 1.22.2's real GET_STATUS returns e.g. `fb_alpha,sf2` (no `.zip`),
     * while playlists use `sf2.zip`. Normalise both to the same lowercase stem.
     */
    val romStem: String get() = rom.substringBeforeLast('.', rom).lowercase()
}

enum class KeyAction { DOWN, UP }

/** One scheduled key transition, relative to the moment the timeline starts. */
data class ScheduledKeyAction(
    val offsetNanos: Long,
    val action: KeyAction,
    val keyCode: Int
)
