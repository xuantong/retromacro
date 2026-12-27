# RetroMacro

Android 复古街机按键宏原型：通过 **AccessibilityService** 捕获手柄触发键，读取 RetroArch 的 UDP 状态与键盘配置，再经由 **Shizuku UserService** 注入带绝对时码的键盘事件。

**v0.3.0 · 热门街机四肩键试用版**，新增六款横版过关游戏，保留《电精2》和 SF2。适配 RetroArch + MAME 2003-Plus 的 Classic Gamepad 布局。新游戏尚待逐招实机验证。

打开「热门街机 · 修改或分享四肩键」选游戏、换招、保存。启动游戏后自动匹配。默认 **RB 连打，LT 双键解围（可能耗血）**，下表的 LB 和 RT 各有不同。复制任意一条完整分享码，发给同样安装了 0.3.0 的朋友，在「粘贴分享码」中预览并保存。

| 游戏 | LB | RT | 默认分享码 |
|---|---|---|---|
| 恐龙快打 | 下上必杀 | 冲刺攻击 | `RM1/dino/rise/combo/escape/rush` |
| 名将 | 冲刺跳攻 | 冲刺攻击 | `RM1/captcomm/cannon/combo/escape/rush` |
| 惩罚者 | 下上必杀 | 前跳攻击 | `RM1/punisher/rise/combo/escape/fly` |
| 快打旋风 | 空中下击 | 前跳攻击 | `RM1/ffight/drop/combo/escape/fly` |
| 三国志Ⅱ · 赤壁之战 | 下上必杀 | 前跳攻击 | `RM1/wof/rise/combo/escape/fly` |
| 圆桌骑士 | 重斩 | 格挡 | `RM1/knights/heavy/combo/escape/block` |

《惩罚者》想改成 RT 跳投手雷，可用 `RM1/punisher/rise/combo/escape/bomb`。每次成功投掷会消耗手雷。详见[适配说明与出招参考](docs/ARCADE_PACK.md)。

### 早期版本验收

**m1q** 在 36 组存档双发中有 32 组能看到两段动作。修复胧天明自动模式反向估计时不出鞭的问题。在开场档对照中，分段输入后能看到鞭子两次伸出。新增连续截图、能量条读取及单发对照。详见[游戏画面验收](docs/GUARDIANS_MOTION.md)。其他场景仍需复测。

**m1n** 支持《电精2》八角色选人、分角色保存按键和导出[帧表](profiles/guardians.tsv)。FOLLOW_INPUT 下水平必杀会在一次按住攻击内覆盖两个方向顺序。连按等待跟随实际动作，适用于同招和水平、垂直必杀交替。281 项配置均已通过至少一次真机输入核对。泽尔迪亚开场水平必杀反向估计左右各 30/30，双发和条件招式仍在验收。详见[八角色配置和复测](docs/GUARDIANS_ROSTER.md)。

m1l 增加可选的泽尔迪亚同招连按等待（LB 1.2 秒、RT 1 秒）。m1l 的固定朝向 LB、RT 单发已在一台手机通过左右各 30 次画面核验，合计 120/120。自动朝向和连续双发稳定率待验收。见[真机回放与交接](docs/GUARDIANS_REPLAY.md)。

m1j 新增逐事件输入报告、晚点中止、有界重触发和相对朝向，推进定位“输入完成但没出招”。**COMPLETED_INPUT 不等于技能成功**。项目优先按键较少的横板过关游戏和可共享配置；后续按 [验收基线](docs/ACCEPTANCE_BASELINE.md)、[配置复用边界](docs/CONFIG_COMPATIBILITY.md)及 [路线图](docs/ROADMAP.md)推进。m1i 的实体输入检查保留在 [历史记录](docs/RELIABILITY_REVIEW.md)，不代表 m1j 的稳定施放已通过。

![SF2 正向波动拳](docs/images/sf2-forward.png)
![SF2 反向波动拳](docs/images/sf2-mirror.png)
![《电精2》Attack×4 连段](docs/images/grdians-combo.png)

## 特性

