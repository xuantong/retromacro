package retromacro.core

import org.junit.Assert.*
import org.junit.Test

class WofPanelTest {
    private val hero = WofHero.HUANG
    private val original = hero.defaults()
    private fun panel() = WofPanel(hero, { 0 }) { h, _ -> h?.defaults() ?: ArcadePack.Layout(WofHero.game) }

    @Test fun gestureRequiresIdleStraightThrowAndRecenter() {
        val g = PanelGesture()
        assertFalse(g.update(.7f, -1f, true))
        assertFalse(g.update(0f, -.6f, true))
        assertFalse(g.update(0f, -1f, false))
        assertFalse(g.fire())
        assertFalse(g.update(0f, -1f, true))
        g.update(0f, 0f, true)
        assertTrue(g.update(0f, -1f, true))
        assertFalse(g.update(0f, -.96f, true))
        assertTrue(g.fire())
        assertFalse(g.fire())
        assertFalse(g.update(0f, -1f, true))
        g.update(0f, 0f, true)
        assertTrue(g.update(0f, -1f, true))
        g.update(0f, 0f, true)
        assertFalse(g.fire())
    }

    @Test fun releasingInsideMenuAllowsImmediateReopenButHoldingDoesNot() {
        val g = PanelGesture()
        assertTrue(g.update(0f, -1f, true))
        assertTrue(g.fire())
        assertFalse(g.update(0f, -1f, false))
        assertFalse(g.update(0f, -1f, true))
        assertFalse(g.update(0f, 0f, false))
        assertFalse(g.fire())
        assertTrue(g.update(0f, -1f, true))
    }

    @Test fun interruptedHoldCannotRearmWithoutCenter() {
        val g = PanelGesture()
        assertTrue(g.update(0f, -1f, true))
        g.update(0f, -1f, false)
        assertFalse(g.update(0f, -1f, true))
        assertFalse(g.fire())
    }

    @Test fun draftsAreIsolatedAndOnlySaveRowCommits() {
        val e = panel()
        e.move(1, 0)
        e.move(0, 1)
        assertEquals(1, e.slot)
        e.shortcut(MacroTrigger.L1)
        e.move(1, 0)
        assertEquals(WofPanel.Result.EDIT, e.confirm())
        assertTrue(e.dirty)
        assertEquals(original.keys - MacroTrigger.L1, e.layout.keys - MacroTrigger.L1)
        val changed = e.layout
        repeat(3) { e.move(-1, 0) }
        e.move(0, -1)
        assertEquals(original, e.layout)
        e.move(0, 1)
        assertEquals(changed, e.layout)
        repeat(5) { e.move(1, 0) }
        assertEquals(WofPanel.Result.SAVE, e.confirm())
        assertEquals(original, panel().layout)
    }

    @Test fun allHeroesAndSlotsAndShouldersCanBeReached() {
        val e = panel()
        val visited = mutableSetOf<WofHero?>()
        repeat(6) {
            visited.add(e.hero)
            assertEquals(e.hero?.defaults() ?: ArcadePack.Layout(WofHero.game), e.layout)
            e.move(1, 0)
            repeat(3) { slot ->
                assertEquals(slot, e.slot)
                e.move(0, 1)
            }
            e.move(-1, 0)
            e.move(0, 1)
        }
        assertEquals(e.heroes.toSet(), visited)
        for (key in e.keys) {
            e.shortcut(key)
            assertEquals(original.keys[key], e.actions[e.cursor].id)
            e.move(0, -1)
            assertEquals(WofPanel.Result.EDIT, e.back())
            assertFalse(e.picking)
            assertEquals(original, e.layout)
        }
        assertEquals(WofPanel.Result.CANCEL, e.back())
    }
}
