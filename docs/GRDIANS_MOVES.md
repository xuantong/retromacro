# 《电精2》全角色与默认快捷宏

当前请先阅读[八角色配置、完整动作帧表及测试说明](GUARDIANS_ROSTER.md)。下方为早期默认布局和历史实测记录。m1n 已能分角色绑定不同招式，LB 在自动模式使用双向输入。

资料整理：3DM《电精2出招表》 <https://www.3dmgame.com/gl/3774348.html>，
角色/招式名对照：街机岛《电神魔傀2全人物详解》 <https://m.jjdao.com/news/202103530.html>。
这些网络出招表尚未逐角色逐招在 ROM 中实测；**已实测**范围见本文末。

## 8 名可选角色

| 中文名 | 英文名 | 按住攻击 + ←→（通用必杀1） | 按住攻击 + ↓↑（通用必杀2） |
|---|---|---|---|
| 天使 / 泽尔迪亚 | Zeldia | 螺旋奔袭 | 羽翼折 |
| 刃零 | Jinrei | 天龙牙 | （3DM 未给名，第二形态/光环） |
| P型机器人 | P.BELVA | 音速拳 | （3DM 未给名，空中可扫落） |
| 异形兽 / 怪兽 | Skullbyule | 蜂刃 | 背刺 |
| 塔鲁克斯 / 肌肉男 | Tulks | 火焰屐 | 暴力摔投 |
| 胧 天明 | Rou | 雷霆鞭袭 | 腕电斩 |
| 吉鲁利安 / 魔傀 | Girulian | 烈脚三连袭 | 火烈弹 |
| 黑骑士 | Kurokishi | 红莲肘 | 通天碎 |

**这 8 名角色都共用同一组必杀输入**（按住攻击 + ←→，按住攻击 + ↓↑），
所以默认快捷宏不需要识别当前选的是哪个角色；招式名/特效不同，但输入相同。

## m1g 默认快捷宏（四肩键直通）

| GameSir 键 | 默认动作 id | 输入 | 作用/适用 |
|---|---|---|---|
| RB（R1） | `attack_combo` | 攻击 ×4 | 原地组合拳连段；全员通用 |
| LB（L1） | `universal_special_lr` | 按住攻击 → 再 ←、→ | 通用必杀1；8 角色各有不同招式名 |
| RT（R2） | `universal_special_du` | 按住攻击 → 再 ↓、↑ | 通用必杀2；8 角色各有不同招式名 |
| LT（L2） | `guard_attack_ab` | 游戏 A+B（攻击+跳） | 保险，消耗能量，范围攻击/无敌 |
| R3 | `guard_attack_ac` | 游戏 A+C（攻击+Shot） | 大保险，消耗生命；需可按压摇杆的手柄 |
| L3 | `dash_forward` | →→ | 前冲；需可按压摇杆的手柄 |

> 键位说明：这里的“攻击”是游戏键 A，即 RetroPad **B**（键盘 z）；游戏“跳”B = RetroPad A（x）；
> 游戏“Shot/能量”C = RetroPad Y（a）。RetroPad 字母和游戏面板 A/B/C 不是同一套。
> LT/RT 原先在 RA 里是慢动作/快进热键；m1g 在 `onKeyEvent` 中消费四个肩键把它让给宏。
> 面键 A/B/X/Y、十字键、Start/Select 不受影响。

### 其他全员共通操作（资料；当前未绑定为默认宏）

- 前冲 `→→`，移位跳 `方向键+B`，防御 `按住A`，快速防御 `反方向+A`
- 躲避 `↑↑ / ↓↓`，背击 `←+A 或 →+A`，倒地攻击 `B+↓A`
- 受身：被抓住/扔出时快速连打 `A+B`
- 组合拳：原地连续 A、按住 ↑+A、按住 →+A、按住 ↓+A（四种）
- 保险 `A+B`（耗能量），大保险 `A+C`（耗血）

profile 还定义了 `dash_back`（←←）、`jump_shift_forward`（→+B）、
`jump_shift_back`（←+B），目前没有绑定触发键。

## 当前实测范围

- **已验证**：攻击×4、通用必杀1（`universal_special_lr`）、通用必杀2
  （`universal_special_du`）、保险 A+B（`guard_attack_ab`）在 Zeldia 存档上通过
  `MacroRuntime → Shizuku UserService` 的调试广播触发，截图见
  `device-assets/phone/grdians_recon/grdSpecialLR_b.png`、`grdSpecialDU_b.png`、`grdGuardAB_a.png`。
- **只定义未单独真机验证**：大保险 A+C、前冲、后撤、移位跳；以及其余 7 名角色的通用必杀。
- **方向已修复（m1h）**：RA 1.22.2 没有把 GameSir 的 HAT/左摇杆轴送进游戏；m1h 在
  `AccessibilityService.onMotionEvent` 收到 HAT/轴后，经 UserService 独立 held-key 路径
  注入键盘方向 down/up。已用同名同 VID/PID 的虚拟 GameSir 验证 HAT 右/左、左摇杆右均能使
  Zeldia 横移；HAT 右→`held directions 0→8`，HAT 左→`0→4`。详见
  `docs/GRDIANS_RECON.md` 的方向排查小节。

> 本文只整理输入法/默认宏，不包含任何 ROM、核心或游戏数据。
