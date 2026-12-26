package retromacro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetroArchStatusTest {
    @Test
    fun `playing status with crc32`() {
        assertEquals(
            GameContext("fbneo", "sf2.zip", "12345678"),
            RetroArchGameResolver.parseStatus("GET_STATUS PLAYING fbneo,sf2.zip,crc32=12345678\n")
        )
    }

    @Test
    fun `playing status without crc32 (newer upstream)`() {
        assertEquals(
            GameContext("fbneo", "sf2.zip", null),
            RetroArchGameResolver.parseStatus("GET_STATUS PLAYING fbneo,sf2.zip")
        )
    }

    @Test
    fun `real RetroArch 1_22_2 response on emulator`() {
        // Observed from the emulator with the FBNeo core and sf2.zip loaded:
        // GET_STATUS PLAYING fb_alpha,sf2   (no crc32, no file extension, core is fb_alpha)
        val g = RetroArchGameResolver.parseStatus("GET_STATUS PLAYING fb_alpha,sf2")
        assertEquals(GameContext("fb_alpha", "sf2", null), g)
        assertEquals("sf2", g?.romStem)
        assertEquals("sf2", GameContext("fb_alpha", "sf2.zip").romStem)
    }

    @Test
    fun `rom name with spaces is preserved`() {
        assertEquals(
            "Street Fighter II (USA)",
            RetroArchGameResolver.parseStatus("GET_STATUS PLAYING fbneo,Street Fighter II (USA),crc32=abcd")?.rom
        )
    }

    @Test
    fun `contentless paused and malformed are null`() {
        assertNull(RetroArchGameResolver.parseStatus("GET_STATUS CONTENTLESS"))
        assertNull(RetroArchGameResolver.parseStatus("GET_STATUS PAUSED fbneo,sf2.zip,crc32=abcd"))
        assertNull(RetroArchGameResolver.parseStatus(""))
        assertNull(RetroArchGameResolver.parseStatus("GET_STATUS PLAYING "))
        assertNull(RetroArchGameResolver.parseStatus("GET_STATUS PLAYING onlycore"))
    }
}
