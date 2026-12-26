# 《电精2》(Guardians / Denjin Makai II) 适配侦察记录

状态：进行中（Goal round 1）。目标是配置驱动 profile + 不占核心游戏按键的触发方式；目前只完成加载/入口/选角/暂停存档。

## 加载与核心

- ROM: `/storage/emulated/0/ROMs/mame2003_plus/grdians.zip` (14,199,857 bytes)
- Core: `/data/data/com.retroarch.aarch64/cores/mame2003_plus_libretro_android.so`
- 启动：
  `am start -n com.retroarch.aarch64/com.retroarch.browser.retroactivity.RetroActivityFuture -e ROM <rom> -e LIBRETRO <core>`
- `GET_STATUS` 返回 **`GET_STATUS PLAYING mame,grdians`** —— 注意 core 字段是 **`mame`**，不是 `mame2003_plus`。profile 匹配要按实际返回值。
- 启动后画面顺序（约几十秒）：MAME 自检（ROM/RAM OK）→ Guardians logo → 若干角色介绍/演示 → attract 游戏画面（底部 CREDIT(S) 0）→ 投币后进入角色选择。
- 证据：`device-assets/phone/grdians_recon/grdians_load1.png`（自检）、`grdians_load2.png`（logo）、
  `grdians_load3.png`（attract 游戏）、`grdians_fresh_after1.png`（角色选择）、`grdians_fresh_stage4.png`（关卡）。

## 进入游戏的按键（已实测）

MAME 2003-Plus 的 core option 里 `mame2003-plus_input_interface="simultaneous"`、`mame_remapping="enabled"`。
- 用 RetroArch 键盘映射的 `input_player1_select`=T 和 `input_player1_start`=Enter 投币/开始没有成功。
- **改用 MAME 原始键盘约定：Android KEYCODE_5(12) = 投币，KEYCODE_1(8) = 1P Start，成功。**
  发送后进入角色选择（`grdians_fresh_after1.png`）。
- 角色选择中 `input_player1_a`（键盘 x / Android KEYCODE_X=52，RetroPad A）确认 Zeldia。
  确认后需要连续等约 2 秒通过过渡才进关卡；**过渡中发 NCI PAUSE_TOGGLE 会回退到选角**（观察：1P 光标消失后恢复又回来），
  所以流程必须是：`x → 等约 2.2s 进入关卡 → 再暂停`。
- 成功后 `GET_STATUS PAUSED mame,grdians`，已保存 slot0:
  `/storage/emulated/0/RetroArch/states/MAME 2003-Plus/grdians.state`（42325B, 2026-12-26 10:46）。
  画面 `grdians_fresh_stage4.png`：1P ZELDIA ×1、TIME 37、关卡内、PAUSED。

## 角色选择顶部指令表（放大图：grdians_commands_crop.png）

资料确认（公开攻略/百科与 MiSTer MRA）：

| 游戏键 | 作用 |
|---|---|
| A | 攻击（按 A 可防御? 攻略写“防御: 按住A”） |
| B | 跳跃 |
| C | 能量/飞行道具（Shot） |
| Y | Pause（MiSTer 默认；待实测） |

共通操作（资料，待实测）：
- 前冲：→→
- 移位跳：方向键 + B
- 组合拳：原地连续 A / 按住↑+连续 A / 按住→+连续 A / 按住↓+连续 A
- 保险：A+B（耗能量）
- 大保险：A+C（耗血）

### 真实按键映射（Round 3 实测 + 源码确认）

**重要：steam 攻略/街机面板上的 A/B/C 是游戏自己的键名，不等于 RetroArch 的 A/B/C。**

- `mame2003-plus-libretro/src/mame2003/mame2003.c` 的 Classic Gamepad 映射：
  RetroPad **B→MAME P1 Button1**，**A→Button2**，**Y→Button3**，**X→Button4**，
  L→Button5，R→Button6，L2→7，R2→8，L3→9，R3→10。
