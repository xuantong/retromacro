package retromacro.core

/** Serialized by the overlay's IO executor. Never blindly retry a toggle. */
class WofPause(
    private val resolver: RetroArchGameResolver = RetroArchGameResolver(),
    private val foreground: () -> Boolean
) {
    private var owned = false

    private fun status() = resolver.queryStatus()?.let { RetroArchGameResolver.snapshot(it) }
        ?.takeIf { MacroProfiles.find(it.game)?.id == WofHero.ID }

    fun paused() = status()?.paused == true

    fun enter(): Boolean {
        owned = false
        val before = status() ?: return false
        if (!foreground()) return false
        if (before.paused) return true
        resolver.togglePause()
        Thread.sleep(100)
        owned = paused()
        return owned
    }

    data class Exit(val valid: Boolean, val resumed: Boolean)

    fun leave(commit: () -> Unit): Exit {
        val resume = owned
        owned = false
        if (!paused() || !foreground()) return Exit(false, !resume)
        commit()
        if (!resume) return Exit(true, true)
        val resumed = runCatching {
            resolver.togglePause()
            Thread.sleep(90)
            status()?.paused == false
        }.getOrDefault(false)
        return Exit(true, resumed)
    }
}
