package retromacro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetroArchStatusTest {
    @Test fun warriorsCanBeIdentifiedBeforePressingEvenWhenPaused() {
        for (rom in listOf("wof", "wof.zip")) {
            for (state in listOf("PLAYING", "PAUSED")) {
                val raw = "GET_STATUS $state mame,$rom"
                val seen = requireNotNull(RetroArchGameResolver.snapshot(raw))
                assertEquals(WofHero.game, MacroProfiles.find(seen.game))
                assertEquals(state == "PAUSED", seen.paused)
                if (seen.paused) assertNull(RetroArchGameResolver.parseStatus(raw))
            }
        }
        assertNull(RetroArchGameResolver.snapshot("GET_STATUS CONTENTLESS"))
        assertNull(RetroArchGameResolver.snapshot("GET_STATUS PAUSED mame,"))
        val other = requireNotNull(RetroArchGameResolver.snapshot("GET_STATUS PLAYING mame,dino"))
        assertEquals("mame:dino", MacroProfiles.find(other.game)?.id)
    }

    @Test fun pausedReplyIsVisibleToSetupButNeverEnablesMacros() {
        val host = java.net.InetAddress.getByName("127.0.0.1")
        java.net.DatagramSocket(0, host).use { socket ->
            socket.soTimeout = 3000
            val reply = "GET_STATUS PAUSED mame,dino"
            val task = java.util.concurrent.FutureTask {
                repeat(2) {
                    val packet = java.net.DatagramPacket(ByteArray(64), 64)
                    socket.receive(packet)
                    assertEquals("GET_STATUS", String(packet.data, 0, packet.length).trim())
                    val bytes = reply.toByteArray()
                    socket.send(java.net.DatagramPacket(bytes, bytes.size, packet.socketAddress))
                }
            }
            Thread(task).start()
            val client = RetroArchGameResolver(port = socket.localPort, timeoutMs = 2000)
            assertEquals(reply, client.queryStatus())
            assertNull(client.getCurrentGame())
            task.get()
        }
    }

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
