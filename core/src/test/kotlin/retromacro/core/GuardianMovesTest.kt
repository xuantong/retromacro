package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class GuardianMovesTest {
    private val mapping = RetroPadButton.entries.associateWith { it.ordinal + 1 }

    @Test fun everyHeroHasDistinctBindingsAndLegalTimelines() {
        assertEquals(8, Guardian.entries.size)
        for (hero in Guardian.entries) {
            val moves = GuardianMoves.actions(hero)
            assertEquals(moves.size, moves.distinctBy { it.id }.size)
            assertTrue(moves.any { it.id == "super" })
            assertTrue(moves.map { it.id }.containsAll(GrdiansCombo.profile.triggerBindings.values))
            assertTrue(moves.any { it.title == hero.horizontal })
            assertTrue(moves.any { it.title == hero.vertical })
            for (move in moves) for (facing in Facing.entries) for (auto in listOf(true, false)) {
                val action = if (auto) GuardianMoves.adaptive(move, hero) else move
                val buttons = MacroProfiles.requiredButtons(action, facing)
                val events = MacroScheduler.compile(action.steps, 60.0, action.shouldMirror(facing),
                    mapping.filterKeys { it in buttons })
                TimelineValidation.validate(events.map { it.offsetNanos }.toLongArray(),
                    events.map { it.action.ordinal }.toIntArray(), events.map { it.keyCode }.toIntArray())
                for (step in action.steps) {
                    assertFalse(step.inputs.containsAll(setOf(RetroPadButton.LEFT, RetroPadButton.RIGHT)))
                    assertFalse(step.inputs.containsAll(setOf(RetroPadButton.UP, RetroPadButton.DOWN)))
                }
            }
        }
    }

    @Test fun superTimingProbePreservesSetupAndKeyOrder() {
        for (hero in Guardian.entries) {
            val move = GuardianMoves.actions(hero).single { it.id == "super" }
            val probe = GuardianMoves.probeSuper(move, 2)
            assertEquals(move.steps.map { it.inputs }, probe.map { it.inputs })
            assertEquals(move.steps.first(), probe.first())
            assertEquals(2, probe[probe.lastIndex - 1].duration)
            assertEquals(1, probe.last().duration)
        }
    }

    @Test fun autoContainsBothOrdersAndOnlyRouRearmsAttack() {
        for (hero in Guardian.entries) for (estimate in Facing.entries) {
            val lr = GuardianMoves.actions(hero).single { it.id == GrdiansCombo.ACTION_SPECIAL_LR }
            val auto = GuardianMoves.adaptive(lr, hero)
            assertEquals(if (hero == Guardian.ROU) 37 else 22, auto.steps.sumOf { it.duration })
            val events = MacroScheduler.compile(auto.steps, 60.0, auto.shouldMirror(estimate), mapping)
            val attack = mapping.getValue(RetroPadButton.B)
            assertEquals(if (hero == Guardian.ROU) 4 else 2, events.count { it.keyCode == attack })
            assertEquals(attack, events.first().keyCode)
            assertEquals(attack, events.last().keyCode)
            val dirs = events.filter { it.action == KeyAction.DOWN && it.keyCode != attack }.map { it.keyCode }
            val l = mapping.getValue(RetroPadButton.LEFT)
            val r = mapping.getValue(RetroPadButton.RIGHT)
            val (back, forward) = if (estimate == Facing.RIGHT) l to r else r to l
            val expected = listOf(back, forward, back) +
                if (hero == Guardian.ROU) listOf(forward, back) else emptyList()
            assertEquals(expected, dirs)
            assertEquals(5, lr.steps.size)
        }
    }

    @Test fun recoveryFollowsReassignedActionAndNeverLeaksToOtherHeroes() {
        val timer = ZeldiaRecovery()
        timer.completed(GrdiansCombo.ID, MacroTrigger.L1, 1, 0, Guardian.ZELDIA, GrdiansCombo.ACTION_SPECIAL_LR)
        assertEquals(1_200_000_000L, timer.remaining(MacroTrigger.R1, 1, 0))
        assertEquals(0L, timer.remaining(MacroTrigger.L1, 1, 0))
        assertEquals(0L, timer.remaining(MacroTrigger.R1, 1, 0, Guardian.ROU))
    }
}
