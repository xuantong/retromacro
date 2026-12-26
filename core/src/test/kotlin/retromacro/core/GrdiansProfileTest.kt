package retromacro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrdiansProfileTest {
    private val profile = GrdiansCombo.profile

    @Test
    fun `matches the actual mame2003 plus runtime status`() {
        assertTrue(profile.matches(GameContext("mame", "grdians")))
        assertTrue(profile.matches(GameContext("MAME", "grdians.zip")))
    }

    @Test
    fun `does not match sf2 or another rom`() {
        assertFalse(profile.matches(GameContext("fb_alpha", "sf2")))
        assertFalse(profile.matches(GameContext("mame", "sf2")))
        assertFalse(profile.matches(GameContext("fb_alpha", "grdians")))
        assertFalse(profile.matches(GameContext("mame", "grdiansx")))
    }

    @Test
    fun `every supported physical trigger binds the attack combo`() {
        for (t in MacroTrigger.entries) {
            assertEquals("trigger $t", GrdiansCombo.ACTION_ATTACK_COMBO, profile.actionFor(t)?.id)
        }
    }

    @Test
    fun `attack combo is four B presses at the validated 80 and 120ms cadence`() {
        val action = profile.action(GrdiansCombo.ACTION_ATTACK_COMBO)!!
        val timeline = MacroScheduler.compile(
            action.steps, profile.fps, mirrorHorizontal = action.mirrorHorizontal, keyMap = mapOf(RetroPadButton.B to 54)
        )
        assertEquals(listOf(0L, 200_000_000L, 400_000_000L, 600_000_000L),
            timeline.filter { it.action == KeyAction.DOWN }.map { it.offsetNanos })
        assertEquals(683_333_333L, timeline.last().offsetNanos)
        assertTrue(timeline.all { it.keyCode == 54 })
        assertEquals(setOf(RetroPadButton.B), MacroProfiles.requiredButtons(action))
    }
}