- **只对正确的前台游戏生效**：RetroArch 前台、`GET_STATUS` 返回 PLAYING、游戏 profile 匹配三者缺一不可。
- **配置驱动的 profile**：`MacroProfile` 含多个 `MacroAction` 与 `triggerBindings`；按 UDP `GET_STATUS` 的 core/rom 选游戏，再按物理触发选 action。已注册 8 个游戏配置。
- **不写死键位**：从 RetroArch 的实际 `input_player1_*` 配置解析每个 action 所需的 RetroPad 键（SF2 用 `DOWN/LEFT/RIGHT/Y`；电精2 根据动作使用方向和 `B/A/Y`）；缺失或 `nul` 会拒绝触发。
- **绝对偏移时间表**：一整个宏作为一次 Binder 调用交给 `UserService`，按微秒偏移注入键盘事件。
- **可取消、可释放**：离开游戏、服务中断、输入设备移除都会触发取消；`TimelineExecutor.finally` 释放所有按下的键，避免卡键。
- **可配置的物理触发键**：支持 R3/L3/R1/R2/L1/L2。GameSir X5 Lite 的四个肩键（LB/RB/LT/RT）是宏触发；m1g 的《电精2》默认宏为 RB=攻击连段、LB=通用必杀1、RT=通用必杀2、LT=保险。四个肩键都会被消费，不会同时触发 RA 的游戏动作/慢动作/快进；A/B/X/Y 面键正常透传。
- **GameSir 方向 relay（m1h）**：RetroArch 1.22.2 没有把 GameSir 的 HAT/左摇杆轴转成方向；`AccessibilityService.onMotionEvent` 收到 `SOURCE_JOYSTICK`（0x1000010）的 HAT/轴后，经独立 AIDL `holdDirectionKey/releaseDirectionKey` 注入键盘方向键 down/up。离开 RA / cancel 时统一释放，避免卡键。
- **极小的权限面**：AccessibilityService 只处理 window-state（判断前台包名）和 gamepad 按键；不读取屏幕内容。

## 已验证

