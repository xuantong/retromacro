package retromacro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MacroProfilesTest {
    @Test
    fun `find selects the profile by UDP game context`() {
        assertEquals(Sf2Hadoken.ID, MacroProfiles.find(GameContext("fb_alpha", "sf2"))?.id)
        assertEquals(GrdiansCombo.ID, MacroProfiles.find(GameContext("mame", "grdians"))?.id)
        assertNull(MacroProfiles.find(GameContext("mame", "sf2")))
        assertNull(MacroProfiles.find(GameContext("fb_alpha", "grdians")))
        assertNull(MacroProfiles.find(GameContext("unknown_core", "unknown_rom")))
    }

    @Test
    fun `sf2 trigger bindings select forward and mirrored actions`() {
        val p = Sf2Hadoken.profile
        assertEquals("hadoken", p.actionFor(MacroTrigger.R3)?.id)
        assertEquals("hadoken", p.actionFor(MacroTrigger.R1)?.id)
        assertEquals("hadoken_mirror", p.actionFor(MacroTrigger.L3)?.id)
        assertEquals("hadoken_mirror", p.actionFor(MacroTrigger.L1)?.id)
        assertEquals("hadoken_mirror", p.actionFor(MacroTrigger.R2)?.id)
    }

    @Test
    fun `required buttons follow horizontal mirror flag`() {
        val p = Sf2Hadoken.profile
        val forward = p.action("hadoken")!!
        val mirrored = p.action("hadoken_mirror")!!
        assertEquals(setOf(RetroPadButton.DOWN, RetroPadButton.RIGHT, RetroPadButton.Y),
            MacroProfiles.requiredButtons(forward))
        assertEquals(setOf(RetroPadButton.DOWN, RetroPadButton.LEFT, RetroPadButton.Y),
            MacroProfiles.requiredButtons(mirrored))

        val combo = GrdiansCombo.profile.action(GrdiansCombo.ACTION_ATTACK_COMBO)!!
        assertEquals(setOf(RetroPadButton.B), MacroProfiles.requiredButtons(combo))
    }
}
