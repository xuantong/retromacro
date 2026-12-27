package retromacro.core

import retromacro.core.RetroPadButton.*

enum class Guardian(val label: String, val horizontal: String, val vertical: String) {
    ZELDIA("泽尔迪亚", "螺旋奔袭", "羽翼折"),
    JINREI("刃零", "天龙牙", "光环对空"),
    BELVA("P.BELVA", "音速拳", "升空扫击"),
    SKULLBYULE("异形兽", "蜂刃", "背刺"),
    TULKS("塔鲁克斯", "火焰屐", "暴力摔投（近身）"),
    ROU("胧天明", "雷霆鞭袭", "腕电斩"),
    GIRULIAN("吉鲁利安", "烈脚三连袭", "火烈弹"),
    KUROKISHI("黑骑士", "红莲肘", "通天碎")
}

/** Frame recipes. In this core Attack is RetroPad B, Jump is A and Shot is Y. */
object GuardianMoves {
    private fun step(frames: Int, vararg keys: RetroPadButton) = MacroStep(0, frames, keys.toSet())
    private fun held(vararg directions: RetroPadButton) = listOf(step(3, B)) +
        directions.flatMap { listOf(step(4, B, it), step(2, B)) }
    private val dash = listOf(step(4, RIGHT), step(2), step(4, RIGHT))
    private val jump = listOf(step(5, A), step(6))
    private val ab = step(5, B, A)
    private val hit = step(5, B)