- **65 个 JVM 单元测试**（`./gradlew :core:test`）：含 profile/trigger、电精2 时间线、IPC 校验、方向冲突、取消竞态、相对朝向、有界重触发与可控时钟执行测试。报告工具另有 Python 单元测试。
- **正向波动拳**：10 个全新 SF2 对局，8/10 在截图中直接抓到蓝色火球；日志 10/10 均有 `execute`。
- **反向波动拳**：满血 2P（Ryu vs 空闲 Ken）存档状态下循环 8 次，8/8 命中（FIRE 像素或 Ken 血条掉血）。
- **配置驱动重构后的 SF2 回归**：`trigger R3` → `profile=fbneo:sf2 action=hadoken mirror=false keyMap DOWN=20,RIGHT=22,Y=29`，抓到向右火球；`trigger L3` → `action=hadoken_mirror mirror=true keyMap DOWN=20,LEFT=21,Y=29`，在右侧朝左出招并击中 KEN。
- **真实手柄**：GameSir X5 Lite 的 RB（正向）/ LB（反向）通过真实 `onKeyEvent → MacroRuntime → Shizuku UserService` 执行成功。
- **零误触**：暂停、RetroArch 主菜单、活动内容不匹配、其他 ROM（`doubledr`）时只记录日志，不 execute。
- **真实拔线**触发 `input device removed → cancel macro`；时间表执行中的取消/释放由虚拟 uinput 手柄验证（`l3exit 170`）。
- **《电精2》可加载/真实键位**：MAME 2003-Plus 的 `grdians.zip` 正常运行；实测 **z=Attack、x=Jump、a=Shot/能量**。这是 MAME2003-Plus Classic Gamepad 映射（RetroPad B→Button1、A→Button2、Y→Button3）的结果，和 RetroArch 字面上的 A/B 不同。grdians 只使用 Button1–3；Button4（RetroPad X→s）及 Button5/6（RetroPad L/R→LB/RB）是空闲键。
- **《电精2》Attack×4 连段**：fps60、5 帧按/7 帧间隔（约 83/117ms）。直接序列探针同流程两次截图 SHA-256 完全一致（**03 HITS / 70**）；新的 `MacroRuntime → Shizuku UserService` 执行得到 **04 HITS OVER / NEW RECORD，0000190**（`grdRuntimeCombo2.png`）。m1f 时虚拟 uinput 手柄 L1 也曾触发它；**m1g 起 L1 改为通用必杀1**（见下）。
- **实体 GameSir X5 Lite 复测《电精2》**：设备 `GameSir-X5 Lite`（id=26）。物理 **RB（keyCode=103）** → `trigger R1 ...` → `execute profile=mame:grdians action=attack_combo ... events=8 keyMap=B=54`（690/693/697ms）；`grdPhysRB_single_c.png` 拍到 **03 HITS OVER / NEW RECORD / 0000300**。物理 **LB（keyCode=102）** 同样成功（691/691/698ms）；`grdPhysLB_single_b.png` 拍到 **04 HITS OVER / NEW RECORD / 0001410**。RB/LB 仍被消费，不占核心 A/B/C。
- **m1g 默认快捷宏（广播自动触发验证）**：`trigger L1` → `action=universal_special_lr`（Hold-A+←→；`grdSpecialLR_b.png` 有 Zeldia 螺旋旋击、分数 0000240）；`trigger R2` → `action=universal_special_du`（Hold-A+↓↑；`grdSpecialDU_b.png` 展翼升空、敌兵浮空，0000800）；`trigger L2` → `action=guard_attack_ab`（A+B；`grdGuardAB_a.png` 范围爆炸/耗能量，0000040）。R3 大保险 A+C、L3 前冲已定义、尚未单独真机验证。
- **方向已修复（m1h，app 层 relay）**：RA 1.22.2 的 HAT/轴路径不把 GameSir 方向送进游戏（`getevent` 证明 GameSir 会发 `ABS_HAT0X`；键盘方向注入可走）。`AccessibilityService.onMotionEvent` 实测能收到 `source=0x1000010` 的 HAT 事件（hatx=1.0）。relay 已用**同名同 VID/PID 的虚拟 GameSir** 端到端验证：HAT 右→`held directions 0x0→0x8`，Zeldia 从 x≈430 移到≈650；HAT 左→`0x0→0x4`，她左移到≈350；左摇杆 ABS_X 右→`0x0→0x8` 同样右移。截图：`grdRelayHat_a/b.png`、`grdRelayHatLeft_a.png`、`grdRelayStick_a.png`。实体 GameSir 此次后段未重连，但物理 HAT 的 getevent 事件已测到，源码同一路径。

详细过程、日志摘录与失败分析见 [docs/DEVELOPMENT_LOG.md](docs/DEVELOPMENT_LOG.md)；《电精2》侦察/键位/连段证据见 [docs/GRDIANS_RECON.md](docs/GRDIANS_RECON.md)；8 角色与默认快捷宏见 [docs/GRDIANS_MOVES.md](docs/GRDIANS_MOVES.md)。

![实体 GameSir RB 触发《电精2》03 HITS](docs/images/grdians-physical-rb.png)
![实体 GameSir LB 触发《电精2》04 HITS](docs/images/grdians-physical-lb.png)
![方向 relay：HAT 右，Zeldia 右移](docs/images/grdians-direction-relay-right.png)
![方向 relay：HAT 左，Zeldia 左移](docs/images/grdians-direction-relay-left.png)

## 工作原理

```
Gamepad key event
        │
        ▼
MacroAccessibilityService  (FLAG_REQUEST_FILTER_KEY_EVENTS, foreground window gate)
        │  SF2: R3/R1→forward, L3/L1→mirror；电精2: R1/L1/R2/L2/R3/L3 各绑定默认宏
        ▼
MacroRuntime
  ├─ RetroArchGameResolver → UDP GET_STATUS (port 55355)
  ├─ MacroProfiles.find(game) → profile.actionFor(trigger)
  ├─ RetroArchKeyboard.resolveKeyMap(requiredButtons(action))
  ├─ MacroScheduler.compile(action.steps, profile.fps, action.mirrorHorizontal)
  └─ Shizuku UserService.execute(offsets, actions, keys, source, deviceId)
        │
        ▼
TimelineExecutor (absolute offsets; cancel-aware; finally releaseAll)
        │  InputManagerGlobal.injectInputEvent
        ▼
RetroArch → FBNeo/SF2 或 MAME 2003-Plus/《电精2》
```

