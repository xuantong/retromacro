# RetroMacro

Android 复古街机按键宏原型：通过 **AccessibilityService** 捕获手柄触发键，读取 RetroArch 的 UDP 状态与键盘配置，再经由 **Shizuku UserService** 注入带绝对时码的键盘事件。

> 当前是 **M1 验证原型（v0.2.0-m1f）**：内置《街头霸王2》与《电精2》（Guardians / Denjin Makai II，`grdians.zip`）两个数据驱动 profile。profile 目前仍写在 Kotlin 代码中，还没有外部配置文件导入/编辑 UI，也不是通用脚本平台。

![SF2 正向波动拳](docs/images/sf2-forward.png)
![SF2 反向波动拳](docs/images/sf2-mirror.png)
![《电精2》Attack×4 连段](docs/images/grdians-combo.png)

## 特性

- **只对正确的前台游戏生效**：RetroArch 前台、`GET_STATUS` 返回 PLAYING、游戏 profile 匹配三者缺一不可。
- **配置驱动的 profile**：`MacroProfile` 含多个 `MacroAction` 与 `triggerBindings`；按 UDP `GET_STATUS` 的 core/rom 选游戏，再按物理触发选 action。已有 `fbneo:sf2` 与 `mame:grdians`。
- **不写死键位**：从 RetroArch 的实际 `input_player1_*` 配置解析每个 action 所需的 RetroPad 键（SF2 用 `DOWN/LEFT/RIGHT/Y`；电精2 只用 `B`）；缺失或 `nul` 会拒绝触发。
- **绝对偏移时间表**：一整个宏作为一次 Binder 调用交给 `UserService`，按微秒偏移注入键盘事件。
- **可取消、可释放**：离开游戏、服务中断、输入设备移除都会触发取消；`TimelineExecutor.finally` 释放所有按下的键，避免卡键。
- **可配置的物理触发键**：支持 R3/L3/R1/L1；GameSir X5 Lite 没有可下压摇杆，所以增加了 R1/L1（LB/RB）兼容触发，并消费这两个键以免 RetroArch 同时触发游戏动作。对《电精2》，LB/RB 对应 MAME 未使用的 Button5/6，不占 A/B/C 核心操作。
- **极小的权限面**：AccessibilityService 只处理 window-state（判断前台包名）和 gamepad 按键；不读取屏幕内容。

## 已验证

- **28 个 JVM 单元测试通过**（`./gradlew :core:test`）：含 profile 匹配/trigger 绑定，以及电精2 `attack_combo` 时间线（0/200/400/600ms，仅 B→54）。
- **正向波动拳**：10 个全新 SF2 对局，8/10 在截图中直接抓到蓝色火球；日志 10/10 均有 `execute`。
- **反向波动拳**：满血 2P（Ryu vs 空闲 Ken）存档状态下循环 8 次，8/8 命中（FIRE 像素或 Ken 血条掉血）。
- **配置驱动重构后的 SF2 回归**：`trigger R3` → `profile=fbneo:sf2 action=hadoken mirror=false keyMap DOWN=20,RIGHT=22,Y=29`，抓到向右火球；`trigger L3` → `action=hadoken_mirror mirror=true keyMap DOWN=20,LEFT=21,Y=29`，在右侧朝左出招并击中 KEN。
- **真实手柄**：GameSir X5 Lite 的 RB（正向）/ LB（反向）通过真实 `onKeyEvent → MacroRuntime → Shizuku UserService` 执行成功。
- **零误触**：暂停、RetroArch 主菜单、活动内容不匹配、其他 ROM（`doubledr`）时只记录日志，不 execute。
- **真实拔线**触发 `input device removed → cancel macro`；时间表执行中的取消/释放由虚拟 uinput 手柄验证（`l3exit 170`）。
- **《电精2》可加载/真实键位**：MAME 2003-Plus 的 `grdians.zip` 正常运行；实测 **z=Attack、x=Jump、a=Shot/能量**。这是 MAME2003-Plus Classic Gamepad 映射（RetroPad B→Button1、A→Button2、Y→Button3）的结果，和 RetroArch 字面上的 A/B 不同。grdians 只使用 Button1–3；Button4（RetroPad X→s）及 Button5/6（RetroPad L/R→LB/RB）是空闲键。
- **《电精2》Attack×4 连段**：fps60、5 帧按/7 帧间隔（约 83/117ms）。直接序列探针同流程两次截图 SHA-256 完全一致（**03 HITS / 70**）；新的 `MacroRuntime → Shizuku UserService` 执行得到 **04 HITS OVER / NEW RECORD，0000190**（`grdRuntimeCombo2.png`）。虚拟 uinput 手柄 **L1（LB）** 经真实 `MacroAccessibilityService → MacroRuntime → profile → UserService` 得到同样的 **04 HITS / 0000190**。
- **实体 GameSir X5 Lite 复测《电精2》**：设备 `GameSir-X5 Lite`（id=26）。物理 **RB（keyCode=103）** → `trigger R1 ...` → `execute profile=mame:grdians action=attack_combo ... events=8 keyMap=B=54`（690/693/697ms）；`grdPhysRB_single_c.png` 拍到 **03 HITS OVER / NEW RECORD / 0000300**。物理 **LB（keyCode=102）** 同样成功（691/691/698ms）；`grdPhysLB_single_b.png` 拍到 **04 HITS OVER / NEW RECORD / 0001410**。RB/LB 仍被消费，不占核心 A/B/C。