    fun actions(hero: Guardian): List<MacroAction> = buildList {
        fun move(id: String, title: String, steps: List<MacroStep>) {
            add(MacroAction(id, title, steps, relativeToFacing = steps.any { LEFT in it.inputs || RIGHT in it.inputs }))
        }
        val lr = GrdiansCombo.profile.action(GrdiansCombo.ACTION_SPECIAL_LR)!!.steps
        val du = GrdiansCombo.profile.action(GrdiansCombo.ACTION_SPECIAL_DU)!!.steps
        for (action in GrdiansCombo.profile.actions) {
            add(when (action.id) {
                GrdiansCombo.ACTION_SPECIAL_LR -> action.copy(title = hero.horizontal)
                GrdiansCombo.ACTION_SPECIAL_DU -> action.copy(title = hero.vertical)
                else -> action
            })
        }
        move("dash_ab", if (hero == Guardian.JINREI) "双刃斩" else "冲刺双键技", dash + step(5, RIGHT, B, A))
        move("dash_attack", "冲刺攻击", dash + step(6, RIGHT, B))
        move("jump_attack", "跳跃攻击", jump + hit)
        move("jump_down", "跳跃下击", jump + step(6, DOWN, B))
        move("jump_ab", "跳跃双键技", jump + ab)
        move("throw_jump", "抓住后 · 跳投", listOf(step(5, A)))
        move("throw_ab", "抓住后 · 双键投", listOf(ab))
        move("throw_dash", "抓住后 · 前冲投", dash)
        move("shot", "射击", listOf(step(5, Y)))
        move("escape", "受身 · 被抓时", List(4) { listOf(ab, step(3)) }.flatten())
        move("guard", "防御 · 限时按住攻击", listOf(step(36, B)))
        move("quick_guard", "快速防御", listOf(step(14, LEFT, B)))
        move("rear_hit", "背击", listOf(step(5, LEFT, B)))
        for (dir in listOf(UP, DOWN, RIGHT)) {
            val name = when (dir) { UP -> "上"; DOWN -> "下"; else -> "前" }
            move("chain_" + dir.token, name + "方向连拳", List(4) {
                listOf(step(5, dir, B), step(7, dir))
            }.flatten())
            if (dir != RIGHT) {
                move("evade_" + dir.token, name + "闪避", listOf(step(4, dir), step(2), step(4, dir)))
                move("rise_" + dir.token, "起身" + name + "躲避", listOf(step(22, dir)))
            }
        }
        fun dashSuper(title: String, end: List<MacroStep>, air: Boolean = false) {
            move(if (air) "super_air" else "super", title + " · 满气冲刺命中",
                dash + (if (air) jump else emptyList()) + step(9, B) + end)
        }
        when (hero) {
            Guardian.ZELDIA -> {
                move("super", "极地风暴 · 满气", held(UP, DOWN, RIGHT))
                move("fly", "滑翔", listOf(step(14, A), step(20, RIGHT, A)))
                move("claw", "冲刺飞爪", dash + step(16, RIGHT, A) + hit)
                move("spiral_hold", "螺旋追加", lr + step(22, B))
                move("spiral_float", "螺旋浮空", lr + step(20, A))
                move("sword", "剑技 · 持剑", dash + ab)
            }
            Guardian.JINREI -> {
                move("super", "忍法妖火 · 满气", held(RIGHT, RIGHT, LEFT, RIGHT))
                move("rebound", "前跳弹回追击 · 近身", listOf(step(6, RIGHT, A), step(7), step(5, A), step(6), hit))
                move("vault", "前跳翻越追击 · 近身", listOf(step(6, RIGHT, A), step(7, RIGHT),
                    step(5, RIGHT, A), step(6), hit))
                move("wall", "蹬墙 · 靠墙跳跃时", listOf(step(6, LEFT, A)))
                move("sword", "剑技 · 持剑", du)
            }
            Guardian.BELVA -> {
                dashSuper("超音速拳", held(LEFT, RIGHT))
                move("double_jump", "二级跳", jump + step(6, A))
                move("sweep", "升空下扫", du + step(12) + step(12, DOWN))
                move("sit", "连续坐击 · 抓住后", List(5) { listOf(step(4, A), step(6)) }.flatten())
                move("rush_chain", "冲刺三击", dash + ab + List(2) { listOf(step(6), hit) }.flatten())
            }
            Guardian.SKULLBYULE -> {
                move("super", "蜂刺 · 满气", held(RIGHT, RIGHT, LEFT, RIGHT))
                move("floor", "倒地追加", held(DOWN, DOWN))
                move("air_ac", "空中大保险 · 耗血", jump + step(5, B, Y))
                move("bomb", "改装雷 · 持雷", listOf(hit))
                move("bomb_air", "空投改装雷 · 持雷", jump + hit)
                move("throw_hit", "抓投追打 · 抓住后", jump + hit)
                move("bomb_ab", "强化雷 · 持雷", listOf(ab))
                move("pounce", "冲刺追打", dash + List(6) { listOf(hit, step(4)) }.flatten())
            }
            Guardian.TULKS -> {
                move("super", "猛男搓背 · 满气近身", held(UP, LEFT, DOWN, RIGHT))
                move("wheel", "炼狱火轮 · 满气抓住后", listOf(ab))
                move("electric", "电击", held(DOWN, RIGHT))
                move("drill", "冲抓钻击", held(RIGHT, RIGHT) + step(8, B, A))
                move("slam", "抱摔追踢 · 冲抓近身", held(RIGHT, RIGHT) + step(6, B, A) + step(24, B))
                move("dive", "前冲跳钻", dash + jump + step(12, DOWN, B) + ab)
                move("club", "棍技 · 持棍", listOf(ab))
            }
            Guardian.ROU -> {
                dashSuper("夺命追魂斩", held(DOWN, UP))
                move("charge", "快速集气 · 低于五格", held(UP, UP))
                move("whip", "鞭电", lr + step(25, B))
                move("pull", "鞭拉 · 命中", lr + step(10, B) + step(8, B, LEFT))
                move("lift", "鞭挑 · 命中", lr + step(10, B) + step(8, B, LEFT, UP))
                move("weapon", "剑或棍技 · 持武器", held(RIGHT, RIGHT))
            }
            Guardian.GIRULIAN -> {
                move("super", "三连袭改 · 满气", held(UP, DOWN, RIGHT))
                move("kick", "追加浮空踢", held(DOWN, DOWN, UP))
                move("hover", "浮空前移", listOf(step(14, A), step(5, A, RIGHT), step(3, A), step(6, A, RIGHT)))
                move("sword", "剑技 · 持剑", du)
                move("air_chain", "空中连击", jump + ab + step(5) + hit)
            }
            Guardian.KUROKISHI -> {
                dashSuper("红莲乱舞", held(LEFT, RIGHT))
                dashSuper("空中红莲乱舞", held(LEFT, RIGHT), true)
                move("down_twice", "下下技", held(DOWN, DOWN))
                move("taunt", "挑衅", listOf(step(5, B, START)))
                move("sword", "剑技 · 持剑", lr)
                move("wall", "蹬墙 · 靠墙跳跃时", listOf(step(6, LEFT, A)))
                move("rush_chain", "冲刺连打", dash + ab + List(10) { listOf(step(4), hit) }.flatten())
            }
        }
    }

    // Diagnostic sweep: only retime the held attack's direction changes, preserving dash and hit setup.
    fun probeSuper(action: MacroAction, frames: Int): List<MacroStep> {
        require(action.id == "super" && frames in 1..8)
        val first = action.steps.indexOfFirst { B in it.inputs && it.inputs.size > 1 }
        require(first > 0)
        return action.steps.mapIndexed { index, step ->
            when {
                index < first -> step
                step.inputs == setOf(B) -> step.copy(duration = if (frames <= 3) 1 else 2)
                else -> step.copy(duration = frames)
            }
        }
    }

    // Default to both orders while holding attack. Rou needs a fresh attack edge.
    fun adaptive(action: MacroAction, hero: Guardian = Guardian.ZELDIA): MacroAction {
        if (action.id != GrdiansCombo.ACTION_SPECIAL_LR) return action
        // A continuous reverse sequence failed on slot 14. Retry the other order after release.
        if (hero == Guardian.ROU) return action.copy(steps = listOf(
            step(3, B), step(3, B, LEFT), step(1, B), step(3, B, RIGHT), step(1, B), step(3, B, LEFT), step(2, B),
            step(6), step(3, B), step(5, B, RIGHT), step(1, B), step(5, B, LEFT), step(1, B)
        ))
        return action.copy(steps = action.steps + step(5, B, LEFT) + step(2, B))
    }
}
