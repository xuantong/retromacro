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
    fun `four shoulder defaults map to the shared quick macros`() {
        assertEquals(GrdiansCombo.ACTION_ATTACK_COMBO, profile.actionFor(MacroTrigger.R1)?.id)
        assertEquals(GrdiansCombo.ACTION_SPECIAL_LR, profile.actionFor(MacroTrigger.L1)?.id)
        assertEquals(GrdiansCombo.ACTION_SPECIAL_DU, profile.actionFor(MacroTrigger.R2)?.id)
        assertEquals(GrdiansCombo.ACTION_GUARD_AB, profile.actionFor(MacroTrigger.L2)?.id)
        // Extra bindings for gamepads with clickable sticks.
        assertEquals(GrdiansCombo.ACTION_GUARD_AC, profile.actionFor(MacroTrigger.R3)?.id)
        assertEquals(GrdiansCombo.ACTION_DASH_FORWARD, profile.actionFor(MacroTrigger.L3)?.id)
        assertTrue(MacroTrigger.entries.all { profile.actionFor(it) != null })
    }

    @Test
    fun `all actions exist and carry the expected input buttons`() {
        assertEquals(setOf(RetroPadButton.B), buttons(GrdiansCombo.ACTION_ATTACK_COMBO))
        assertEquals(setOf(RetroPadButton.B, RetroPadButton.LEFT, RetroPadButton.RIGHT),
            buttons(GrdiansCombo.ACTION_SPECIAL_LR))
        assertEquals(setOf(RetroPadButton.B, RetroPadButton.DOWN, RetroPadButton.UP),
            buttons(GrdiansCombo.ACTION_SPECIAL_DU))
        assertEquals(setOf(RetroPadButton.A, RetroPadButton.B), buttons(GrdiansCombo.ACTION_GUARD_AB))
        assertEquals(setOf(RetroPadButton.B, RetroPadButton.Y), buttons(GrdiansCombo.ACTION_GUARD_AC))
        assertEquals(setOf(RetroPadButton.RIGHT), buttons(GrdiansCombo.ACTION_DASH_FORWARD))
        assertEquals(setOf(RetroPadButton.LEFT), buttons(GrdiansCombo.ACTION_DASH_BACK))
        assertEquals(setOf(RetroPadButton.RIGHT, RetroPadButton.A),
            buttons(GrdiansCombo.ACTION_JUMP_SHIFT_FORWARD))
    }

    private fun buttons(id: String): Set<RetroPadButton> =
        MacroProfiles.requiredButtons(profile.action(id)!!)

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
    }

    @Test
    fun `universal left-right special keeps attack held while tapping left then right`() {
        val action = profile.action(GrdiansCombo.ACTION_SPECIAL_LR)!!
        val keyMap = mapOf(RetroPadButton.B to 54, RetroPadButton.LEFT to 21, RetroPadButton.RIGHT to 22)
        val t = MacroScheduler.compile(action.steps, profile.fps, false, keyMap)
        assertEquals(setOf(54), stateAt(t, 20_000_000L))
        assertEquals(setOf(54, 21), stateAt(t, 70_000_000L))
        assertEquals(setOf(54), stateAt(t, 140_000_000L))
        assertEquals(setOf(54, 22), stateAt(t, 180_000_000L))
        assertEquals(setOf(54), stateAt(t, 240_000_000L))
        assertTrue(stateAt(t, 250_000_000L).isEmpty())
    }

    @Test
    fun `universal down-up special keeps attack held while tapping down then up`() {
        val action = profile.action(GrdiansCombo.ACTION_SPECIAL_DU)!!
        val keyMap = mapOf(RetroPadButton.B to 54, RetroPadButton.DOWN to 20, RetroPadButton.UP to 19)
        val t = MacroScheduler.compile(action.steps, profile.fps, false, keyMap)
        assertEquals(setOf(54, 20), stateAt(t, 70_000_000L))
        assertEquals(setOf(54, 19), stateAt(t, 180_000_000L))
        assertTrue(stateAt(t, 250_000_000L).isEmpty())
    }

    @Test
    fun `guard attacks press A plus B and A plus C together`() {
        val ab = profile.action(GrdiansCombo.ACTION_GUARD_AB)!!
        val tabs = MacroScheduler.compile(ab.steps, profile.fps, false,
            mapOf(RetroPadButton.A to 52, RetroPadButton.B to 54))
        assertEquals(setOf(52, 54), stateAt(tabs, 40_000_000L))
        assertTrue(stateAt(tabs, 90_000_000L).isEmpty())

        val ac = profile.action(GrdiansCombo.ACTION_GUARD_AC)!!
        val tac = MacroScheduler.compile(ac.steps, profile.fps, false,
            mapOf(RetroPadButton.Y to 29, RetroPadButton.B to 54))
        assertEquals(setOf(29, 54), stateAt(tac, 40_000_000L))
    }

    private fun stateAt(timeline: List<ScheduledKeyAction>, t: Long): Set<Int> {
        val down = mutableSetOf<Int>()
        for (a in timeline.filter { it.offsetNanos <= t }
            .sortedWith(compareBy<ScheduledKeyAction> { it.offsetNanos }
                .thenBy { if (it.action == KeyAction.UP) 0 else 1 })) {
            if (a.action == KeyAction.DOWN) down += a.keyCode else down -= a.keyCode
        }
        return down
    }
}
