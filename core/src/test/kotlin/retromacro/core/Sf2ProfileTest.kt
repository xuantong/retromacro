package retromacro.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Sf2ProfileTest {
    private val profile = Sf2Hadoken.profile

    @Test
    fun `matches real RetroArch fb_alpha and short rom name`() {
        assertTrue(profile.matches(GameContext("fb_alpha", "sf2")))
    }

    @Test
    fun `matches fbneo alias and zip extension`() {
        assertTrue(profile.matches(GameContext("fbneo", "sf2.zip")))
    }

    @Test
    fun `matches all three variant roms`() {
        for (rom in listOf("sf2", "sf2.zip", "sf2ce", "sf2hf")) {
            assertTrue(rom, profile.matches(GameContext("fb_alpha", rom)))
        }
    }

    @Test
    fun `does not match another core or another rom`() {
        assertFalse(profile.matches(GameContext("mame2003_plus", "sf2")))
        assertFalse(profile.matches(GameContext("fb_alpha", "kof98")))
        assertFalse(profile.matches(GameContext("fb_alpha", "sf2_notreally")))
    }

    @Test
    fun `crc is ignored when profile crc list is empty`() {
        assertTrue(profile.matches(GameContext("fb_alpha", "sf2", "deadbeef")))
        assertTrue(profile.matches(GameContext("fb_alpha", "sf2", null)))
    }

    @Test
    fun `crc is checked when supplied by profile`() {
        val p = profile.copy(crc32Patterns = listOf("DEADBEEF"))
        assertTrue(p.matches(GameContext("fb_alpha", "sf2", "deadbeef")))
        assertFalse(p.matches(GameContext("fb_alpha", "sf2", "00000000")))
        assertFalse(p.matches(GameContext("fb_alpha", "sf2", null)))
    }
}