- `src/drivers/seta2.c` 的 `INPUT_PORTS_START( grdians )` 只用 **IPT_BUTTON1/2/3**
  （另外有 START/COIN），没有用 Button4+。
- 我们的 `retroarch.cfg` 键盘映射：`input_player1_a=x(52), b=z(54), x=s(47), y=a(29), l=q, r=w`。
  综上，实际键盘操作是：

| 游戏动作（街机键名） | MAME | RetroPad | RetroArch 键盘 | Android KEYCODE |
|---|---|---|---|---|
| Attack 攻击（A） | Button1 | B | **z** | 54 |
| Jump 跳跃（B） | Button2 | A | **x** | 52 |
| Shot/能量（C） | Button3 | Y | **a** | 29 |
| 未使用 | Button4 | X | **s** | 47 |

实机证据：
- 发 `z` → `grdB_early/mid/late.png` 中段出现蓝色击打特效、分数 +10 → **Attack**。
- 发 `x` → `grdXjumpB2.png` Zeldia 离地、影子在地上 → **Jump**。
- 发 `a` → `grdYshot.png` 出现与攻击/跳跃不同的低位展翼前冲/能量动作 → **Button3（Shot/能量）**。
  （未逐帧拆解是否飞行道具，但其键位与实际响应对应 Button3。）

**空闲键（供宏触发选择）**：grdians 只读 Button1..3；所以
Button4=`s`、Button5/6=`RetroPad L/R`（X5 Lite 的 LB/RB 对应 R1/L1→RetroPad L/R）、
Button7/8（L2/R2）等都不在游戏输入里。**候选：LB/RB 作为电精2的宏触发，不占
A/B/C 核心操作。** 注意 RA 全局热键里 L2=慢动作、R2=快进；LB/RB(Button5/6) 更干净。

## 下一步（Goal 剩余部分）

1. ~~逐键验证 A/B/C~~（Round 3 已完成：z=Attack, x=Jump, a=Shot）。
2. 验证可复现连段（先试 Attack 连打 / →→前冲 / →+Attack 等）。
3. 实测空闲键（LB/RB 等）是否对游戏无副作用；做不占核心游戏键的触发方案。
4. 设计配置驱动 profile（core=mame, rom=grdians, 按键/时序/触发）并写代码真机验证。

## 既有参考（旧 SF2 阶段）

- SF2 最终版本 v0.2.0-m1e (versionCode 5)，21 个 core 测试通过。
- 公开仓库：GitHub xuantong/retromacro（commit 4a25f2d），Gitee xuantong11607/retromacro。
- 公共仓库不含 device-assets（本记录中的截图在本机 device-assets/phone/grdians_recon/）。

## Round 2/3 过程与修正（避免重犯）

- `grdians.state` 是在角色选择确认后、Zeldia 正在动作时保存的（TIME37，×1）；
  不是稳定 idle 状态。
- **NCI `LOAD_STATE` 的暂停/加载顺序很挑**：在 PAUSED 下发 LOAD_STATE 后画面没有回到 TIME37；
  在 PLAYING 下发 LOAD_STATE 成功恢复到 TIME36–37（`grd_loadcheck.png`）。
  `LOAD_STATE` 后不能再用固定 sleeps 夹 PAUSE，否则会被后续加载/过渡覆盖；
  恢复后先 GET_STATUS，再单独做 PAUSE_TOGGLE。
- 实测发现：先 PAUSE_TOGGLE→马上 LOAD_STATE→阻塞注入 `x`，截图与上一张**字节相同**
  （`grdXjump.png` == `grdAlt.png`），说明上述链里游戏当时并未响应按键；
  改成“当前已是加载好的画面→只 PAUSE_TOGGLE→阻塞注入”才拍到 `x=Jump`。
  **以后做按键实验：先稳定在已加载状态，只做一次 PAUSE_TOGGLE + 注入，不再把 LOAD 塞进同一链。**
