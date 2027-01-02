package retromacro.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test

class WofPauseTest {
    private class Game {
        @Volatile var paused = false
        @Volatile var rom = "wof"
        @Volatile var foreground = true
        @Volatile var toggles = 0
        @Volatile var ignoreToggle = false
        var saves = 0
    }

    private fun play(check: Game.(WofPause) -> Unit) {
        val game = Game()
        DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { socket ->
            val server = thread(isDaemon = true) {
                while (!socket.isClosed) {
                    val packet = DatagramPacket(ByteArray(128), 128)
                    try { socket.receive(packet) } catch (_: SocketException) { break }
                    when (String(packet.data, 0, packet.length).trim()) {
                        "GET_STATUS" -> {
                            val state = if (game.paused) "PAUSED" else "PLAYING"
                            val bytes = "GET_STATUS $state mame,${game.rom}".toByteArray()
                            socket.send(DatagramPacket(bytes, bytes.size, packet.socketAddress))
                        }
                        "PAUSE_TOGGLE" -> {
                            game.toggles++
                            if (!game.ignoreToggle) game.paused = !game.paused
                        }
                    }
                }
            }
            try {
                game.check(WofPause(RetroArchGameResolver(port = socket.localPort)) { game.foreground })
            } finally {
                socket.close()
                server.join(1000)
            }
        }
    }

    @Test fun onlyResumeAnOwnedPause() = play { panel ->
        assertTrue(panel.enter())
        assertTrue(paused)
        assertEquals(WofPause.Exit(true, true), panel.leave { saves++ })
        assertFalse(paused)
        assertEquals(2, toggles)
        paused = true
        assertTrue(panel.enter())
        panel.leave {}
        assertTrue(paused)
        assertEquals(2, toggles)
        assertEquals(1, saves)
    }

    @Test fun doNotEditAnotherGameOrResumeAfterLosingFocus() = play { panel ->
        rom = "dino"
        assertFalse(panel.enter())
        assertEquals(0, toggles)
        rom = "wof"
        assertTrue(panel.enter())
        foreground = false
        assertFalse(panel.leave { saves++ }.valid)
        assertEquals(1, toggles)
        foreground = true
        assertTrue(panel.enter())
        rom = "dino"
        assertFalse(panel.leave { saves++ }.valid)
        assertEquals(0, saves)
    }

    @Test fun ignoredToggleAndExternalResumeNeverCauseAnotherToggle() = play { panel ->
        ignoreToggle = true
        assertFalse(panel.enter())
        assertFalse(panel.leave { saves++ }.valid)
        assertEquals(1, toggles)
        ignoreToggle = false
        assertTrue(panel.enter())
        paused = false
        assertFalse(panel.leave { saves++ }.valid)
        assertEquals(2, toggles)
        assertEquals(0, saves)
    }
}
