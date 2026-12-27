package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class FacingTest {
    @Test fun `relative special reverses horizontal order when facing left`() {
        val action = GrdiansCombo.profile.action(GrdiansCombo.ACTION_SPECIAL_LR)!!
        val keys = mapOf(RetroPadButton.B to 54, RetroPadButton.LEFT to 21, RetroPadButton.RIGHT to 22)
        fun directions(facing: Facing) = MacroScheduler.compile(action.steps, 60.0, action.shouldMirror(facing), keys)
            .filter { it.action == KeyAction.DOWN && it.keyCode != 54 }.map { it.keyCode }
        assertEquals(listOf(21, 22), directions(Facing.RIGHT))
        assertEquals(listOf(22, 21), directions(Facing.LEFT))
    }

    @Test fun `required key bindings follow relative facing`() {
        val action = GrdiansCombo.profile.action(GrdiansCombo.ACTION_DASH_FORWARD)!!
        assertEquals(setOf(RetroPadButton.RIGHT), MacroProfiles.requiredButtons(action, Facing.RIGHT))
        assertEquals(setOf(RetroPadButton.LEFT), MacroProfiles.requiredButtons(action, Facing.LEFT))
    }

    @Test fun `sf2 explicit mirror bindings stay absolute`() {
        val forward = Sf2Hadoken.profile.action("hadoken")!!
        val mirror = Sf2Hadoken.profile.action("hadoken_mirror")!!
        assertFalse(forward.shouldMirror(Facing.LEFT))
        assertTrue(mirror.shouldMirror(Facing.RIGHT))
        assertTrue(mirror.shouldMirror(Facing.LEFT))
    }
}