- 之前把 `z` 当 `input_player1_b` 以为是 Jump，但 mame2003+ 的 Classic 布局是
  RetroPad B→Button1、A→Button2。因此 z 的蓝爆/+10 实际是 Attack，x 的确认后入场动作是 Jump。
  以上“小结论”已在本文件真实按键映射节更正。
- 存档已被打乱过（TIME31 倒地、TIME38 ×0 等）；需要的话可重新从选角流程建立新
  `grdians.state`。当前 PAUSED 在 TIME35/36 一带，状态由最新 LOAD/暂停决定。

## Round 4：可复现连段

- 新增 `probe/SequenceKeyProbe.java`（javac+d8，jar 放 `/data/local/tmp/seqkeyprobe.jar`）：
  `SequenceKeyProbe <deviceId> <holdMs> <gapMs> <modifierCode|0> <code1,code2,...>`
  可按固定毫秒间隔顺序按多个键，并可全程按住一个 modifier（如 RIGHT=22）。
- 连段测试：从 `grdians.state` 恢复后执行
  `SequenceKeyProbe 1 80 120 0 54,54,54,54`（z=Attack 连按 4 次，间隔120ms）。
  结果 `grdComboA.png`：分数 **0000070**，屏幕 **03 HITS OVER / NEW RECORD**，
  Zeldia 蓝色击打特效打中敌兵——单发 z 只有 +10/1 hit，连打 4 次产生 3-hit 连段。
- 重复性：同流程再做一遍得到 `grdComboB.png`，与 A **SHA-256 完全相同**
  (`3a01bb6903ed8a4244019f69f7b0178bd8fdae1238c5bc589ce6d4e59ae77bf5`)，
  证明在该存档上该时序可精确复现。
- 目前这是“原地连续按 Attack”的共通组合拳之一；资料里的
  ↑/→/↓ + 连续A、前冲、移位跳、A+B（保险）、A+C（大保险）尚未逐个验证。
- 下一步：验证空闲触发键（LB/RB→RetroPad L/R→MAME Button5/6，grdians 不理）
  是否完全不影响游戏；然后实现配置驱动 profile / 触发并把连段接进 MacroRuntime。

## Round 5：配置驱动 profile + 不占核心按键的触发（v0.2.0-m1f）

### 代码改动（core/app）

- 新 `core/MacroProfile.kt`：`MacroTrigger{R3,L3,R1,L1}`、`MacroAction(id,title,steps,mirrorHorizontal)`、
  `MacroProfile(..., actions, triggerBindings)` + `actionFor(trigger)`。profile 不再是单 steps。
- `Sf2Hadoken`：actions = `hadoken` (mirror false) / `hadoken_mirror` (mirror true)；
  R3/R1→hadoken，L3/L1→hadoken_mirror（保持旧行为）。
- 新 `GrdiansCombo`：id `mame:grdians`，coreAliases=`mame`，romPatterns=`grdians`，
  action `attack_combo`：4×`MacroStep` 只按 RetroPad B（fps60：5 帧按/7 帧间隔 ≈83/117ms），
  四个 trigger（含 R1/L1 = LB/RB）都绑定它。
- 新 `MacroProfiles`：`find(game)` 列表匹配 + `requiredButtons(action)`（镜像后）。
- `MacroRuntime`：`trigger(trigger: MacroTrigger...)` 按 UDP 游戏找 profile、按 trigger 找 action，
  只解析该 action 需要的 RA config 键，compile(action.steps, profile.fps, action.mirrorHorizontal)；
  旧 Boolean mirror 重载保留。`MacroAccessibilityService` 四个物理键分别传 MacroTrigger。
  `MacroTestReceiver` 新增 `--es trigger R1`（旧 `--ez mirror` 仍可用）。