## 仓库结构

| 路径 | 说明 |
|---|---|
| `core/` | 纯 Kotlin/JVM：UDP 状态解析、RetroArch 键盘配置解析、宏调度、`MacroProfile/Action/Trigger`、SF2 与电精2 profile、JUnit 测试 |
| `app/` | Android 应用：AccessibilityService、Shizuku Manager/AIDL UserService、时间表执行器、简单状态 UI |
| `docs/` | 开发日志、电精2 侦察记录与验证截图 |
| `gradle/`、`gradlew`、`gradlew.bat` | Gradle Wrapper |

本地研究用的设备探针脚本、模拟器镜像、核心二进制、ROM 和 274MB 的验证截图没有纳入公开仓库。

## 构建

要求：

- JDK 17
- Android SDK Platform 35（`compileSdk = 35`，`minSdk = 30`）
- Gradle 8.10.2（仓库已带 `gradlew`）
- 依赖来自 Google Maven / Maven Central：Android Gradle Plugin 8.6.0、Kotlin 1.9.25、Shizuku API/Provider 13.1.5

```bash
./gradlew :core:test :app:assembleDebug
# Windows: gradlew.bat :core:test :app:assembleDebug
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`（`0.3.0`，versionCode 19）。使用仓库中的 debug keystore，**不要用于发布签名**。`:app:assembleRelease` 可构建未签名 release APK；正式发布签名尚未配置。

## 运行前提

