package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class ArcadePackTest {
    @Test fun warriorsHaveSeparatePresetsWithCompatibleCodes() {
        val rt = listOf("throwdown", "throwup", "rise", "tacklerise", "throwup")
        assertEquals(5, WofHero.entries.size)
        for ((index, hero) in WofHero.entries.withIndex()) {
            val layout = hero.defaults()
            val rb = if (hero == WofHero.ZHAO) "reachrise" else "rise"
            val lb = if (hero == WofHero.HUANG) "volley" else "combo"
            assertEquals("RM1/wof/$lb/$rb/escape/${rt[index]}", layout.code)
            assertEquals(layout, ArcadePack.parse(layout.code))
        }
        assertEquals("RM1/wof/combo/rise/escape/tacklerise", ArcadePack.Layout(WofHero.game).code)
    }

    @Test fun huangVolleyUsesDistinctRapidAttackEdgesOnly() {
        val game = WofHero.game
        val move = game.action(WofHero.HUANG.defaults().keys.getValue(MacroTrigger.L1))!!
        val timeline = MacroScheduler.compile(move.steps, game.fps, false, mapOf(RetroPadButton.B to 54))
        assertEquals(30, timeline.size)
        timeline.forEachIndexed { i, event ->
            assertEquals(if (i % 2 == 0) KeyAction.DOWN else KeyAction.UP, event.action)
            assertEquals(54, event.keyCode)
            assertEquals(i * 2.0 / game.fps * 1e9, event.offsetNanos.toDouble(), 2.0)
        }
        assertEquals("combo", ArcadePack.parse("RM1/wof/combo/rise/escape/tacklerise")!!.keys[MacroTrigger.L1])
    }

    @Test fun warriorsWaitForTheHitBeforeFinishing() {
        val game = WofHero.game
        assertEquals(listOf(6,19,5,1,6), game.action("tacklerise")!!.steps.map { it.duration })
        for ((id, gap) in mapOf("throwdown" to 9, "throwup" to 11)) {
            val steps = game.action(id)!!.steps
            assertEquals(listOf(5,gap,5,gap,7), steps.map { it.duration })
            val dir = if (id == "throwdown") RetroPadButton.DOWN else RetroPadButton.UP
            assertEquals(setOf(dir), steps[3].inputs)
            assertEquals(setOf(dir, RetroPadButton.B), steps[4].inputs)
        }
    }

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