- `MainActivity` 改为显示动态 profile 列表。
- 测试：新增 `GrdiansProfileTest`（匹配/绑定/时间线; down offsets 0/200/400/600ms，
  last=683.333ms，只按 B=54）与 `MacroProfilesTest`（按 game 选 profile、SF2 绑定、
  requiredButtons/mirror）。`gradle :core:test :app:assembleDebug` BUILD SUCCESSFUL，
  versionCode=6/versionName=`0.2.0-m1f`，root pm install 成功。
- 重装后 Shizuku binder 曾掉（not running）；按 root 启动 UI 提示操作前先给 Magisk
  uid10148 policy=2（allow）授权，然后 Shizuku “启动”成功（`shizuku_server` root）；
  RetroMacro 自动 connected（UserService pid19487 uid0）。

### 端到端验证（新 MacroRuntime，不是 app_process 探针）

1. `--es trigger R1` 调试广播（force=true）；从 `grdians.state` LOAD 后：
   - `debug-broadcast: execute profile=mame:grdians action=attack_combo mirror=false
     events=8 keyMap=B=54 deviceId=1` → `timeline finished in 712ms`
   - `grdRuntimeCombo2.png`：**04 HITS OVER / NEW RECORD，分数 0000190**（说明
     `MacroScheduler` 的 5帧按/7帧间隔与直接序列探针一致能出 combo）。
2. 虚拟 uinput 手柄 id=24，`echo l1 > vp_ctl`（KEYCODE_BUTTON_L1=102）：
   - `trigger L1 ... keyCode=102 deviceId=24` → `L1: execute profile=mame:grdians
     action=attack_combo ... events=8 keyMap=B=54` → `timeline finished in 696ms`
   - `grdL1combo1.png`：**04 HITS OVER / 0000190**。
   - R1/L1 在 onKeyEvent 中仍被消费（return true），RA 收不到；grdians 驱动只定义
     IPT_BUTTON1..3，Button5/6（RetroPad L/R、LB/RB）闲置。所以对电精2来说，
     **LB/RB 触发不占任何核心游戏按键**（操作仍可 A/B/C=z/x/a）。
3. 下一步：做 SF2 回归验证（重构后仍要正向/镜像 Hadoken），更新 README 并提交/推送
   到 GitHub/Gitee；之后再考虑给电精2增加第二个动作/更全 combo 或角色。

## Round 6：配置驱动重构后的 SF2 回归

- 启动 FBNeo `sf2.zip`（重装后 RA 重启内容，GET_STATUS `PLAYING fb_alpha,sf2`）。
- **forward**：载入 left/fullHP 状态后 `--es trigger R3` →
  `profile=fbneo:sf2 action=hadoken mirror=false events=6 keyMap=DOWN=20,RIGHT=22,Y=29`
  → `timeline finished in 145ms`。`sf2_reg_fwd4.png` 清楚看到 Ryu 向右的蓝色波动拳
  （`sf2_reg_fwd3.png` 是早一帧前摇）。
- **mirror**：载入 right/fullHP 状态（Ryu 在 KEN 右侧朝左）后 `--es trigger L3` →
  `profile=fbneo:sf2 action=hadoken_mirror mirror=true events=6 keyMap=DOWN=20,LEFT=21,Y=29`
  → `timeline finished in 146ms`。`sf2_reg_mir2.png` 看到 Ryu 在右侧朝左出招、KEN 被击中。
- 结论：从 `Sf2Hadoken.profile` 单 steps 重构到 `actions+triggerBindings`
  之后，SF2 的正向/镜像动作与之前行为一致，回归通过。
- 测试统计：core 共 **28** 个 JVM 测试通过（原 21 + GrdiansProfileTest 4 + MacroProfilesTest 3）。
- README 已更新为双 profile 状态；本 recon 文档与 `docs/images/grdians-combo.png` 一起进入公开仓库。

## Round 7（续）：实体 GameSir X5 Lite 复测《电精2》

