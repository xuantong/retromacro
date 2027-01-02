package retromacro.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress

/**
 * Client for RetroArch's Network Command Interface (UDP 55355 by default).
 * Pause toggles are reserved for the in-game editor.
 */
class RetroArchGameResolver(
    private val host: String = "127.0.0.1",
    private val port: Int = 55355,
    private val timeoutMs: Int = 300
) {
    /**
     * Returns null for CONTENTLESS, PAUSED, unknown/malformed replies and any I/O error.
     * Callers must never inject a macro unless this returns a non-null GameContext.
     */
    fun getCurrentGame(): GameContext? = queryStatus()?.let { parseStatus(it) }

    fun togglePause() {
        DatagramSocket().use { socket ->
            val bytes = "PAUSE_TOGGLE\n".toByteArray()
            socket.send(DatagramPacket(bytes, bytes.size, InetSocketAddress(host, port)))
        }
    }

    /** Setup diagnostics can report a paused game without granting execution. */
    fun queryStatus(): String? = runCatching {
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            val request = "GET_STATUS\n".toByteArray(Charsets.UTF_8)
            val address = InetSocketAddress(host, port)
            socket.send(DatagramPacket(request, request.size, address))

            val buffer = ByteArray(1024)
            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            String(response.data, 0, response.length, Charsets.UTF_8).trim()
        }
    }.getOrNull()

    /** Display only. A snapshot is never permission to send input. */
    data class Snapshot(val game: GameContext, val paused: Boolean)

    companion object {
        fun snapshot(raw: String): Snapshot? {
            val response = raw.trim()
            val paused = response.startsWith("GET_STATUS PAUSED ")
            val normalized = if (paused) "GET_STATUS PLAYING " + response.removePrefix("GET_STATUS PAUSED ") else response
            return parseStatus(normalized)?.let { Snapshot(it, paused) }
        }

        /**
         * Example replies:
         *   GET_STATUS CONTENTLESS
         *   GET_STATUS PLAYING fbneo,sf2.zip,crc32=12345678
         *   GET_STATUS PAUSED fbneo,sf2.zip,crc32=12345678
         */
        fun parseStatus(raw: String): GameContext? {
            val response = raw.trim()
            val prefix = "GET_STATUS PLAYING "
            if (!response.startsWith(prefix)) return null

            val payload = response.removePrefix(prefix).trim()
            val parts = payload.split(",")
            if (parts.size < 2) return null

            val core = parts[0].trim()
            val rom = parts[1].trim()
            if (core.isEmpty() || rom.isEmpty()) return null

            // Upstream may omit crc32; accept both formats.
            val third = parts.getOrNull(2)?.trim()
            val crc32 = third
                ?.takeIf { it.startsWith("crc32=") }
                ?.substringAfter("crc32=")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            return GameContext(core = core, rom = rom, crc32 = crc32)
        }
    }
}
