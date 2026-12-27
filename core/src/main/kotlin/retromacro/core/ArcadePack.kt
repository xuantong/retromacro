package retromacro.core

import retromacro.core.MacroTrigger.*
import retromacro.core.RetroPadButton.*

/** MAME 2003-Plus Classic Gamepad. B = arcade attack, A = arcade jump. */
object ArcadePack {
    val shoulders = linkedMapOf(L1 to "LB", R1 to "RB", L2 to "LT", R2 to "RT")

    private fun step(n: Int, vararg keys: RetroPadButton) = MacroStep(0, n, keys.toSet())
    private fun move(id: String, title: String, vararg steps: MacroStep) =
        MacroAction(id, title, steps.toList(), relativeToFacing = steps.any { RIGHT in it.inputs || LEFT in it.inputs })

    private val combo = MacroAction("combo", "攻击连按 ×4",
        List(4) { MacroStep(if (it == 0) 0 else 6, 5, setOf(B)) })
    private val escape = move("escape", "双键解围 · 可能耗血", step(6, B, A))
    private val jump = move("jump", "跳跃攻击", step(5, A), step(6), step(6, B))
    private val flying = move("fly", "前跳攻击", step(4, RIGHT), step(5, RIGHT, A), step(6, RIGHT), step(6, RIGHT, B))
    private val down = move("drop", "空中下击", step(5, A), step(7), step(6, DOWN, B))
    private val rising = move("rise", "下上必杀", step(5, DOWN), step(1), step(6, UP, B))
    private val run = arrayOf(step(4, RIGHT), step(3), step(5, RIGHT))
    private val rush = move("rush", "冲刺攻击", *run, step(6, RIGHT, B))
    private val cannon = move("cannon", "冲刺跳攻 · 队长喷火", *run,
        step(5, RIGHT, A), step(5, RIGHT), step(6, RIGHT, B))
    private val grenade = move("bomb", "跳投手雷 · 消耗手雷", step(5, A), step(8), step(6, A, B))
    private val heavy = move("heavy", "重斩", step(3, B), step(8, B, RIGHT))
    private val block = move("block", "格挡", step(3, B), step(14, B, LEFT))

    private fun game(rom: String, title: String, lb: MacroAction, rt: MacroAction,
                     vararg extras: MacroAction) = MacroProfile(
        id = "mame:$rom", title = title, fps = 60.0, coreAliases = setOf("mame"), romPatterns = listOf(rom),
        actions = (listOf(lb, combo, escape, rt, jump, flying) + extras).distinctBy { it.id },
        triggerBindings = mapOf(L1 to lb.id, R1 to combo.id, L2 to escape.id, R2 to rt.id)
    )

    val games = listOf(
        game("dino", "恐龙快打", rising, rush),
        game("captcomm", "名将", cannon, rush),
        game("punisher", "惩罚者", rising, flying, grenade),
        game("ffight", "快打旋风", down, flying),
        game("wof", "三国志Ⅱ · 赤壁之战", rising, flying),
        game("knights", "圆桌骑士", heavy, block)
    )

    // RM1 is a layout reference, never arbitrary input events, scripts or files.
    data class Layout(val game: MacroProfile, val keys: Map<MacroTrigger, String> = game.triggerBindings) {
        init {
            require(game in games && keys.keys == shoulders.keys && keys.values.all { game.action(it) != null })
        }

        val code get() = "RM1/" + game.romPatterns.single() + "/" + shoulders.keys.joinToString("/") { keys.getValue(it) }
        val description get() = shoulders.entries.joinToString("\n") { (key, label) ->
            "$label  " + game.action(keys.getValue(key))!!.title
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
