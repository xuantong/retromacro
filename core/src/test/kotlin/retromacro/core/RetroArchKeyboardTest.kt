package retromacro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RetroArchKeyboardTest {
    @Test
    fun `parses simple config lines and skips comments`() {
        val c = RetroArchKeyboard.parseConfig(
            """
            # comment
            input_player1_a = "x"
            input_player1_up = "up"
            input_player1_b = z
            """.trimIndent()
        )
        assertEquals("x", c["input_player1_a"])
        assertEquals("up", c["input_player1_up"])
        assertEquals("z", c["input_player1_b"])
    }

    @Test
    fun `defaults resolve to real Android key codes not the v04 z x a s claim`() {
        val config = mapOf(
            "input_player1_a" to "x",
            "input_player1_b" to "z",
            "input_player1_x" to "s",
            "input_player1_y" to "a",
            "input_player1_up" to "up",
            "input_player1_down" to "down",
            "input_player1_left" to "left",
            "input_player1_right" to "right"
        )
        val m = RetroArchKeyboard.resolveKeyMap(
            config,
            setOf(
                RetroPadButton.A, RetroPadButton.B, RetroPadButton.X, RetroPadButton.Y,
                RetroPadButton.UP, RetroPadButton.DOWN, RetroPadButton.LEFT, RetroPadButton.RIGHT
            )
        )
        assertEquals(52, m[RetroPadButton.A])   // x
        assertEquals(54, m[RetroPadButton.B])   // z
        assertEquals(47, m[RetroPadButton.X])   // s
        assertEquals(29, m[RetroPadButton.Y])   // a
        assertEquals(19, m[RetroPadButton.UP])
        assertEquals(20, m[RetroPadButton.DOWN])
        assertEquals(21, m[RetroPadButton.LEFT])
        assertEquals(22, m[RetroPadButton.RIGHT])
    }

    @Test
    fun `nul and unknown tokens are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            RetroArchKeyboard.resolveKeyMap(
                mapOf("input_player1_a" to "nul"),
                setOf(RetroPadButton.A)
            )
        }
        assertNull(RetroArchKeyboard.androidKeyCodeForToken("frobnicate"))
    }

    @Test
    fun `missing binding is rejected instead of silently dropped`() {
        assertThrows(IllegalArgumentException::class.java) {
            RetroArchKeyboard.resolveKeyMap(emptyMap(), setOf(RetroPadButton.A))
        }
    }
}
