package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class ArcadePackTest {
    @Test fun recipesMatchExactlyAndEveryBindingRoundTrips() {
        assertEquals(6, ArcadePack.games.size)
        for (game in ArcadePack.games) {
            val rom = game.romPatterns.single()
            assertSame(game, MacroProfiles.find(GameContext("mame", "$rom.zip")))
            assertNull(MacroProfiles.find(GameContext("mame", rom + "hack")))
            assertNull(MacroProfiles.find(GameContext("fbneo", rom)))
            val defaults = ArcadePack.Layout(game)
            assertEquals(defaults, ArcadePack.parse(defaults.code))
            assertEquals(4, defaults.keys.values.distinct().size)
            for (key in ArcadePack.shoulders.keys) for (action in game.actions) {
                val custom = defaults.copy(keys = defaults.keys + (key to action.id))
                assertEquals(custom, ArcadePack.parse(custom.code))
                for (facing in Facing.entries) {
                    val map = MacroProfiles.requiredButtons(action, facing).associateWith { it.ordinal + 1 }
                    val events = MacroScheduler.compile(action.steps, game.fps, action.shouldMirror(facing), map)
                    TimelineValidation.validate(events.map { it.offsetNanos }.toLongArray(),
                        events.map { it.action.ordinal }.toIntArray(), events.map { it.keyCode }.toIntArray())
                }
            }
        }
    }

    @Test fun shareCodeRejectsForeignActionsAndTrailingCommands() {
        val code = "RM1/dino/rise/combo/escape/rush"
        assertEquals(code, ArcadePack.parse(" $code\n")?.code)
        for (bad in listOf(code + "/jump", code.replace("rise", "bomb"), code.replace("dino", "sf2"),
            code.replace("RM1", "RM2"), "RM1/dino/rise", code + ";cmd", "x".repeat(129))) {
            assertNull(ArcadePack.parse(bad))
        }
    }
}
