package retromacro.core

/** A full upward throw of the right stick, once per return to neutral. */
class PanelGesture {
    private var armed = true
    var waiting = false
        private set

    fun update(x: Float, y: Float, idle: Boolean): Boolean {
        if (kotlin.math.abs(x) < .35f && kotlin.math.abs(y) < .35f) armed = true
        if (!x.isFinite() || !y.isFinite() || !idle || y > -.82f || kotlin.math.abs(x) > .42f) {
            if (y <= -.82f) armed = false
            waiting = false
            return false
        }
        if (!armed) return false
        armed = false
        waiting = true
        return true
    }

    fun fire(): Boolean = waiting.also { waiting = false }
}

/** Only the selected draft is committed. Changing hero/slot never mutates stored layouts. */
class WofPanel(
    initialHero: WofHero?,
    private val activeSlot: (WofHero?) -> Int,
    private val read: (WofHero?, Int) -> ArcadePack.Layout
) {
    val heroes = listOf(null) + WofHero.entries
    val slots = listOf("主方案", "备用一", "备用二")
    val keys = ArcadePack.displayOrder
    var hero = initialHero
        private set
    var slot = activeSlot(hero)
        private set
    var row = 0
        private set
    var picking = false
        private set
    var cursor = 0
        private set
    private val drafts = mutableMapOf<Pair<WofHero?, Int>, ArcadePack.Layout>()
    val layout get() = drafts.getOrPut(hero to slot) { read(hero, slot) }
    val trigger get() = keys.getOrNull(row - 2)
    val actions get() = WofHero.game.actions
    val dirty get() = layout != read(hero, slot)
    enum class Result { EDIT, CANCEL, SAVE }

    fun shortcut(key: MacroTrigger) {
        if (key !in keys) return
        row = 2 + keys.indexOf(key)
        picking = true
        cursor = actions.indexOfFirst { it.id == layout.keys[key] }
    }

    fun move(vertical: Int, horizontal: Int) {
        if (picking) {
            cursor = Math.floorMod(cursor + vertical + horizontal * 4, actions.size)
        } else if (vertical != 0) {
            row = Math.floorMod(row + vertical, 7)
        } else if (horizontal != 0) {
            when (row) {
                0 -> {
                    hero = heroes[Math.floorMod(heroes.indexOf(hero) + horizontal, heroes.size)]
                    slot = activeSlot(hero)
                }
                1 -> slot = Math.floorMod(slot + horizontal, slots.size)
                in 2..5 -> shortcut(keys[row - 2])
            }
        }
    }

    fun confirm(): Result {
        if (picking) {
            drafts[hero to slot] = layout.copy(keys = layout.keys + (requireNotNull(trigger) to actions[cursor].id))
            picking = false
        } else when (row) {
            0, 1 -> move(0, 1)
            6 -> return Result.SAVE
            else -> shortcut(keys[row - 2])
        }
        return Result.EDIT
    }

    fun back(): Result {
        if (!picking) return Result.CANCEL
        picking = false
        return Result.EDIT
    }
}
