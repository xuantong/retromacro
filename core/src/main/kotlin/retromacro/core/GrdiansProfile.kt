package retromacro.core

/**
 * Guardians / Denjin Makai II (grdians.zip) on MAME 2003-Plus.
 *
 * Facts used here (phone tests + 3DM/电神魔傀2 move list):
 * - GET_STATUS PLAYING mame,grdians.
 * - MAME2003-Plus Classic Gamepad: RetroPad B -> Button1 (Attack),
 *   A -> Button2 (Jump), Y -> Button3 (Shot). Keyboard: z/x/a.
 * - grdians only uses Button1..3, so RetroPad L/R and L2/R2 are free for
 *   macro triggers (about what RetroArch itself would read).
 * - Eight selectable characters all share these inputs:
 *     Hold attack + left,right  (universal special 1)
 *     Hold attack + down,up     (universal special 2)
 *     A+B (guard / energy attack), A+C (life-cost big attack)
 *   Their specific move names differ per character; see docs/GRDIANS_MOVES.md.
 *
 * Default trigger layout chosen by the user (four shoulders, direct):
 *   R1 (RB) = Attack x4 combo
 *   L1 (LB) = universal special 1 (hold A + left,right)
 *   R2 (RT) = universal special 2 (hold A + down,up)
 *   L2 (LT) = A+B guard attack
 *   R3      = A+C big guard attack (only gamepads with clickable sticks)
 *   L3      = forward dash (only gamepads with clickable sticks)
 * No face buttons A/B/X/Y are consumed outside of these macro actions.
 */
object GrdiansCombo {
    const val ID = "mame:grdians"
    const val TITLE = "Guardians / Denjin Makai II"
    const val FPS = 60.0

    const val ACTION_ATTACK_COMBO = "attack_combo"
    const val ACTION_SPECIAL_LR = "universal_special_lr"
    const val ACTION_SPECIAL_DU = "universal_special_du"
    const val ACTION_GUARD_AB = "guard_attack_ab"
    const val ACTION_GUARD_AC = "guard_attack_ac"
    const val ACTION_DASH_FORWARD = "dash_forward"
    const val ACTION_DASH_BACK = "dash_back"
    const val ACTION_JUMP_SHIFT_FORWARD = "jump_shift_forward"
    const val ACTION_JUMP_SHIFT_BACK = "jump_shift_back"

    private val attackComboSteps = listOf(
        MacroStep(delay = 0, duration = 5, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 7, duration = 5, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 7, duration = 5, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 7, duration = 5, inputs = setOf(RetroPadButton.B))
    )

    // 按住攻击(游戏键 A = RetroPad B)，再 ← →。用保持 B 的多个 step 表达，
    // 因为 MacroScheduler 的 delay 会先释放所有已按按键。
    private val specialLeftRightSteps = listOf(
        MacroStep(delay = 0, duration = 3, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 0, duration = 5, inputs = setOf(RetroPadButton.B, RetroPadButton.LEFT)),
        MacroStep(delay = 0, duration = 1, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 0, duration = 5, inputs = setOf(RetroPadButton.B, RetroPadButton.RIGHT)),
        MacroStep(delay = 0, duration = 1, inputs = setOf(RetroPadButton.B))
    )

    private val specialDownUpSteps = listOf(
        MacroStep(delay = 0, duration = 3, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 0, duration = 5, inputs = setOf(RetroPadButton.B, RetroPadButton.DOWN)),
        MacroStep(delay = 0, duration = 1, inputs = setOf(RetroPadButton.B)),
        MacroStep(delay = 0, duration = 5, inputs = setOf(RetroPadButton.B, RetroPadButton.UP)),
        MacroStep(delay = 0, duration = 1, inputs = setOf(RetroPadButton.B))
    )

    // 游戏键 A+B：RetroPad B(攻击) + RetroPad A(跳)。
    private val guardAbSteps = listOf(
        MacroStep(delay = 0, duration = 5,
            inputs = setOf(RetroPadButton.A, RetroPadButton.B))
    )

    // 游戏键 A+C：RetroPad B(攻击) + RetroPad Y(能量/Shot)。
    private val guardAcSteps = listOf(
        MacroStep(delay = 0, duration = 5,
            inputs = setOf(RetroPadButton.B, RetroPadButton.Y))
    )

    // 前冲 →→：两次向右，中间短暂松开。约 4 帧按 / 2 帧间隔。
    private val dashForwardSteps = listOf(
        MacroStep(delay = 0, duration = 4, inputs = setOf(RetroPadButton.RIGHT)),
        MacroStep(delay = 2, duration = 4, inputs = setOf(RetroPadButton.RIGHT))
    )

    private val dashBackSteps = listOf(
        MacroStep(delay = 0, duration = 4, inputs = setOf(RetroPadButton.LEFT)),
        MacroStep(delay = 2, duration = 4, inputs = setOf(RetroPadButton.LEFT))
    )

    // 移位跳：方向键 + 跳(B -> RetroPad A)。先按方向，再加跳。
    private val jumpShiftForwardSteps = listOf(
        MacroStep(delay = 0, duration = 3, inputs = setOf(RetroPadButton.RIGHT)),
        MacroStep(delay = 0, duration = 6,
            inputs = setOf(RetroPadButton.RIGHT, RetroPadButton.A))
    )

    private val jumpShiftBackSteps = listOf(
        MacroStep(delay = 0, duration = 3, inputs = setOf(RetroPadButton.LEFT)),
        MacroStep(delay = 0, duration = 6,
            inputs = setOf(RetroPadButton.LEFT, RetroPadButton.A))
    )

    val profile = MacroProfile(
        id = ID,
        title = TITLE,
        fps = FPS,
        // Verified actual GET_STATUS: "GET_STATUS PLAYING mame,grdians".
        coreAliases = setOf("mame"),
        romPatterns = listOf("grdians"),
        actions = listOf(
            MacroAction(ACTION_ATTACK_COMBO, "全员通用：攻击×4 连段", attackComboSteps),
            MacroAction(ACTION_SPECIAL_LR, "通用必杀1：按住攻击 + 后→前", specialLeftRightSteps, relativeToFacing = true),
            MacroAction(ACTION_SPECIAL_DU, "全员通用必杀2：按住攻击 + ↓↑", specialDownUpSteps),
            MacroAction(ACTION_GUARD_AB, "全员共通：保险 A+B（耗能量）", guardAbSteps),
            MacroAction(ACTION_GUARD_AC, "全员共通：大保险 A+C（耗血）", guardAcSteps),
            MacroAction(ACTION_DASH_FORWARD, "前冲：前前", dashForwardSteps, relativeToFacing = true),
            MacroAction(ACTION_DASH_BACK, "后撤：后后", dashBackSteps, relativeToFacing = true),
            MacroAction(ACTION_JUMP_SHIFT_FORWARD, "移位跳：前+跳", jumpShiftForwardSteps, relativeToFacing = true),
            MacroAction(ACTION_JUMP_SHIFT_BACK, "移位跳：后+跳", jumpShiftBackSteps, relativeToFacing = true)
        ),
        triggerBindings = mapOf(
            MacroTrigger.R1 to ACTION_ATTACK_COMBO,
            MacroTrigger.L1 to ACTION_SPECIAL_LR,
            MacroTrigger.R2 to ACTION_SPECIAL_DU,
            MacroTrigger.L2 to ACTION_GUARD_AB,
            MacroTrigger.R3 to ACTION_GUARD_AC,
            MacroTrigger.L3 to ACTION_DASH_FORWARD
        )
    )
}