- Android 设备（开发中在 OnePlus 8T / Android 14 上验证）
- 已安装并运行的 [Shizuku](https://shizuku.rikka.app/)，授予 RetroMacro 权限并在 App 内绑定 UserService
- RetroArch（开发中使用 1.22.2）安装 FBNeo 与 MAME 2003-Plus 核心，并启用 Network Command Interface：
  `network_cmd_enable = "true"`（UDP 55355）
- 在系统设置里启用 RetroMacro 的无障碍服务（`MacroAccessibilityService`）
- 在 RetroArch 中加载《街头霸王2》（`sf2.zip`，FBNeo）或《电精2》（`grdians.zip`，MAME 2003-Plus），并保证通过上述 UDP 查询返回 PLAYING
- 键盘映射读取自 RetroArch 的 `retroarch.cfg`（例如 `/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg`）；如果直接读取被 scoped storage 拒绝，会回退到 Shizuku UserService 读取

## 触发键

| 手柄 | 正向 `mirror=false` | 反向 `mirror=true` |
|---|---|---|
| 有 R3/L3 的手柄 | R3 | L3 |
| GameSir X5 Lite（无摇杆按压） | RB（R1） | LB（L1） |

上表是 SF2 的分工。**电精2 m1g 默认快捷宏**（全部 8 名可选角色共享输入）：

| 键 | 默认宏 | 输入 | 说明 |
|---|---|---|---|
| RB (R1) | 攻击×4 | 攻击×4 | 已验证 03 HITS/0000300（m1f 物理 RB） |
| LB (L1) | 通用必杀1 | 按住攻击 + ←→ | 已验证：`universal_special_lr`，`grdSpecialLR_b.png` |
| RT (R2) | 通用必杀2 | 按住攻击 + ↓↑ | 已验证：`universal_special_du`，`grdSpecialDU_b.png` |
| LT (L2) | 保险 | 攻击 + 跳（游戏 A+B） | 已验证：`guard_attack_ab`，`grdGuardAB_a.png` |
| R3 | 大保险 | 攻击 + C（游戏 A+C） | 仅可按压摇杆手柄；已定义未单独验证 |
| L3 | 前冲 | →→ | 仅可按压摇杆手柄；已定义未单独验证 |

GameSir X5 Lite 的四个肩键（LB/RB/LT/RT）现在都是宏触发；本应用仅在 RetroArch 前台时在 `onKeyEvent` 中对它们返回 `true` **消费**，只让宏使用。代价是 RA 原先的 **LT 慢动作 / RT 快进** 热键被让给宏，A/B/X/Y 面键、十字键和 Start/Select 不受影响。R3/L3 仍返回 `false` 透传（X5 Lite 没有可按压摇杆）。

> 注意：在 SF2 里占用 LB/RB 会挤压本就不够用的六键操作，这个方案只作为 M1 验证。对电精2，MAME 驱动只定义 Button1–3（RetroPad B/A/Y → z/x/a），LB/RB 对应 Button5/6 属空闲（LT/RT 原属 RA 热键，现被消费作宏触发），因此 **四肩键触发不占 A/B/C 核心操作键**。电精2 的 LB/RB 已用实体 GameSir X5 Lite 复测；m1g 新默认宏由调试广播触发验证。

## 电精2 实测键位

| 游戏动作 | MAME | RetroPad | 默认键盘 |
|---|---|---|---|
| Attack 攻击 | P1 Button1 | B | **z** |
| Jump 跳跃 | P1 Button2 | A | **x** |
| Shot/能量 | P1 Button3 | Y | **a** |
| 未使用 | Button4 / 5 / 6 | X / L / R | **s** / LB / RB |

## 已知限制

- profile 目前是内置 Kotlin 数据（`MacroProfiles.all` 里的 `Sf2Hadoken` / `GrdiansCombo`），没有外部 profile 编辑/导入 UI；`MacroScheduler` 是单段绝对偏移时间表。
- 每个宏仍为单次单段；忙碌时最多保留一个最新触发，等待超过 1 秒过期。`early_cancel`/`loop` 未实现。游戏动画恢复时间尚未校准，队列不保证连续出招成功。
- 电精2 默认宏已测：攻击×4、通用必杀1、通用必杀2、保险 A+B；大保险 A+C 与前冲只定义未单独验证；方向宏（后撤/移位跳）已写进 profile 但没有触发绑定、未真机验证。
- 方向 relay 只在 `retroArchForeground` 时生效，Android 14+ 才能接收相应 MotionEvent 回调。m1i 在进入 RetroArch/连接 UserService 时读取 `input_player1_{up,down,left,right}` 键盘绑定；运行中修改后需切出再切回。当前仍读取固定 aarch64 主配置，不处理核心/游戏覆盖配置。
- GameSir 的 HAT/左摇杆不再由 RA 直接读（RA 1.22.2 上实际没生效）；relay 同时处理 HAT 与左摇杆轴（deadzone 0.5，Y 负=上）。A/B/X/Y 面键仍走 RA autoconfig。
- 只在 Android 14 + OnePlus 8T + RetroArch 1.22.2 上实测（SF2=FBNeo；电精2=MAME 2003-Plus）；电精2 的 LB/RB 已用实体 GameSir X5 Lite（id=26）复测。不同厂商的悬浮窗/游戏助手可能影响前台 gate。
- 实体手柄复测中每个“按一下”窗口日志出现约 3 次 R1/L1 trigger（间隔约 0.8–1.7s），用户称只按一次；尚未确认是手动多次还是手柄 turbo/重复上报，后续需排查。重叠触发由 busy 保护忽略（`R1 ignored: macro already running`），未造成破坏。
- 当前没有预编译 APK release，也没有正式签名流程。
- 宏属于自动化输入，不适合在线对战/竞技场景使用；请只在单机或允许的使用范围内使用。

## 下一步

下一轮 0.3.0 的具体范围、优先级和验收条件见 [开发路线图](docs/ROADMAP.md)。

1. 实体十字键与左摇杆的四方向已于 m1i 复测；继续验证长按方向时触发宏、切出 RA、拔线与斜向冲突等组合场景。
2. 为 R3/L3 的大保险、前冲以及未绑定的方向宏做真机验证；再补每个角色专属超必杀。
3. 把内置 profile 外置成可导入的 JSON/文件配置与 UI，并增加更安全的时序校验。
4. 之后再考虑更多游戏模板、release 构建与签名。

## 许可

[MIT](LICENSE)。RetroArch、Shizuku、街头霸王及其他游戏/核心/商标归其各自权利人所有；本仓库不包含任何 ROM 或核心二进制。
