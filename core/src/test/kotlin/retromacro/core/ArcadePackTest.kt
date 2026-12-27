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

    @Test fun rightHandDefaultsKeepTheOriginalShareCodeOrder() {
        val right = mapOf("dino" to "rise/rush", "captcomm" to "cannon/rush",
            "ffight" to "throwup/drop", "punisher" to "rise/backthrow",
            "wof" to "rise/tacklerise", "knights" to "heavy/block")
        for (game in ArcadePack.games) {
            val rom = game.romPatterns.single()
            val (rb, rt) = right.getValue(rom).split("/")
            val layout = ArcadePack.Layout(game)
            assertEquals("RM1/$rom/combo/$rb/escape/$rt", layout.code)
            assertTrue(layout.description.startsWith("RB "))
            assertEquals(setOf(RetroPadButton.A, RetroPadButton.B),
                game.actionFor(MacroTrigger.L2)!!.steps.single().inputs)
            assertTrue(ArcadePack.parse("RM1/$rom/$rb/combo/escape/fly") != null)
        }
        val old = ArcadePack.parse("RM1/wof/rise/combo/escape/fly")!!
        assertEquals("fly", old.keys[MacroTrigger.R2])
        assertEquals("combo", old.keys[MacroTrigger.R1])
    }

    @Test fun warriorsCommandsSeparateTackleFromRiseAndMirrorOnlyHorizontalSteps() {
        val game = MacroProfiles.findById("mame:wof")!!
        fun sequence(id: String, facing: Facing): List<Set<String>> {
            val move = game.action(id)!!
            return move.steps.map { step -> step.inputs.map {
                (if (move.shouldMirror(facing)) it.mirrorHorizontal() else it).token
            }.toSet() }
        }
        for (face in Facing.entries) {
            assertEquals(listOf(setOf("DOWN","A"), emptySet(), setOf("DOWN"), emptySet(), setOf("UP","B")),
                sequence("tacklerise", face))
        }
        assertEquals(setOf("UP","LEFT","B"), sequence("reachrise", Facing.LEFT).last())
        assertEquals(setOf("RIGHT"), sequence("wave", Facing.LEFT).first())
        assertEquals(setOf("LEFT","B"), sequence("wave", Facing.LEFT).last())
        assertEquals("RM1/wof/combo/wave/escape/spin",
            ArcadePack.parse("RM1/wof/combo/wave/escape/spin")!!.code)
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