- 手机当次只走无线 ADB `192.168.0.34:5555`（USB serial 不在）；RA 仍在
  `PAUSED mame,grdians`。用户重新接上手柄后，Android 识别 `GameSir-X5 Lite`：
  先 `input device added id=25`，12:01:18 重连为 **device id=26**（键源码 0x501）。
- **前台 gate 正常**：第一次按物理 RB 时手机在 launcher，日志
  `trigger R1 ... keyCode=103 deviceId=26` → `R1 blocked: RetroArch is not foreground`。
  用 HOME→`am start --activity-reorder-to-front` 回 RA 后产生
  `12:02:18.900 WINDOW com.retroarch.aarch64`，gate 才 armed。
  恢复后若 RA 自动变 PLAYING 而测试条件需要 PAUSED，用 `LOAD_STATE→PAUSE_TOGGLE`
  回到 fresh TIME37；暂停时应看到 `UDP GET_STATUS 没返回 PLAYING 游戏` 而不是 execute。
- **物理 RB 成功**（fresh state）：日志 12:05:19.179 / 20.341 / 22.049
  `trigger R1 (X5 Lite forward) keyCode=103 deviceId=26` →
  `R1: execute profile=mame:grdians action=attack_combo mirror=false events=8
  keyMap=B=54 deviceId=1` → `timeline finished in 690/693/697ms`。
  `grdPhysRB_single_a/b/c.png` 分别拍到分数 30 / 60 / **03 HITS OVER / NEW RECORD / 0000300**。
- **物理 LB 成功**（fresh state）：12:06:09.667 的一次 L1 在恢复前被正确拒绝
  （`L1: UDP GET_STATUS 没返回 PLAYING 游戏`）；窗口内 10.294 / 12.151 / 14.311
  `trigger L1 (X5 Lite mirror) keyCode=102 deviceId=26` →
  `L1: execute profile=mame:grdians action=attack_combo mirror=false events=8
  keyMap=B=54 deviceId=1` → `timeline finished in 691/691/698ms`。
  `grdPhysLB_single_a/b/c.png`：分数 210 → **04 HITS OVER / NEW RECORD / 0001410**，
  Zeldia 把敌兵击倒。
- 公开证据图：`docs/images/grdians-physical-rb.png`（RB 03 HITS）、
  `docs/images/grdians-physical-lb.png`（LB 04 HITS）。
- 结论：实体 GameSir X5 Lite 的 **RB、LB** 都经真实
  `onKeyEvent → MacroRuntime → MacroProfiles(mame:grdians) → Shizuku UserService`
  触发了 Attack×4 配置 action；完成 M1e 时“实体手柄只验过 SF2 / 电精2 只验过虚拟 uinput”
  的缺口。LB/RB 被 onKeyEvent 消费，grdians 不用 Button5/6，故不占核心按键。
- 待查现象：每次请用户“只按一下”的窗口内，日志均出现约 3 次
  `trigger R1/L1`（间隔约 0.8–1.7s）。用户称只按一次；尚未确认是手动多次还是手柄
  turbo/重复上报。两次重叠被 busy 保护忽略（`R1 ignored: macro already running`），
  未发现损坏；后续需排查，已列入 README 下一步。

## Round 8：m1g 默认快捷宏（8 角色通用输入）+ 方向排查

### 默认快捷宏（v0.2.0-m1g，versionCode 7）

用户选择“四肩键直通”。8 名可选角色全部共用以下输入（以游戏键名 A/B/C）：

- 攻击连打、`按住 A + ←→`（通用必杀1）、`按住 A + ↓↑`（通用必杀2）、
  保险 `A+B`、大保险 `A+C`、前冲 `→→`、移位跳 `方向+B`。
- 完整角色/招式名对照与来源见新文档 `docs/GRDIANS_MOVES.md`。

`GrdiansCombo` 默认绑定（MacroTrigger 新增 L2/R2）：

