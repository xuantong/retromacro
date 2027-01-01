package retromacro.core

import retromacro.core.MacroTrigger.*
import retromacro.core.RetroPadButton.*

/** MAME 2003-Plus Classic Gamepad. B = arcade attack, A = arcade jump. */
object ArcadePack {
    // RM1 field order is stable even when the editor shows the right hand first.
    val shoulders = linkedMapOf(L1 to "LB", R1 to "RB", L2 to "LT", R2 to "RT")

    val displayOrder = listOf(R1, R2, L1, L2)

    private fun step(n: Int, vararg keys: RetroPadButton) = MacroStep(0, n, keys.toSet())
    private fun move(id: String, title: String, vararg steps: MacroStep) =
        MacroAction(id, title, steps.toList(), relativeToFacing = steps.any { RIGHT in it.inputs || LEFT in it.inputs })

    private val combo = MacroAction("combo", "攻击连按 ×4",
        List(4) { MacroStep(if (it == 0) 0 else 6, 5, setOf(B)) })
    private val volley = MacroAction("volley", "三发连珠箭 · 黄忠步战",
        // Keep tapping through the first ordinary shot to reach the three-arrow follow-up.
        List(15) { MacroStep(if (it == 0) 0 else 2, 2, setOf(B)) })
    private val escape = move("escape", "攻+跳解围 · 可能耗血", step(6, B, A))
    private val jump = move("jump", "跳跃攻击", step(5, A), step(6), step(6, B))
    private val flying = move("fly", "前跳攻击", step(4, RIGHT), step(5, RIGHT, A), step(6, RIGHT), step(6, RIGHT, B))
    private val down = move("drop", "跳起下击 · 角色限定", step(5, A), step(7), step(6, DOWN, B))
    private val rising = move("rise", "下上必杀 · ↓ ↑+攻", step(5, DOWN), step(1), step(6, UP, B))
    private val run = arrayOf(step(4, RIGHT), step(3), step(5, RIGHT))
    private val rush = move("rush", "冲刺攻击", *run, step(6, RIGHT, B))
    private val cannon = move("cannon", "冲刺跳攻 · 队长喷火", *run,
        step(5, RIGHT, A), step(5, RIGHT), step(6, RIGHT, B))
    private val grenade = move("bomb", "跳投手雷 · 消耗手雷", step(5, A), step(8), step(6, A, B))
    private val heavy = move("heavy", "重斩", step(3, B), step(8, B, RIGHT))
    private val block = move("block", "格挡", step(3, B), step(14, B, LEFT))

    // Keep attack edges distinct. Directional finishers start only after the previous punch is up.
    private fun finish(id: String, title: String, punches: Int, dir: RetroPadButton) =
        MacroAction(id, title, List(punches) { listOf(step(5, B), step(6)) }.flatten() +
            step(6, dir, B), relativeToFacing = dir == RIGHT || dir == LEFT)

    private val upperThrow = finish("throwup", "两拳接上摔 · 需命中", 2, UP)
    private val lowerThrow = finish("throwdown", "两拳接下摔 · 需命中", 2, DOWN)
    private val runningJump = cannon.copy(id = "runjump", title = "冲刺跳攻 · 前前跳攻")
    private val tackle = move("tackle", "下杀 · ↓+跳冲撞（步战）", step(6, DOWN, A))
    private val tackleRise = move("tacklerise", "冲撞接下上杀 · 赵云/黄忠",
        step(6, DOWN, A), step(19), *rising.steps.toTypedArray())
    private val reachRise = move("reachrise", "前移必杀 · ↓ ↗+攻",
        step(5, DOWN), step(1), step(6, UP, RIGHT, B))
    // The third punch must follow the second hit, with the throw direction already held.
    private fun wofThrow(id: String, title: String, dir: RetroPadButton) =
        if (dir == UP) move(id, title, step(5, B), step(11), step(5, B), step(11, dir), step(7, dir, B))
        else move(id, title, step(5, B), step(9), step(5, B), step(9, dir), step(7, dir, B))
    private val grabRise = move("grabrise", "抓住后两拳接下上杀 · 非张飞",
        step(5, B), step(7), step(5, B), step(5), *rising.steps.toTypedArray())
    private val skyGrab = move("skygrab", "赵云空擒 · 空中近敌",
        step(4, RIGHT), step(5, RIGHT, A), step(7, RIGHT), step(6, DOWN, B))
    private val horseWave = move("wave", "马上真空波 · 后 前+攻",
        step(4, LEFT), step(2), step(6, RIGHT, B))
    private val horseSpin = move("spin", "马上旋风斩 · 前+跳 再跳",
        step(5, RIGHT, A), step(3), step(5, A))
    private val horseThrow = move("horsecast", "马上前摔 · 刺中后转前",
        step(5, DOWN, B), step(9, RIGHT))
    private val horseBack = move("horseback", "马上后摔 · 刺中后转后",
        step(5, DOWN, B), step(9, LEFT))

    private fun game(rom: String, title: String, rb: MacroAction, rt: MacroAction,
                     vararg extras: MacroAction) = MacroProfile(
        id = "mame:$rom", title = title, fps = 60.0, coreAliases = setOf("mame"), romPatterns = listOf(rom),
        actions = (listOf(rb, rt) + extras + listOf(combo, escape, jump, flying)).distinctBy { it.id },
        triggerBindings = mapOf(R1 to rb.id, R2 to rt.id, L1 to combo.id, L2 to escape.id)
    )

    val games = listOf(
        game("dino", "恐龙快打", rising, rush, runningJump),
        game("captcomm", "名将", cannon, rush),
        game("punisher", "惩罚者", rising, finish("backthrow", "三拳接反摔 · 需命中", 3, UP),
            finish("frontthrow", "三拳接正摔 · 需命中", 3, DOWN),
            finish("straight", "三拳接前冲拳", 3, RIGHT), grenade),
        game("ffight", "快打旋风", upperThrow, down, lowerThrow,
            move("driver", "哈格打桩 · 先抓住敌人", step(5, A), step(12), step(6, B))),
        game("wof", "三国志Ⅱ · 赤壁之战", rising, tackleRise, tackle, reachRise, volley,
            wofThrow("throwup", upperThrow.title, UP), wofThrow("throwdown", lowerThrow.title, DOWN),
            grabRise, skyGrab, horseWave, horseSpin, horseThrow, horseBack),
        game("knights", "圆桌骑士", heavy, block,
            move("upper", "上挑/弹腿 · 攻后按上", step(3, B), step(8, B, UP)))
    )

    // RM1 is a layout reference, never arbitrary input events, scripts or files.
    data class Layout(val game: MacroProfile, val keys: Map<MacroTrigger, String> = game.triggerBindings) {
        init {
            require(game in games && keys.keys == shoulders.keys && keys.values.all { game.action(it) != null })
        }

        val code get() = "RM1/" + game.romPatterns.single() + "/" + shoulders.keys.joinToString("/") { keys.getValue(it) }
        val description get() = displayOrder.joinToString("\n") { key ->
            "${shoulders.getValue(key)}  " + game.action(keys.getValue(key))!!.title
        }
    }

    fun parse(text: String): Layout? {
        if (text.length > 128) return null
        val parts = text.trim().split('/')
        if (parts.size != 6 || parts.first() != "RM1") return null
        val game = games.singleOrNull { it.romPatterns.single() == parts[1] } ?: return null
        val keys = shoulders.keys.zip(parts.drop(2)).toMap()
        return if (keys.values.all { game.action(it) != null }) Layout(game, keys) else null
    }
}