详细过程、日志摘录与失败分析见 [docs/DEVELOPMENT_LOG.md](docs/DEVELOPMENT_LOG.md)；《电精2》侦察/键位/连段证据见 [docs/GRDIANS_RECON.md](docs/GRDIANS_RECON.md)。

![实体 GameSir RB 触发《电精2》03 HITS](docs/images/grdians-physical-rb.png)
![实体 GameSir LB 触发《电精2》04 HITS](docs/images/grdians-physical-lb.png)

## 工作原理

```
Gamepad key event
        │
        ▼
MacroAccessibilityService  (FLAG_REQUEST_FILTER_KEY_EVENTS, foreground window gate)
        │  SF2: R3/R1→forward, L3/L1→mirror；电精2: 任意 trigger→attack_combo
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

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`（`0.2.0-m1f`，versionCode 6）。当前只有 debug 构建，使用仓库中的 debug keystore，**不要用于发布签名**。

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

上述 R3/L3/R1/L1 的分工适用于 SF2。电精2 profile 把 R3/L3/R1/L1 四个 trigger 都绑定到 `attack_combo`。

GameSir X5 Lite 的 LB/RB 会被 RetroArch 的自动配置映射成游戏动作；本应用在 `onKeyEvent` 中对它们返回 `true` **消费**，只让宏使用。R3/L3 和其他键仍返回 `false` 透传。

> 注意：在 SF2 里占用 LB/RB 会挤压本就不够用的六键操作，这个方案只作为 M1 验证。对电精2，MAME 驱动只定义 Button1–3（RetroPad B/A/Y → z/x/a），LB/RB 对应 Button5/6 属空闲，因此 **LB/RB 触发不占核心操作键**（A/B/C 仍可用）。电精2 的 LB/RB 已用实体 GameSir X5 Lite 复测（RB 03 HITS / LB 04 HITS），此前也用虚拟 uinput 手柄验证；实体 GameSir 的 SF2 触发已在 M1 验证。

## 电精2 实测键位

| 游戏动作 | MAME | RetroPad | 默认键盘 |
|---|---|---|---|
| Attack 攻击 | P1 Button1 | B | **z** |
| Jump 跳跃 | P1 Button2 | A | **x** |
| Shot/能量 | P1 Button3 | Y | **a** |
| 未使用 | Button4 / 5 / 6 | X / L / R | **s** / LB / RB |

## 已知限制

- profile 目前是内置 Kotlin 数据（`MacroProfiles.all` 里的 `Sf2Hadoken` / `GrdiansCombo`），没有外部 profile 编辑/导入 UI；`MacroScheduler` 是单段绝对偏移时间表。
- 仅支持一次触发、单段执行；计划中的 `early_cancel`/`loop` 未实现。
- 电精2 目前只实测了 Zeldia 的原地 Attack×4；方向+Attack、前冲、移位跳、A+B/A+C 保险等尚未验证。
- 只在 Android 14 + OnePlus 8T + RetroArch 1.22.2 上实测（SF2=FBNeo；电精2=MAME 2003-Plus）；电精2 的 LB/RB 已用实体 GameSir X5 Lite（id=26）复测。不同厂商的悬浮窗/游戏助手可能影响前台 gate。
- 实体手柄复测中每个“按一下”窗口日志出现约 3 次 R1/L1 trigger（间隔约 0.8–1.7s），用户称只按一次；尚未确认是手动多次还是手柄 turbo/重复上报，后续需排查。重叠触发由 busy 保护忽略（`R1 ignored: macro already running`），未造成破坏。
- 当前没有预编译 APK release，也没有正式签名流程。
- 宏属于自动化输入，不适合在线对战/竞技场景使用；请只在单机或允许的使用范围内使用。

## 下一步

1. 给《电精2》补更多实战动作（→+Attack、前冲、移位跳、A+B/A+C 等）并逐帧验证。
2. 把内置 profile 外置成可导入的 JSON/文件配置与 UI，并增加更安全的时序校验。
3. 排查实体 GameSir X5 Lite 复测时一次按压出现多次 trigger 的原因。
4. 之后再考虑更多游戏模板、release 构建与签名。

## 许可

[MIT](LICENSE)。RetroArch、Shizuku、街头霸王及其他游戏/核心/商标归其各自权利人所有；本仓库不包含任何 ROM 或核心二进制。
