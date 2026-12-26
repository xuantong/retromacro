package retromacro.core

/**
 * Reads the player-1 keyboard bindings from a RetroArch config.
 *
 * We deliberately do NOT assume RetroArch's defaults: the user may have changed them,
 * and "nul" disables a binding. The injected SOURCE_KEYBOARD events only work if the
 * token actually reaches the keyboard key that RetroArch listens for.
 */
object RetroArchKeyboard {
    /** RetroArch config key name for each logical RetroPad button. */
    val configKeyByButton: Map<RetroPadButton, String> = mapOf(
        RetroPadButton.UP to "input_player1_up",
        RetroPadButton.DOWN to "input_player1_down",
        RetroPadButton.LEFT to "input_player1_left",
        RetroPadButton.RIGHT to "input_player1_right",
        RetroPadButton.A to "input_player1_a",
        RetroPadButton.B to "input_player1_b",
        RetroPadButton.X to "input_player1_x",
        RetroPadButton.Y to "input_player1_y",
        RetroPadButton.LB to "input_player1_l",
        RetroPadButton.RB to "input_player1_r",
        RetroPadButton.START to "input_player1_start",
        RetroPadButton.SELECT to "input_player1_select",
        RetroPadButton.L3 to "input_player1_l3",
        RetroPadButton.R3 to "input_player1_r3"
    )

    /**
     * Parse simple `key = "value"` RetroArch config lines. Values are unquoted;
     * surrounding whitespace and quotes are stripped. Unknown/missing entries are ignored.
     */
    fun parseConfig(text: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val key = line.substring(0, eq).trim()
            var value = line.substring(eq + 1).trim()
            if (value.length >= 2 && value.first() == '"' && value.last() == '"')
                value = value.substring(1, value.length - 1)
            if (key.isNotEmpty()) result[key] = value
        }
        return result
    }

    /**
     * Resolve the Android KeyEvent key codes for the requested logical buttons.
     * Missing/unbound (`nul`) or unsupported key names throw rather than silently
     * producing an inert macro.
     */
    fun resolveKeyMap(
        config: Map<String, String>,
        buttons: Set<RetroPadButton> = configKeyByButton.keys
    ): Map<RetroPadButton, Int> {
        val result = linkedMapOf<RetroPadButton, Int>()
        for (button in buttons) {
            val configKey = configKeyByButton[button]
                ?: throw IllegalArgumentException("No config key for $button")
            val token = config[configKey]?.trim()
                ?: throw IllegalArgumentException("Missing $configKey in retroarch.cfg")
            val keyCode = androidKeyCodeForToken(token)
                ?: throw IllegalArgumentException("Unsupported or unbound keyboard token '$token' for $configKey")
            result[button] = keyCode
        }
        return result
    }

    /** Map RetroArch's keyboard token names to Android KeyEvent key codes. */
    fun androidKeyCodeForToken(token: String): Int? {
        val t = token.trim().lowercase()
        if (t == "nul" || t.isEmpty()) return null
        if (t.length == 1 && t[0] in 'a'..'z') return ANDROID_KEYCODE_A + (t[0] - 'a')
        return when (t) {
            "up" -> 19
            "down" -> 20
            "left" -> 21
            "right" -> 22
            "enter" -> 66
            "space" -> 62
            "escape" -> 111
            "rshift" -> 60
            "lshift" -> 59
            else -> null
        }
    }

    private const val ANDROID_KEYCODE_A = 29
}