| 键 | action id | 当前状态 |
|---|---|---|
| RB R1 | `attack_combo` | 早先已验证 |
| LB L1 | `universal_special_lr`（Hold-A+←→） | 已验证 |
| RT R2 | `universal_special_du`（Hold-A+↓↑） | 已验证 |
| LT L2 | `guard_attack_ab`（A+B） | 已验证 |
| R3 | `guard_attack_ac`（A+C） | 已定义未单独验证 |
| L3 | `dash_forward`（→→） | 已定义未单独验证 |

还定义了未绑定的 `dash_back`、`jump_shift_forward`、`jump_shift_back`。
`MacroAccessibilityService` 现在消费 R1/L1/R2/L2 四个肩键（DOWN/UP）并分别把
L2/R2 传给 `MacroTrigger.L2/R2`；RA 原先的 LT 慢动作 / RT 快进热键被让给宏。
面键 A/B/X/Y 仍透传。`MacroTrigger` 增加 R2/L2，SF2 的绑定不变。

新宏验证（m1g 安装后 `--es trigger` 调试广播，Zeldia fresh state）：
- L1 → `execute profile=mame:grdians action=universal_special_lr ... events=6
  keyMap=B=54,LEFT=21,RIGHT=22` → 255–292ms；`grdSpecialLR_b.png` 出现螺旋旋击/敌兵浮空，
  分数 0000240。
- R2 → `action=universal_special_du ... keyMap=B=54,DOWN=20,UP=19` → 255ms；
  `grdSpecialDU_b.png` 展翼升空、敌兵被顶飞，0000800。
- L2 → `action=guard_attack_ab ... events=4 keyMap=A=52,B=54` → 88ms；
  `grdGuardAB_a.png` 范围爆炸/耗能量，0000040。
- 回滚显式 h0 绑定与 analog0 后（final：retropad、analog_dpad_mode=1、无显式 h0、
  skip_disclaimer enabled）再次广播 L1：同 action 成功（255ms）。
- 测试：`core` JVM 32 个通过（GrdiansProfileTest 8），`:app:assembleDebug` BUILD SUCCESSFUL；
  APK 0.2.0-m1g 已装。

### 实体 GameSir 方向 → 仍未解决（不能宣称修好）

- `getevent -lt /dev/input/event9` 能抓到 GameSir 的 `ABS_HAT0X 1/0`（真实按住时
  HAT0X 稳定=1；早先的1/0交替是多次点按/触碰），`getevent -pl` 也能看到设备有
  ABS_HAT0X/Y 和 KEY_LEFT/RIGHT。
- 键盘注入 `KEYCODE_DPAD_RIGHT=22`：simultaneous 下 500ms 会纯右移（score0）；
  retropad 下 250ms 纯右移、500ms 会因 Android key repeat 被当 →→ 前冲而出现 HITS。
  证明 RA config 的 direction 可用；HAT 却不行。
- 试过（均未让 GameSir/合成 HAT 横移）：
  * `input_player1_analog_dpad_mode` 1→0（已知 issue #1780 “analog_dpad_mode=1 禁用
    SNES D-pad”）；1/0 都试；
  * `mame2003-plus_input_interface` simultaneous→retropad（官方推荐默认）；
  * 显式 `input_player1_{up,down,left,right}_btn="h0up/h0down/h0left/h0right"`；
  * `sendevent /dev/input/event9 3 16 1`（ABS_HAT0X=1，带 SYN）在 LOAD_STATE 后
    0.45s；`getevent` 确认合成事件被内核读到，但 Zeldia 仍原位（score0 TIME36）；
  * 先 PAUSED 按住再恢复的做法后来发现有方法论问题：RA 暂停时可能忽略输入，
    不能据此判定；之后改为恢复后再发/LOAD 后发 HAT，仍未移动。
