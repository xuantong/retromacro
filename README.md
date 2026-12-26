# RetroMacro

Android 复古街机按键宏原型：通过 **AccessibilityService** 捕获手柄触发键，读取 RetroArch 的 UDP 状态与键盘配置，再经由 **Shizuku UserService** 注入带绝对时码的键盘事件。

> 当前是 **M0.5 / M1 验证原型**，只硬编码了《街头霸王2》的一个波动拳 profile。它不是通用脚本平台，也不是已经完成所有游戏适配的产品。下一个候选目标：《电精2》（Guardians / Denjin Makai II，`grdians.zip`）。

![SF2 正向波动拳](docs/images/sf2-forward.png)
![SF2 反向波动拳](docs/images/sf2-mirror.png)

## 特性

- **只对正确的前台游戏生效**：RetroArch 前台、`GET_STATUS` 返回 PLAYING、游戏 profile 匹配三者缺一不可。
- **不写死键位**：从 RetroArch 的实际 `input_player1_*` 配置解析 `DOWN/LEFT/RIGHT/Y` 的键盘映射。
- **绝对偏移时间表**：一整个宏作为一次 Binder 调用交给 `UserService`，按微秒偏移注入键盘事件。
- **可取消、可释放**：离开游戏、服务中断、输入设备移除都会触发取消；`TimelineExecutor.finally` 释放所有按下的键，避免卡键。
- **可配置的物理触发键**：支持 R3/L3；GameSir X5 Lite 没有可下压摇杆，所以增加了 R1/L1（LB/RB）兼容触发，并消费这两个键以免 RetroArch 同时触发游戏动作。
- **极小的权限面**：AccessibilityService 只处理 window-state（判断前台包名）和 gamepad 按键；不读取屏幕内容。

## 已验证（M0.5 / M1 期间）

- 21 个 JVM 单元测试通过：`./gradlew :core:test`
- **正向波动拳**：10 个全新 SF2 对局，8/10 在截图中直接抓到蓝色火球；日志 10/10 均有 `execute`。
- **反向波动拳**：满血 2P（Ryu vs 空闲 Ken）存档状态下循环 8 次，8/8 命中（FIRE 像素或 Ken 血条掉血）。
- **真实手柄**：GameSir X5 Lite 的 RB（正向）/ LB（反向）通过真实 `onKeyEvent → MacroRuntime → Shizuku UserService` 执行成功。
- **零误触**：暂停、RetroArch 主菜单、活动内容不匹配、其他 ROM（`doubledr`）时只记录日志，不 execute。
- **真实拔线**触发 `input device removed → cancel macro`；时间表执行中的取消/释放由虚拟 uinput 手柄验证（`l3exit 170`）。

详细过程、日志摘录与失败分析见 [docs/DEVELOPMENT_LOG.md](docs/DEVELOPMENT_LOG.md)。

## 工作原理

```
Gamepad key event
        │
        ▼
MacroAccessibilityService  (FLAG_REQUEST_FILTER_KEY_EVENTS, foreground window gate)
        │  R3/R1 = forward, L3/L1 = mirror
        ▼
MacroRuntime
  ├─ RetroArchGameResolver → UDP GET_STATUS (port 55355)
  ├─ Sf2Hadoken.profile.matches(game)
  ├─ RetroArchKeyboard.resolveKeyMap(retroarch.cfg)
  └─ Shizuku UserService.execute(offsets, actions, keys, source, deviceId)
        │
        ▼
TimelineExecutor (absolute offsets; cancel-aware; finally releaseAll)
        │  InputManagerGlobal.injectInputEvent
        ▼
RetroArch → FBNeo → SF2
```

## 仓库结构

| 路径 | 说明 |
|---|---|
| `core/` | 纯 Kotlin/JVM：UDP 状态解析、RetroArch 键盘配置解析、宏调度、SF2 profile 及 JUnit 测试 |
| `app/` | Android 应用：AccessibilityService、Shizuku Manager/AIDL UserService、时间表执行器、简单状态 UI |
| `docs/` | 开发日志与验证截图 |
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

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`（`0.2.0-m1e`，versionCode 5）。当前只有 debug 构建，使用仓库中的 debug keystore，**不要用于发布签名**。

## 运行前提

- Android 设备（开发中在 OnePlus 8T / Android 14 上验证）
- 已安装并运行的 [Shizuku](https://shizuku.rikka.app/)，授予 RetroMacro 权限并在 App 内绑定 UserService
- RetroArch（开发中使用 1.22.2）安装 FBNeo 核心，并启用 Network Command Interface：
  `network_cmd_enable = "true"`（UDP 55355）
- 在系统设置里启用 RetroMacro 的无障碍服务（`MacroAccessibilityService`）
- 在 RetroArch 中加载《街头霸王2》（`sf2.zip`），并保证通过上述 UDP 查询返回 PLAYING
- 键盘映射读取自 RetroArch 的 `retroarch.cfg`（例如 `/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg`）；如果直接读取被 scoped storage 拒绝，会回退到 Shizuku UserService 读取

## 触发键

| 手柄 | 正向 `mirror=false` | 反向 `mirror=true` |
|---|---|---|
| 有 R3/L3 的手柄 | R3 | L3 |
| GameSir X5 Lite（无摇杆按压） | RB（R1） | LB（L1） |

GameSir X5 Lite 的 LB/RB 会被 RetroArch 的自动配置映射成游戏动作；本应用在 `onKeyEvent` 中对它们返回 `true` **消费**，只让宏使用。R3/L3 和其他键仍返回 `false` 透传。

> 注意：在 SF2 里占用 LB/RB 会挤压本就不够用的六键操作。这个方案只适合作为 M1 验证；后续会优先适配按键更少的横版清关游戏（当前选定《电精2》），并重新设计不占核心操作的触发方式。

## 已知限制

- `Sf2Hadoken.profile` 与 `MacroScheduler` 是为 SF2 波动拳硬编码的；没有通用 profile UI / 配置导入。
- 仅支持一次触发、单段执行；计划中的 `early_cancel`/`loop` 未实现。
- 只在 Android 14 + OnePlus 8T + RetroArch 1.22.2 + FBNeo 上实测；不同厂商的悬浮窗/游戏助手可能影响前台 gate。
- 当前没有预编译 APK release，也没有正式签名流程。
- 宏属于自动化输入，不适合在线对战/竞技场景使用；请只在单机或允许的使用范围内使用。

## 下一步

1. 迁移到 **《电精2》（Guardians / Denjin Makai II）**：先验证 MAME 2003-Plus 的 `grdians.zip` 加载与真实键位。
2. 做成配置驱动的 profile（按键/时序/游戏匹配），而不是只写死 SF2。
3. 为按键少的横版清关游戏设计不占用核心操作键的触发方式。
4. 之后再考虑 UI、更多游戏模板和发布构建。

## 许可

[MIT](LICENSE)。RetroArch、Shizuku、街头霸王及其他游戏/核心/商标归其各自权利人所有；本仓库不包含任何 ROM 或核心二进制。
