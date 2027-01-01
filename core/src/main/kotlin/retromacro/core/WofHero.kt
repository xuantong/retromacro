package retromacro.core

/** Selection is manual. A shared RM1 code contains the four actions only. */
enum class WofHero(val title: String, val hint: String, val rb: String, val rt: String, val lb: String = "combo") {
    GUAN("关羽", "RB 飞扑 · RT 两拳命中后前抛", "rise", "throwdown"),
    ZHANG("张飞", "RB 直拳 · RT 两拳接前抛，近身先打中两拳", "rise", "throwup"),
    ZHAO("赵云", "RB 前移升龙剑 · RT 原地起招，适合近身", "reachrise", "rise"),
    HUANG("黄忠", "RB 回转弓 · RT 滑铲接回转弓 · LB 三发连珠箭（步战）", "rise", "tacklerise", "volley"),
    WEI("魏延", "RB 脚刀 · RT 两拳命中后背摔", "rise", "throwup");

    fun defaults() = ArcadePack.Layout(game, game.triggerBindings +
        mapOf(MacroTrigger.L1 to lb, MacroTrigger.R1 to rb, MacroTrigger.R2 to rt))

    companion object {
        const val ID = "mame:wof"
        val game get() = ArcadePack.games.single { it.id == ID }
    }
}