- 最终手机配置：`input_player1_analog_dpad_mode=1`，`input_player1_*_btn` 恢复 `nul`，
  `mame2003-plus_input_interface=retropad`，`mame2003-plus_skip_disclaimer=enabled`，
  `input_player1_*` 键盘方向仍为方向键。
- 仍需继续（不再让用户陪测）：更严格验证 sendevent 是否到 InputReader、用 uinput 虚拟
  GameSir 同名同 VID/PID 做 HAT 注入、查 RetroArch Android HAT 映射/版本已知问题、
  或暂时在 app 层做方向方案。

## Round 9：方向修复（m1h）—— AccessibilityService.onMotionEvent + UserService relay

- 用 uinput **同名同 VID/PID（13623/4374）虚拟 `GameSir-X5 Lite`**（id33, /dev/input/event9）
  来模拟，自动测试：
  - `sendevent ... BTN_SOUTH` 攻击键成功（Zeldia 出拳、分数10），RA toast 显示
    “GameSir-X5 Lite 已在端口1中配置” → autoconfig 本身已应用，面键路径正常。
  - 直接给 RA 发 `ABS_HAT0X=1` 或 `ABS_X=32767` 都不动（复现了实体手柄问题）。
- 在 `MacroAccessibilityService.onMotionEvent` 加日志后发现：Android 把 GameSir 的轴
  MotionEvent 送到 AccessibilityService，**source=0x1000010（SOURCE_JOYSTICK）**，
  与 Key 事件 source=0x501 不同；`hatx=1.0` 可直接读到！
- 修复（m1h）：
  - `MacroAccessibilityService.onMotionEvent` 从 `AXIS_HAT_X/Y`、`AXIS_X/Y`（deadzone0.5，
    Y负=上）组成方向 mask（bit: UP1,DOWN2,LEFT4,RIGHT8），变化时调
    `MacroRuntime.updateDirectionMask(mask)`。
  - AIDL 新增 `holdDirectionKey / releaseDirectionKey / releaseAllDirectionKeys`；
    `UserService` 维护独立 heldDirections 表（不经过 TimelineExecutor，不会“时间表结束
    finally 自动释放”），用 `InputInjector` 发键盘方向 DOWN/UP。
  - `MacroRuntime.updateDirectionMask` 做 diff，只对新增/移除方向调用 hold/release；
    注入键码 19/20/21/22（对应当前 RA config 的 up/down/left/right 键盘绑定）。
    `cancel` / 离开 RA 的 window 事件会 `clearHeldDirections` + UserService releaseAll。
  - 触发宏时（dispatchMacro）会先清空方向 mask，避免 relay 按住的键与宏时间表冲突。
- 自动验证结果（全部虚拟 GameSir，fresh state LOAD_STATE 后发送）：
  - HAT0X=1（右）→ `held directions 0x0 -> 0x8` → `grdRelayHat_a/b.png`：Zeldia 从 x≈430
    右移到≈650→≈750；`0x8 -> 0x0`。
  - HAT0X=-1（左）→ `0x0 -> 0x4` → `grdRelayHatLeft_a.png`：Zeldia 从 x≈430 左移到≈350；
    `0x4 -> 0x0`。
  - 左摇杆 ABS_X=32767（右）→ `0x0 -> 0x8` → `grdRelayStick_a.png`：Zeldia 同样右移。
  - 由此修复了 RA 1.22.2 下 GameSir 方向轴 (HAT/左摇杆) 不进游戏的问题；不再修改 RA
    config/OPT 做方向 workaround（当前保留 retropad、analog1、skip_disclaimer enabled，
    无显式 h0 绑定）。
- 说明：m1h 验证的是虚拟 GameSir（同名/同 VID/PID，输入事件路径与真实相同）；实体手柄
  在 14:15 断开未见 id32，后段未重连复测。真的 GameSir HAT getevent 在此前已证实有事件；
  下次实体连上再做自然游玩确认。
- 版本：`0.2.0-m1h`, versionCode8；32 core JVM tests；rebuild/安装验证。
