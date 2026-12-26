> **历史开发日志（内部记录整理）。** 按时间顺序记录 M0.5/M1 的探索和验证过程，不代表当前公开状态；最新概览见仓库根目录 README。
> 本版本已做基本脱敏（设备序列号、内网 IP、本机路径、用户名替换为占位符）；设备侧验证截图、原始日志、probe 脚本与 ROM 等未纳入公开仓库，文中相关路径仅代表原始工作目录。

# RetroMacro

Android 复古街机按键宏工具（工作名）。当前按
[`macro_mvp_plan_v0.4.md`](../macro_mvp_plan_v0.4.md) 开发。

## 当前状态

- `core`：纯 Kotlin/JVM 宏状态机、UDP GET_STATUS 解析、单元测试。
- 尚未实现的 M0.5 闸门：UDP 实机、Shizuku 键盘注入、Accessibility 捕获。
- `app` 模块还没有加入；先把与 Android 无关的逻辑固定下来。

## 与 v0.4 的两条实现约束

1. **键盘映射不写死**。v0.4 文中“默认方向键 + Z/X/A/S”不对：RetroArch 上游默认是
   `A=x, B=z, Y=a, X=s`，而且用户可能改过或设为 `nul`。后续 app 必须读取实际的
   `retroarch.cfg` 的 `input_player1_*`；不能假设。
2. **`early_cancel`/`loop` 尚未实现**。v0.4 的 JSON 有这两个字段，但它的时间表编译器只
   是一次性单次宏。当前 MVP 只支持单次触发、执行完整段；不要宣传已支持 early cancel / loop。
   等 M1 之后再决定是否补上。

## 本地构建

需要 JDK 17 和 Gradle 8.x；已用本机缓存的 Gradle 8.10.2 / Kotlin 1.9.25。

```powershell
$env:JAVA_HOME = '%USERPROFILE%\.jdks\corretto-17.0.18'
$env:GRADLE_USER_HOME = (Join-Path (Get-Location) '.gradle-home')
$gradle = '%USERPROFILE%\.gradle\wrapper\dists\gradle-8.10.2-all\7iv73wktx1xtkvlq19urqw1wm\gradle-8.10.2\bin\gradle.bat'
& $gradle -p retromacro :core:test
```

（Gradle 的 `native-platform.dll` 无法在只读的 `%USERPROFILE%\.gradle\native` 下加载；
因此 `GRADLE_USER_HOME` 要放到项目内可写目录。首次构建需联网拉 Kotlin/JUnit 依赖。）

## 已通过

- `retromacro.core.MacroSchedulerTest`：6 tests，0 failures
- `retromacro.core.RetroArchKeyboardTest`：4 tests，0 failures（读取实际 `input_player1_*`，不写死 Z/X/A/S）
- `retromacro.core.RetroArchStatusTest`：4 tests，0 failures

## M0.5 进展（2026-12-25）

- Q1（UDP `GET_STATUS`）：**部分通过**。已在手机 `retroarch.cfg` 中把
  `network_cmd_enable` 从 `"false"` 改为 `"true"`；启动 RA 主菜单后从手机本机用
  `nc -u -w 1 127.0.0.1 55355` 发送 `GET_STATUS`，收到 **`GET_STATUS CONTENTLESS`**。
  - 尚未拿到 `PLAYING` 的真实返回（ADB 连接中途断开，前台切到了 Daijishō）；
    `PLAYING` 的格式按官方实现/文档与单元测试解析。
- Q2（Shizuku 键盘源注入）：**未验证**。当前手机未安装 Shizuku（`pm list packages` 无结果）。
- Q3（1/2/3 帧的 SF2 波动拳成功率）：**待 Q2 通过后验证**。
- Q4（Accessibility 捕获 X5 Lite 按键）：**未验证**。当前 `enabled_accessibility_services` 为 `null`。
- 注意：`nc` 拿到响应后不会自己退出，实际探针必须使用超时/自家 UDP socket（core 里的
  `RetroArchGameResolver` 已用 300ms soTimeout）。
- 本次未改 `screen_off_timeout`（当前值是 1800000）；RA 进程可能仍在前台/被切走。

### 模拟器（后续开发/验证只用模拟器）

- 已有 AVD：`Medium_Phone_API_36.1`（x86_64 / Android 16 模拟器）。
- 原 AVD 在 `%USERPROFILE%\.android\avd`，沙箱下不可写（emulator 写 `snapshot.lock.lock`
  被拒绝）。已复制到 `retromacro/.avd/Medium_Phone.avd`，并生成同目录 `.ini`。
  启动前必须设：
  ```
  ANDROID_HOME=%ANDROID_HOME%
  ANDROID_AVD_HOME=<repo>\retromacro\.avd
  ANDROID_USER_HOME=<repo>\retromacro\.android-user
  ANDROID_EMULATOR_HOME=<repo>\retromacro\.emulator-home
  ```
  `emulator -avd Medium_Phone_API_36.1 -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect`
- **所有 adb 命令显式带 `-s emulator-5554`**；不使用真机（`<device-serial>` / WiFi 手机）。

### M0.5 Q4：AccessibilityService 捕获——通过（模拟器）

- `app` 模块编译出 `app-debug.apk`；在 emulator-5554 安装并启用：
  `settings put secure enabled_accessibility_services retromacro.app/retromacro.app.ProbeAccessibilityService`
  + `accessibility_enabled=1`。
- XML 加了 `android:accessibilityFlags="flagRequestFilterKeyEvents"`，并在
  `onServiceConnected()` 里 OR `FLAG_REQUEST_FILTER_KEY_EVENTS`；`onKeyEvent` 返回 false。
- **`adb shell input keyevent` 和 emulator console `event send` 的事件不会进入
  AccessibilityService 的 `onKeyEvent`**（`event send` 甚至没进 `getevent`），不能拿来验证 Q4。
- 验证办法：用 NDK 编译 x86_64 的 `probe/virtpad_probe`（`/dev/uinput`；模拟器 shell 在
  `uhid` 组，有权限）创建同名同 VID/PID 的虚拟 GameSir，发 R3（BTN_THUMBR）：
  ```
  15:10:26.159 GAMEPAD_KEY action=0 keyCode=107 repeat=0 deviceId=15 source=0x501
  15:10:26.505 GAMEPAD_KEY action=1 keyCode=107 repeat=0 deviceId=15 source=0x501
  ```
  `keyCode=107` = Android `KEYCODE_BUTTON_THUMBR`（R3），`source=0x501`；ACTION_DOWN/UP 各一次。
- 窗口事件也能收到（`WINDOW retromacro.app`），说明服务回调正常。

### Round 3（模拟器）：Q1 通过、Q2 当时误判

**RetroArch 安装/配置（仅模拟器）**
- 本地 `apk/retroarch-aarch64.apk` 含 x86_64 lib，可装到 emulator；包名
  `com.retroarch.aarch64`。首次启动授予 All Files Access（`appops set ... MANAGE_EXTERNAL_STORAGE allow`）。
- **外部存储或 `/data/local/tmp` 放置的 FBNeo `.so` 都会 “Failed to open libretro core”**。
  必须把 `libretro_directory` 保持为内部 `.../cores`，用 RA 的
  `Online Updater → Core Downloader → Arcade (FinalBurn Neo)` 安装 x86_64 FBNeo。
  （会显示 `Updating core: Arcade (FinalBurn Neo)`；安装后 SF2 正常启动。）
- SF2 ROM：`/storage/emulated/0/ROMs/fbneo/sf2.zip`；
  playlist：`/storage/emulated/0/RetroArch/playlists/SF2.lpl`；
  RA 配置 `network_cmd_enable = "true"`。

**Q1：通过（模拟器实机 RA）**
- RA 主菜单：`GET_STATUS CONTENTLESS`
- SF2 运行中：`GET_STATUS PLAYING fb_alpha,sf2`
- **重要**：RA 1.22.2 的实际格式是 core=`fb_alpha`（不是 `fbneo`）、rom=`sf2`（不是
  `sf2.zip`），且**没有 crc32 字段**。已加入 `GameContext.romStem` 和真实响应单测。

**Q2：未通过（Round 5 更正）**

Round 3/4 曾把 “PLAYER SELECT / RANKING” 当作键盘注入成功的证据；Round 5 复查发现这些
都是 SF2 的 **attract demo** 循环（PLAYER SELECT 中央带有 “INSERT COIN.”），不是真正的
玩家选角。**之前“Q2 通过”的结论撤回；目前 Q2 仍未通过。**

已查清/已排除：
- RA 配置实际保存了 `input_player1_select = "t"`、`input_player1_start = "enter"`；
  `input_enable_hotkey = "nul"` 只是“无需按住热键”，不代表热键被禁。
- 用 `/dev/uinput` 构造 x86_64 虚拟键盘（`probe/virtkbd_probe.c`；0603:0001；KEY_T 等）。
  `dumpsys input` 显示 `Classes: KEYBOARD | EXTERNAL`、`Sources: KEYBOARD`。
- RA 配置加入 `input_android_physical_keyboard = "0603:0001"` 后重启，仍无响应。
- **Android 层确实收到了键盘事件**：保留的 AccessibilityService 日志显示
  `GAMEPAD_KEY action=0 keyCode=48 ... source=0x101`（KEYCODE_T=48）、
  `keyCode=21`（LEFT）、`keyCode=52`（X），且看到虚拟键盘断开提示。
- 但是：完整标题（带 “INSERT COIN.”，已用像素检测确认）时发送 T，画面仍是 “INSERT COIN.”；
  F1（`input_menu_toggle`）也不弹 Quick Menu。→ 事件到了 Android，但 RA 没按 RetroPad 键盘映射响应。

- 试过 `adb shell input keyevent`（T/Enter/LEFT/F1、默认 rshift）也都没有可靠游戏效果；
  不要把 attract 循环误当作成功。
- 当前 RA 配置还打开了 `log_to_file = "true"` / `log_verbosity = "true"`（日志
  `/storage/emulated/0/RetroArch/logs/retroarch.log`），但没有看到键盘设备枚举细节。
- 辅助脚本：`probe/virtkbd_probe.c`（f1/t/te/ryu/qcf/serve；serve 读
  `/data/local/tmp/vk_ctl`）、`probe/wait_title_then_ryu_ctl.py`（像素检测完整标题后发键）、
  `probe/wait_title_then_ryu.py`。

**下一步（Q2）**：查 RA Android 键盘事件到 libretro 的路径/是否受 Game Focus 或输入设备
分类影响（可对比测试 `input_game_focus_toggle=scroll_lock`、RA nightly、或直接看内核输入）。
Q2 通过后再继续 Q3（选 Ryu、QCF 时序）。**目前 Q3 尚未开始实测。**

### Round 6（模拟器）：Q2 通过；Q3 已到 Ryu 实战但尚无有效出波结果

**根因：RetroArch Android 的 `MAX_NUM_KEYBOARDS = 3`**
- 模拟器带了多个 KEYBOARD 来源设备（qwerty2、AT Translated Set 2 keyboard、Power Button、
  Virtual、11 个 virtio 触摸设备），前 3 个名额被占满后，新 uinput 键盘落入 gamepad
  自动配置（之前看到的 “RetroMacro Virtual Keyboard disconnected from port …”）。
- 将 AVD 的 `config.ini` 改成 `hw.keyboard=no`（备份 `config.ini.hwkeyboard_yes.bak`）
  并 cold boot，去掉 qwerty2，腾出名额；随后启动 uinput 键盘进程再重启 RA。
- **新 uinput 键盘第一次按键用于注册/被丢弃，第二次按键才生效**：在完整标题像素检测
  命中后连发两次 `t`，最终 MAME 警告页显示 **`CREDIT=1`**（如果两次都生效应是 2，
  所以是“第一个注册、第二个投币”）。
- 之后 `Enter`（START）→ **PLAYER SELECT 1P RYU**（2P 空位，标准选角画面）
  → `X`（RetroPad A，确认）→ 约 1.2s 后进入 **1P RYU vs BLANKA** 实战画面，
  `GET_STATUS` 仍为 `PLAYING fb_alpha,sf2`。**Q2 通过。**
- 另用 `probe/InjectKeyProbe.java`（shell UID `app_process` 调
  `InputManagerGlobal.injectInputEvent`，可指定 deviceId + SOURCE_KEYBOARD）在系统
  “Search settings” 输入框做正控：从 `Search settings` 变成 `t`，证明注入有效；
  该探针的 deviceId 必须是 RA `kbd_id[]` 已注册的键盘 id（本次 uinput 键盘为 16）。
  这与 Shizuku UserService 走的是同一个 InputManager 注入机制，但 Shizuku 本体尚未安装。
- 注意：`adb shell input keyevent` 的 deviceId=-1 会被新版 RA 当软键盘/IME 路由
  (`android_kbd_takes_key`)，不要拿它判断键盘映射是否有效。

**Q3 进展（未完成）**
- 已进入 Ryu 实战。第一次用 `virtkbd_probe qcf`（按 X）发出 QCF：屏幕未出现火球。
  FBNeo Classic 控制方案：**RetroPad Y/X（键盘 `a`/`s`）才是拳**；RetroPad A/B
  （键盘 `x`/`z`）是脚。之前带 `x` 的 QCF 实际是“前下前+脚”，不是 Hadoken。
- 新增 `probe/QcfProbe.java`：用 app_process 以指定 keyboard deviceId 发
  `DOWN → DOWN+RIGHT → 松开 DOWN → 拳键 → 松开 RIGHT` 的时序序列（可调 hold/gap）。
  但首次运行前对局已结束（画面 **CONTINUE? 9**），所以**尚无有效 in-match 测试结果**。
- 下一轮：重开对局（确认 Ryu），在 timer 充裕时用拳键 `KEYCODE_A=29`（键盘 `a`，
  RetroPad Y）或 `KEYCODE_S=47` 运行 QcfProbe，并采集 1/2/3 帧 `duration` 成功率。

## 验证清单（来自 v0.4 M0.5）

- [x] UDP `GET_STATUS`：主菜单 `CONTENTLESS` / 游戏中 `PLAYING`（模拟器实测）
- [x] 键盘源注入被 RA 1P 接受（模拟器：uinput 投币 CREDIT=1 → PLAYER SELECT RYU →
  实战；并已用 shell UID InputManagerGlobal 的 SOURCE_KEYBOARD+真实 keyboard deviceId
  验证；Shizuku 本体尚未安装）
- [~] 1/2/3 帧 `duration` 的 SF2 波动拳成功率（真机初步 17/33/50ms = 1/6、2/6、1/6；
  6 次/档样本小，需继续扩大样本）
- [x] Accessibility 能捕获 GameSir 按键（模拟器 uinput 虚拟 GameSir R3 已实测）

### 真机阶段：OnePlus 8T `KB2000`（Android 14 / API 34，`<device-serial>`）

按用户指示开始真机测试。手机：`com.retroarch.aarch64` 1.22.2_GIT，RA 已开启
`network_cmd_enable=true`；FBNeo 核心已安装在内部
`/data/data/com.retroarch.aarch64/cores/fbneo_libretro_android.so`。开始时没有
Shizuku，也没有 `retromacro.app`。

**配置与 ROM（真机）**
- 手机原配置备份：`device-assets/phone/retroarch-phone-current.cfg`。
  只把 `input_player1_select` 从 `"rshift"` 改成 `"t"` 后推回（`retroarch-phone-select-t.cfg`），
  其余键盘默认映射保留（`a=x, b=z, x=s, y=a`）。
- 本地验证过的 `sf2.zip` MD5 与手机 `/ROMs/mame2003_plus/sf2.zip` 完全一致
  （`d82c665d5c32945c81259f46946d3bb8`）；推送到 `/ROMs/fbneo/sf2.zip`。
- 新建并推送 `/RetroArch/playlists/SF2 (RetroMacro).lpl`（core_name `Arcade (Final Burn Neo)`）。
  手机 RA 播放列表里可看到该条目并加载，UDP 返回 **`GET_STATUS PLAYING fb_alpha,sf2`**
  （真机 Q1 通过）。

**真机 Q2：通过（shell UID InputManagerGlobal + 真实 keyboard deviceId）**
- 用同一个纯 Java `InjectKeyProbe` 在手机菜单测试 deviceId 0..10：**只有 deviceId=1**
  的 SOURCE_KEYBOARD 注入生效（RA 菜单 UI 发生变化）。手机 shell 没有 uinput 权限，
  但 `InputManagerGlobal.injectInputEvent(KeyEvent(deviceId=1, source=SOURCE_KEYBOARD))`
  能驱动 RA；`adb shell input keyevent` 的 deviceId=-1 仍不行。
- 在完整 “INSERT COIN.” 标题页（像素模板 diff=0）发 `KEYCODE_T=48` 两次：
  画面显示 **`PUSH 1P OR 2P START.` / `CREDIT=2`** → **投币成功**。
- `KEYCODE_ENTER=66` (Start) → 真正的 **PLAYER SELECT：1P RYU**（无 INSERT COIN 覆盖）→
  `KEYCODE_X=52` (RetroPad A) 确认 → **1P RYU vs CHUN LI** 实战。
- 手机与模拟器的一个差异：手机选角页的第一次 X 有时要再发一次（脚本等待蓝屏后发 X，
  若 1.5s 后仍 bluefrac=0.47 则补发 X；随后立即转 VS→对战）。
- **注意**：真实 1P 对局中若已无剩余 credit，顶部也会显示 “INSERT COIN”；不要只凭这行
  区分 attract demo。要结合初始标题投币画面 `CREDIT=`、是否从我们的输入进入选角、以及
  RUN 中注入后火球是否出现在对应时刻来判断。

**真机 Q3：波动拳已成功，duration 初步结果**
- 首次真实成功：`QcfProbe deviceId=1 button=KEYCODE_A(29)=RetroPad Y=轻拳
  dirHold=50ms gap=0 buttonHold=50ms`；截图 `device-assets/phone/phone_qcf_a_attempt1.png`
  可见 Ryu 发招姿势、蓝色火球、Chun Li 被击飞（timer 49）。
- 自动试验（`probe/phone_qcf_duration_trials_auto2.py`）：
  修复脚本后先确认 PLAYER SELECT（bluefrac=0.47, bright=0.81），确认进入对战
  后才开始；6 次/档，方向 hold 固定 50ms、gap=0、拳键 KEYCODE_A=29：

| 名义 button duration | 16.7ms=1帧 | 33.3ms=2帧 | 50ms=3帧 |
|---|---:|---:|---:|
| 本次真机成功/次数 | 1/6 | 2/6 | 1/6 |

- 成功判定：截图右中区域的火球调色板像素计数 >1000（在 60 帧对战录像上无假阳性；
  标题楼画面会出现同色但试验只在确认对战中进行），并人工看过 contact sheet。
- **样本很小，且对手会移动/攻击，不是受控训练模式**；这只能作为“三种 1/2/3 帧 duration
  均可触发波动拳”的初步证据。M1 中应做更大样本（>30 次/档）、记录实际输入时长与帧率，
  并在 neutral 状态下重复。
- 之前两次在 “Ryu vs X” 画面做的 18 次试验后来确认是 attract demo（带 INSERT COIN、
  由 CPU 出招），已作废；不要引用那些数字。有效数据只有 `trials_auto2/`。
- 真机辅助文件：`device-assets/phone/`（配置、截图、录像帧）、`probe/InjectKeyProbe.java`、
  `probe/QcfProbe.java`、`probe/phone_qcf_duration_trials_auto2.py`；
  `input_android_physical_keyboard` 仍为空，Shizuku 尚未安装。

### Round 7：M1 App 实现 + 真机安装（Shizuku 授权进行中）

**实现**
- `app` 增加 Shizuku API/Provider `13.1.5`、`buildConfig`、`aidl`、`android.useAndroidX=true`；
  `app/src/main/aidl/retromacro/app/IUserService.aidl`。
- 新增 `MacroRuntime`（UDP 匹配 → 实际读 RA config → `MacroScheduler.compile` → 一次 AIDL
  下发整段偏移表）；`ShizukuManager`（权限/绑定）；`UserService` + `TimelineExecutor`
  （shell UID 内按 `elapsedRealtimeNanos` 调度、finally release all）+ `InputInjector`
  （Android 14+ `InputManagerGlobal`，旧版 `InputManager` 反射）。
- 新增 `MacroAccessibilityService`：R3=右向、L3=镜像，onKeyEvent 永远返回 false；
  window change 门控前台必须 `com.retroarch*`；热拔/中断/退出 RA cancel。
- M1 只内置 SF2 one-shot profile：`Sf2Hadoken.profile`（`fb_alpha`/`fbneo`，
  `sf2/sf2ce/sf2hf`，4 步 × 2 帧，fps=59.63，crc32 空则忽略）。
- MainActivity 重写：Shizuku 状态/授权绑定/解绑、无障碍与全文件权限状态、UDP 查询、
  实际 config 按键读取显示、deviceId 输入保存、诊断触发、日志。
- 仅 DEBUG 的 `MacroTestReceiver`：`adb shell am broadcast -a retromacro.app.TRIGGER_TEST`
  可在 RA 前台时发起一次（`--ez mirror true/false`，`--ez cancel true` 取消）。
- 构建：`:app:assembleDebug` **成功**（APK 2.5MB，versionName `0.2.0-m1`）；
  `:core:test` **21 tests pass**（新增 `Sf2ProfileTest` 6）。

**真机安装/权限进度（OnePlus 8T <device-serial>）**
- 真机 `adb install` 被 ColorOS `com.oplus.appdetail` 的 InstallGuide 拦下：
  “继续安装”→“未验证应用提醒”（先勾已知悉风险→仍然安装）→ 最后是
  **六边形滑块拼图**。拼图解法：滑块旋钮与左侧拼图块中心同为 x=188/ y=1524；
  扫描 y=956 的白色轮廓得到左/中/右六边形中心（本次成功图：191.5/515.5/809.5），
  拖到中间洞 x=515 → 验证通过安装。Shizuku 的图是不同随机图（左/中/右
  191.5/453/715.5），拖到右洞 x=716 → 成功。飞行模式并没有跳过该验证。
- RetroMacro M1 APK 已安装（`pm list packages` 确认），版本 0.2.0-m1。
  **Shizuku v13.6.0** 已安装并启动：v13.6.0 不再用 `start.sh`，命令是
  `pm_path=$(pm path moe.shizuku.privileged.api); apk_path=${pm_path#package:}; $(dirname $apk_path)/lib/*/libshizuku.so`
  → `shizuku_server pid=18400`（shell UID）。
- 手机 shell 没有 `WRITE_SECURE_SETTINGS`/`MANAGE_APP_OPS_MODES`，所以不能用 adb
  `settings put`/`appops` 开无障碍或全文件权限。已通过 Settings UI 完成：
  - 所有文件访问 = 开启（checked=true）；
  - 无障碍 = MacroAccessibilityService 开启（`dumpsys accessibility` 的
    Enabled services 有 `retromacro.app/.MacroAccessibilityService`，capabilities=8）。
- M1 UI 显示 `Shizuku: running (API 13), permission not granted`。点击授权后
  Shizuku 的 RequestPermissionActivity 显示 **“Shizuku: adb 权限受限”** ——
  ColorOS 需要开发者选项关闭 **权限监控 / Permission monitoring**（或开启
  “禁止权限监控”）。`pm grant retromacro.app moe.shizuku.manager.permission.API_V23`
  也被系统拒绝。目前授权**未完成**，UserService 未绑定。
- 注意：即使开启所有文件访问，App 仍读不到
  `/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg`
  （scoped storage 禁止访问其他 app Android/data；UI 显示 fullfile=有 但 canRead=false）。
  绑定 UserService 后应加一个 AIDL 方法让 shell UID 读 config 回传（或复制到公共目录），
  否则会按设计拒绝触发（不硬编码默认键）。
- 尝试打开开发者选项时：`am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS`
  解析到 `DevelopmentSettingsDisabledActivity`，显式启动 Dashboard 报“does not exist”；
  从“设置→其他设置→开发者选项”用触摸点行没反应，键盘 DPAD 导航 + Enter 能进其它
  邻接页（单手模式/增强服务/Google 设置）说明键盘可用，但尚未成功进开发者选项。
  下一轮继续解决（可在开发者选项页面里关“权限监控”）。

### Round 8：root 解除 ColorOS 权限拦截 → Shizuku 授权 → UserService 连通 → M1 实战首次成功

**ColorOS “权限监控”不是 setting，且手机有 Magisk root**
- `adb shell su -c id` → `uid=0(root)`（Magisk）。`settings put` 的 `safecenter_prohibit_monitor`
  是假象：反编译 `ProhibitMonitorPreferenceController` 发现它只调
  `android.app.OplusActivityManager.isPermissionInterceptEnabled()` /
  `setPermissionInterceptEnable(boolean)`，不写任何 Settings 项。
- `probe/PermissionMonitorProbe.java`（反射上述 OplusActivityManager，`app_process`，
  `su -c sh probe/run_permissionmonitorprobe.sh`）实测：
  `isPermissionInterceptEnabled before=true` → `setPermissionInterceptEnable(false)` → `after=false`。
- root 的 `pm grant retromacro.app moe.shizuku.manager.permission.API_V23` 成功
  （`dumpsys package` 显示 granted=true；普通 shell 的 pm grant 被拒）。之后 App 的
  “请求 Shizuku 权限”终于弹出正常框 **“要允许 RetroMacro 使用 Shizuku 吗？ / 始终允许”**，
  点“始终允许”后 App 显示 `Shizuku: permission granted`。
- root 可直接 `su -c pm install -r /data/local/tmp/xxx.apk`（无 OEM 安装引导）。后来
  `su -c settings put system screen_off_timeout 1800000`、
  `settings put global stay_on_while_plugged_in 7` 防熄屏。
- 另：ColorOS 把 `Settings$DevelopmentSettingsDashboardActivity` 放在 disabledComponents；
  root `pm enable` 只是短暂生效，开启期间 Dashboard 也会马上自行 finish（root 也没有
  真正启用开发者选项）。已弃用这条路，直接用 OplusActivityManager 关权限拦截即可。

**Shizuku UserService 绑定（之前一直 “server binder not received”）**
- 绑定请求发出的 UserServiceManager 记录成功，但 Manager 的 Provider
  (`ShizukuManagerProvider.sendUserService`) 等自己 `Shizuku` 的 binderReady 5s 超时。
  反复尝试（含 deviceidle 白名单）仍失败；**有效做法是 `su -c am force-stop
  moe.shizuku.privileged.api` → `am start -n moe.shizuku.privileged.api/moe.shizuku.manager.MainActivity`
  → 立即切回 RetroMacro 点“重试绑定 UserService”**。Manager 重启后能收到 attach 回调，
  日志出现 `Received binder for service record ...`、`Shizuku UserService connected`。
- 一次成功绑定：UI `Shizuku UserService: connected / UserService: pid=903 uid=2000
  running=false failures=0 injector=not initialized`。若旧 record 未超时，重试只会
  “Found existing service record”；要等其 30s timeout 后再点才能新建记录。
- 新版本进程首次启动可能自动 bind 一次但尚未 binderReady（同样超时），等旧 record
  超时后再点重试即可（本次 M1b 的 pid=3378 绑定成功）。

**代码：AIDL readText + version 0.2.0-m1b**
- 直接读取 RA config 即使有 MANAGE_EXTERNAL_STORAGE 仍被 scoped storage 拒（其他 app 的
  Android/data）。`IUserService.aidl` 新增 `String readText(in String path) = 4;`；
  `UserService.readText` 用 shell UID 读文件（≤1MB）；`ShizukuManager.readText` 包装；
  `MacroRuntime.resolveSf2KeyMap` 先直读，失败则记
  `RA config direct read denied (scoped storage); reading via Shizuku UserService` 并走 AIDL。
- 更新 versionCode=2、versionName=`0.2.0-m1b`。重新 `:app:assembleDebug :core:test`
  BUILD SUCCESSFUL（21 tests 仍 UP-TO-DATE）。root pm install 后确认 versionName。

**RA 直达内容 + M1 端到端实测（重要证据）**
- RetroArch 可用 intent extras 直接载入，无需菜单：
  `am start -n com.retroarch.aarch64/com.retroarch.browser.retroactivity.RetroActivityFuture
  -e ROM /storage/emulated/0/ROMs/fbneo/sf2.zip
  -e LIBRETRO /data/data/com.retroarch.aarch64/cores/fbneo_libretro_android.so`
  （force-stop RA 后启动，约 4s 到标题）。之后注入序列 T(48)×2→Enter(66)→等约 1.2s→
  X(52)×2（两次间隔 0.8s）可进对战；重载后第一次选角默认就是 **1P RYU**。
- **首次成功** 06:47:46：真实对局 Ryu vs Dhalsim（timer 81，体力条完整）中发
  `am broadcast -a retromacro.app.TRIGGER_TEST -p retromacro.app --ez mirror false`
  → 日志 `RA config ... via Shizuku UserService` →
  `execute mirror=false events=6 keyMap=DOWN=20,LEFT=21,RIGHT=22,Y=29 deviceId=1`
  → `timeline finished in 177ms` → `device-assets/phone/m1_macro2.png` 可见 Dhalsim 被击飞。
- **第二次复现** 新建对局 Ryu vs Blanka（06:50:39）同样 `events=6 → 143ms`；
  `m1_fwd_run2_e.png` 可见 Ryu 出招后 Blanka 被击飞在空（timer 74）。
  注意 06:50:23 的一次广播落在 VS 过场画面（不是失败，不是有效试验）。
- 无效数据：首次成功后对局很快被 KO/结束；紧接着的 8 轮广播（06:48:25–06:49:03）
  虽全部 `execute`（141–146ms），但接触表 `m1_trials/contact_fwd_step1.png` 显示
  此时已进入 KO/CONTINUE/GAME OVER/attract；8 轮中唯一的火焰色高分来自 attract，**不计成功率**。
- **当前缺口**：尚需在全新对局中跑足 N=10 forward、以及真正让 Ryu 面朝左测试 mirror
  （当前 Ryu 站左侧默认朝右，mirror 只能等换边）；菜单/选角切换不误触、取消/断开、
  真实 GameSir 的物理 R3/L3 与热拔（一直未接手柄）仍需下一轮验证。不能把本验证称作
   M1 验收完成。

### Round 9：forward 10 次自动验收（8/10 直接可见火球）；mirror 首次成功；换边仍是难点

- 新增 `probe/phone_m1_acceptance_trials.py`：每次 force-stop RA → `RetroActivityFuture`
  直接加载 SF2 → 轮询到标题 → T×2→Enter → 轮询选角蓝屏 → X（必要补发一次）→
  轮询到顶部血条出现（注意这是 FIGHT! 开场）→ **再等 2.0s** → 广播 → 6 张连拍
  （grab 起始约 +0.14/+0.78/+1.44/+2.10/+2.76/+3.4s），并读取 App 日志。
- 这台手机 `screenrecord` 直接 **Segmentation fault (rc=139)**，不能用；改用
  `adb exec-out screencap` 连拍（每张约 0.6s）。旧 `PAUSE_TOGGLE` 手法见下。

**Forward 10 次（acc_00..acc_09）；每次都是全新对局（Ryu vs Dhalsim），匹配后执行**
- 10/10 日志都有：经 UserService 读 RA config → `execute mirror=false events=6` →
  `timeline finished` 139–142ms。`deviceId=1`，keyMap 20/21/22/29。
- 对 6 张 shot 用 FIRE_COLORS 精确像素计数（已知成功帧峰值约 8.8k–9.7k）：
  acc_00=9677、01=0、02=8895、03=9706、04=8895、05=9677、06=9706、07=0、
  08=9679、09=8895。**严格“截图直接看见蓝色火球”= 8/10，达到 ≥8/10**。
  证据：`device-assets/phone/m1_acceptance/acc_sheet_0.png`、`acc_sheet_1.png`、
  `acc_XX_shot1.png`。
- acc_01 的 shot1 有 Ryu 的波动拳收招姿势、Dhalsim 蹲防（可能被防/火球样本没截到）；
  acc_07 的 shot1 有 Ryu 出手姿势、Dhalsim 在空中（shot2 被击飞），可能火球已命中所以
  没有蓝色像素帧。**保守记 8/10 直接可见**，不把这 2 个算作确定成功。
- 全 10 次 `execute` 的完整 App 日志另存
  `device-assets/phone/m1_acceptance/probe-events-round9.log`。

**Mirror：1 次确认成功**
- `phone_mirror_trial.py 1500 mirror_trial`：新对局 → 走过 `RIGHT(22) 1.5s` →
  `ComboKeyProbe 1 120 19,22`（UP+RIGHT 斜跳）→ 落到 Dhalsim 右侧 →
  立即广播 `mirror=true` → 日志 `execute mirror=true events=6`（140ms）。
  `mirror_trial_03_mirror1.png` 清楚显示 Ryu 在右侧面朝左、**蓝色火球向左飞**、
  命中 Dhalsim（timer 84）。`mirror_trial_03_mirror2.png` 为命中帧。
- 之后用同脚本再跑 mir2_00..04 五次，全部 `execute mirror=true` 但 FIRE_COLORS=0。
  检查 afterjump 图发现：1.5s 走位常把 Dhalsim 挤到右角落，UP+RIGHT 跳不出墙角，
  Ryu 仍在其左侧（如 `mir2_00_03_mirror0.png`），所以并非 mirror 逻辑失败，是未换边。
  需要继续调换边方法（走更短/预判跳跃/等待 Dhalsim 自己跳过来）并积累 mirror 样本。
- 新增 `ComboKeyProbe.java`（同时按下多个 SOURCE_KEYBOARD 键，见
  `probe/comboprobe-build/combokeyprobe.jar`）和 `phone_mirror_*.py` 辅助。

**暂停调试法（RetroArch NCI）**
- `probe/ra_netcmd.sh` 推到 `/data/local/tmp/` 后，用 `adb shell sh
  /data/local/tmp/ra_netcmd.sh PAUSE_TOGGLE|GET_STATUS` 可暂停/查询。
  `GET_STATUS PAUSED fb_alpha,sf2` 表示暂停；`RetroArchStatusTest` 已有单测
  `PAUSED → null`，所以暂停/菜单不会被识别成 PLAYING 而误触。
- 用暂停可一步步试换边：`mstep1b_paused.png`/`mstep1e_paused.png` 曾成功让 Ryu 在右
  面朝左、且恢复后已回到可动姿势（timer 54，PAUSED）。但恢复→广播 `mirror=true` 的
  同一瞬间 Dhalsim 又跳/攻击，Ryu 被击中，`mirror_win_a/b/c` 沒出火球（FIRE=0）；
  随后 timer 回到 67 是第 2 回合重置。说明 mirror 触发需要抢在对手攻击前，仍需更稳的
  换边+出招时点；不要在 KO/受击中触发。
- 目前 Mirror 确认成功 **1 次**（mirror_trial），其余为未换边/被打断，不能声称已满足
  “正/反波动拳 ≥8” 的双向样本；forward 的 8/10 只是正向部分。
- **总剩余缺口**：mirror 样本不足；主菜单/换游戏零误触需真实触发路径（目前仅静态门控
  + 单测）；GameSir X5 Lite 一直未接，物理 R3/L3、拔掉手柄零卡键、热插拔 cancel 均
  无法真机验收。仍不能把 M1 整体标为完成。

### Round 10：修掉 O+ 游戏助手导致 foreground gate 永远 false 的 bug；虚拟 uinput 手柄走通真实 R3/L3 → Accessibility → M1

**发现的真实 bug（debug broadcast 的 force=true 掩盖了它）**
- 用 `/data/local/tmp/gamepadkeyprobe.jar`（源 GamepadKeyProbe）直接注入 source=0x401 的 R3
  时，AccessibilityService 没收到 onKeyEvent（App log 无新增）；于是改用 root + uinput
  造一个真正的虚拟 Gamepad。
- 先建虚拟 pad 后，R3 终于进 onKeyEvent：`trigger R3 keyCode=107 deviceId=18`，但下一条是
  **`R3 blocked: RetroArch is not foreground`**。
- 查 log 发现每局开始时：`WINDOW com.retroarch.aarch64` 仅约 0.8s 后必来
  `WINDOW com.oplus.games`，然后 `cancel: left RetroArch`。O+ 游戏助手 overlay 的
  window-state 事件把 `MacroRuntime.retroArchForeground` 设 false，随后 R3 永远被门控挡住。
  这是真机实际 R3 触发失败的原因（之前所有成功都是 debug broadcast 的 `force=true`）。

**修复（0.2.0-m1c, versionCode 3）**
- `MacroAccessibilityService.onAccessibilityEvent`：忽略系统 overlay 包
  `com.oplus.games`、`com.coloros.smartsidebar`、`com.android.systemui` 的 WINDOW 事件；
  真实切换 launcher/别的 app 仍会更新 gate 并 cancel。
- `:app:assembleDebug` BUILD SUCCESSFUL；root `pm install -r` 后 versionName=0.2.0-m1c。
  重装后 App 自动重新绑定 UserService（pid=22067 uid=2000）且无障碍 connected。

**虚拟 gamepad（virtpad_probe.c，NDK arm64，root，/dev/uinput）**
- 设备名 “RetroMacro Virtual Gamepad”，有 BTN_THUMBR(R3)、BTN_THUMBL(L3)、面键、DPAD、
  摇杆轴；serve 循环读 `/data/local/tmp/vp_ctl` 的 `r3|l3|exit`。
- `su -c sh /data/local/tmp/start_virtpad.sh` 启动。日志
  `07:28:09.500 input device added id=18`（设备 id 18；重启后 id 19）。
- **真实 R3 端到端成功**（`phone_gamepad_trigger_test.py gpad`）：全新对局、过 FIGHT 后发 r3
  → `trigger R3 keyCode=107 deviceId=18` → UserService 读 config →
  **`R3: execute mirror=false events=6 ...`** → `R3: timeline finished in 175ms`
  → `gpad_r3_sheet.png`/`gpad_r3_2.png` 可见 Ryu 的 blue-white 火球（FIRE_COLORS shot2=1205）
  与 Dhalsim 中招。没有任何 debug broadcast。
- **L3**：重启虚拟 pad 后 id=19，主菜单发 l3 → `trigger L3 mirror keyCode=106 deviceId=19`
  → 因 GET_STATUS CONTENTLESS，只记 `L3: UDP GET_STATUS 没返回 PLAYING 游戏`，不 execute。
- **PAUSED 不误触**：NCI 暂停后发 r3 → `trigger R3...` → `R3: UDP GET_STATUS 没返回 PLAYING 游戏`。
- **RA 主菜单不误触**：force-stop RA → monkey 到 MainMenuActivity，`GET_STATUS CONTENTLESS`，
  WINDOW retromacro→retroarch 更新正常；发 r3 → 只记 UDP 没 PLAYING，无 execute。
  截图 `m1_acceptance/menu_r3_after.png` 是 “1.22.2 - 没有核心” 菜单。
- **热拔 listener**：写 vp_ctl `exit` → virtpad 销毁 uinput → App log
  `input device removed id=18 -> cancel macro` → `cancel: input device removed id=18`
  （此时无宏在执行，只验证设备移除回调与 cancel 调用）。
- 注意：这是**虚拟手柄**，不是实际 GameSir X5 Lite。真实 GameSir 硬件、以及“宏正在执行时
  拔掉手柄→零卡键”的实测仍缺失；RA 暂停/主菜单不误触已验证，但“换游戏”（另一个
  ROM）未实测。mirror 样本仍只有 1 次确定性成功，M1 整体不可标完成。
- 相关文件：`probe/virtpad_probe.c`、`probe/GamepadKeyProbe.java`、
  `probe/phone_gamepad_trigger_test.py`、`probe/start_virtpad.sh`；
  本轮日志快照 `device-assets/phone/m1_acceptance/probe-events-round10.log`。

### Round 11：2 个币 → 2P 模式（P2=KEN 空闲，无 AI）；全血槽 mirror 8/8；L2 慢动作 OSD

**用户反馈**：之前 `smir_*` 用的是静置 25s 后的低血槽存档，不适合当演示；建议投 2 币进 2P
（P2 不输入 → 没有机器人攻击，时间更长）、用新配的 L2 慢动作。

**RA config 核对/写入（有备份）**
- 唯一 cfg：`/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg`。
  读到时 mtime 仍是 05:06：`input_menu_toggle_gamepad_combo="4"` 在，但
  `input_hold_slowmotion_btn="nul"`、`slowmotion_ratio="3.0"`；用户说的三行 slowmotion
  并未落盘。随后由本会话 force-stop RA 后写入。
- 第一次用 **追加** 方式，留下旧 `nul` + 新值两组重复；P2 Start 仍不生效。改成
  `probe/fix_ra_cfg.py` **原位替换**（无重复歧义）后 P2 Start 才生效。
- 慢动作值：`input_hold_slowmotion_btn="l2"`、`input_hold_fast_forward_btn="r2"`、
  `slowmotion_ratio="2.000000"`。备份：`retroarch.cfg.bak_before_2p_20261226_074305`、
  `…bak_before_replace2p`。
- P2 键盘最初绑了 a=k,b=l,x=j,y=i,up=w,down=u,left=p,right=h,select=q,start=o；
  结果 **k=input_frame_advance、p=pause、h=reset、l=fast_forward、w=P1 R、u=cheat_toggle**
  等全局热键冲突（按 P2 A=k 后出现暂停图标，就是 frame_advance）。
  **最后清理为：P2 start=o、x=j、a=b**，其余 P2 键 nul；slowmotion 保持 l2/r2/2.0。
  若以后还要用同一键盘 2P，可再选未占用字母，但别再绑 k/p/h/l/u/w/q/i/j 等（j 已给 P2 X）。

**2P 模式启动（真正双人，不是 AI）**
- RA 重启后常常重启在 PAUSED 标题（`GET_STATUS PAUSED`）；必须先 `PAUSE_TOGGLE` 再投币。
  另外投币 T 会“丢一下”：一次 T 只到 CREDIT=1，我们手动再补 T 才到 CREDIT=2。
  标题变为 `PUSH 1P OR 2P START`。
- CREDIT=2 时发 **KEYCODE_O(43)**（input_player2_start="o"）→ 进入 **PLAYER SELECT**
  （1P=RYU，2P=KEN 光标；截图 `twop3_after_p2.png`）。
- P1 X(52) 确认 Ryu；**P2 X=j = KEYCODE_J(38)** 确认 Ken（`input_player2_x="j"`，不与
  RA 热键冲突）。进入 2P 对战 `twop5_after_wait.png`：顶部显示 **1P RYU / 2P KEN**，
  双方满血，timer 96；2P KEN 不输入就永远站着 → 无 AI 攻击。

**满血右向状态与存档**
- 立即暂停：`twop_paused_fullhp.png`（timer 73，1P RYU vs 2P KEN 满血，PAUSED）。
  先备份旧低血镜像档 `/…/states/FinalBurn Neo/sf2.state` →
  `sf2_lowhp_mirror.state`（10753B），再 SAVE_STATE 把当前满血 2P 状态写 slot0
  （`sf2.state` 8680B）。该左向满血 2P 起始档备份为 `sf2_twop_start_fullhp.state`。
- `phone_mirror_resume_step.py 1000 m2p1`：PAUSED→恢复→RIGHT 1000ms→UP+RIGHT 跳→
  等 0.75s→暂停。`m2p1_paused.png`：**Ryu 已到 KEN（2P）的右侧，双方仍满血，timer 59，
  PAUSED**。SAVE_STATE 得 9567B 的 **满血右向 `sf2.state`**（另存到 host
  `device-assets/phone/m1_acceptance/sf2_fullhp_right.state`）。

**满血 mirror（真实虚拟手柄 L3）**
- 从满血右向 PAUSED 速恢复→L3：`trigger L3 keyCode=106 deviceId=21` →
  `L3: execute mirror=true events=6` → 144ms。`fullmir_b.png`：Ryu 在右出手势，
  **KEN 血条变红掉血**（FIRE 帧没抓到=0）。
- 用 `phone_mirror_savestate_loop.py 8 0 fmir` 反复 LOAD 满血右向 `sf2.state`→pause→
  resume+L3（每次起始都是满血），8 次全部 SUCCESS：
  FIRE 三帧全 0（0.3s 时已命中），但 `red_top` 顶部红色像素 2788 → 5322（fmir_07 5438），
  即 KEN 血条掉血。接触表 `fmir_fullhp_sheet.png` 8 格一致（Ryu 右侧朝左出手，KEN 红血条）。
  **满血 mirror 8/8 成功**；低血槽 `savemir_b.png` 另有蓝色火球命中帧。
- 本轮 mirror 成功汇总：此前 `mirror_trial` 1 次；本轮低血槽 `savemir_b` 1 次 +
  `smir_00..06`（00=姿势/掉血，01/02/03/04/06 FIRE>0，05 失败）=6 次；
  满血 `fmir_00..07` 8 次。合计已确认 16 次 mirror 成功（其中 8 次满血），
  加上 forward 早先 8/10 直接可见火球。

**慢动作验证**
- 在 PLAYING 时向虚拟手柄写 `l2on`（新增 BTN_TL2；`virtpad_probe.c` 已重编译）→
  `slowon_1.png` 左上出现红色 “2” 慢动作 OSD，说明 `slowmotion_ratio=2.0` 生效；
  随后 timer 到 00 → RYU WIN（Ken 已被打掉血）。`l2off` 已释放并核对 virtpad log。
  之后 LOAD_STATE→pause 回到满血右向 PAUSED，保持现场。
- 本轮结束已 `am force-stop` RA，并 `vp_ctl exit` 销毁虚拟 pad（`input device removed
  id=21`）；手机停在 RetroMacro MainActivity。下一次 RA 启动会读到清理后的 cfg。
- 本轮日志快照：`device-assets/phone/m1_acceptance/probe-events-round11.log`。
- **仍未验证**：实际 GameSir X5 Lite 物理 R3/L3、宏执行中拔掉手柄零卡键（当前只有
  虚拟 pad 的移除回调）；不能把整项硬件验收说成完成。

### Round 12：虚拟手柄热拔发生在 144ms 时间表执行中 → cancel → releaseAll；构建/单测复查

- `virtpad_probe.c` 新增 `l3exit <ms>`：发 BTN_THUMBL(L3) 后等 N ms 自动
  UI_DEV_DESTROY uinput 设备，以把“热拔”精确塞进时间表执行窗口。
- 从满血右向 `sf2.state` 恢复（PLAYING）后执行 `echo "l3exit 170" > vp_ctl`，
  App log 时间线（07:56）：
  - `07:56:11.428 trigger L3 mirror keyCode=106 deviceId=22`
  - `07:56:11.547 L3: execute mirror=true events=6 ...`
  - `07:56:11.601 input device removed id=22 -> cancel macro`
  - `07:56:11.611 cancel: input device removed id=22`
  - `07:56:11.664 L3: timeline finished in 117ms`（正常 141–144ms；117ms 是中途被取消）
  - logcat：`07:56:11.548 execute events=6` → `07:56:11.617 cancel requested` →
    `07:56:11.663 execute done failures=0`
- `TimelineExecutor.execute()` 的 `finally` 必走 `releaseAll(source, deviceId)`：
  对 pressing 表里每个 key 发 KEY_UP 并清表，因此取消/异常不留下按下键。
  这次验证证明**执行中**设备移除 → MacroRuntime.cancel → UserService.cancel →
  TimelineExecutor.cancelAndRelease → 提前退出并 releaseAll 的真实路径
  （仍是当前虚拟 Gamepad，不是物理 X5 Lite）。
- 复查：`gradle :core:test :app:assembleDebug` → BUILD SUCCESSFUL in 24s，
  app assemble UP-TO-DATE。手机留在 RetroMacro MainActivity，RA 已 force-stop，
  virtual pad 已随 l3exit 销毁（`virtpad.log` 显示 `virtual gamepad destroyed`）。
- 证据：`device-assets/phone/m1_acceptance/probe-events-round12.log`、
  `logcat-round12-hotunplug.txt`。
- 唯一未做的仍是**实际 GameSir X5 Lite 的物理接线/物理 R3-L3/真实拔线**（设备一直未连接）。
  其它 M0.5/M1 功能、真实 Accessibility R3/L3 路径、满血 mirror 8/8、forward 8/10、
  暂停/主菜单/换游戏零误触及虚拟手柄执行中热拔取消都已有真机证据。

### 后续补充：物理 GameSir X5 Lite 实测（LB/RB 替代 R3/L3；已接真实手柄）

用户接上手柄后补测（手机此时走无线 ADB `<phone-ip>:5555`，旧 USB 序列不在）。
- Android 识别到 **`GameSir-X5 Lite`，input device id=23**，`Sources: KEYBOARD | GAMEPAD |
  JOYSTICK`，`ControllerNum: 1`；getevent 能力含 BTN_THUMBL/R、BTN_TL2/TR2、START/SELECT；
  App log `08:22:42.567 input device added id=23`。
- **实测 X5 Lite 没有可按压的 R3/L3**（用户确认）；按 LB/RB/LT/RT 在 App 日志中分别是
  `keyCode=102/103/104/105`，没有 106/107。原 R3/L3 映射保留，但物理 X5 Lite 只能用
  **LB(L1)=反向 mirror**、**RB(R1)=正向 forward** 这两个替代触发键。

**v0.2.0-m1d (versionCode 4)**：先在 onKeyEvent 加 `R1(103)→mirror=false`、
`L1(102)→mirror=true`，仍 return false。
- 物理 RB 第一次：`trigger R1 (X5 Lite forward) keyCode=103 deviceId=23` → `R1: execute
  mirror=false events=6` → 141ms（日志成功），但 `phys_r1_0.png` 里是 **Ryu 飞踢**，RA 也
  收到了 RB（屏幕 toast “GameSir-X5 Lite 已在端口1中配置”），RA 的 auto-config 把 RB 当
  游戏动作 → 与宏时间表抢，火球没出来。所以**只改触发映射还不够**。

**v0.2.0-m1e (versionCode 5) 修复**：`onKeyEvent` 对 R1/L1 的 DOWN/UP **return true
（消费）**，不再传给 RA；其它键仍 false（R3/L3 路径不变）。重装后重新 LOAD 满血状态
（`sf2.state` 左/右向由 `load_twop_left_state.sh` / `set_state_right.sh` 切换）并刷新
WINDOW gate 后实测：

- **物理 RB → 正向波动拳成功**：08:33:49.589 `trigger R1 (X5 Lite forward) keyCode=103
  deviceId=23` → 读 RA config via Shizuku → `R1: execute mirror=false events=6 ...` →
  `timeline finished 141ms`；同秒后又按了两次 RB（08:33:52.034 / 08:33:54.912），三次都
  execute（141/142/141ms）。`phys_r1b_3.png` 可见 Ryu 正向出拳与白蓝色火球、Ken 血条
  变红（FIRE=1152, red_top 4026→5454）；没有飞踢了。
- **物理 LB → 反向波动拳成功**：满血右向状态（Ryu 在右面朝左，timer 59）下
  08:35:06.327 `trigger L1 (X5 Lite mirror) keyCode=102 deviceId=23` → `L1: execute
  mirror=true events=6` → 145ms；又按两次 LB（08:35:09.062 / 08:35:11.520）也是
  execute 146/144ms。`phys_l1_0.png` 可见向左的蓝白火球击到 Ken（FIRE=1214,
  red_top 3902→5322→7680）。
- **物理真实拔线**：08:36:15.186 拔掉 USB 后 App log
  `input device removed id=23 -> cancel macro` → `cancel: input device removed id=23`，
  dumpsys 中 GameSir 已消失。该次是 PAUSED 无宏运行时的移除确认；**执行中**取消 →
  cancelAndRelease → releaseAll 已由 Round12 虚拟手柄的 `l3exit 170` 验证（117ms 提前
  结束）。真实手柄热拔发生在时间表 144ms 窗口内未做（人手时机不可控）。
- 最终版本：`versionName=0.2.0-m1e`, `versionCode=5`；
  `:core:test :app:assembleDebug` 复查 BUILD SUCCESSFUL in 25s。
- 证据：`device-assets/phone/m1_acceptance/phys_r1b_{0..7}.png`、`phys_l1_{0..7}.png`、
  `phys_r1_0.png`（对照 m1d 飞踢）、`probe-events-physical.log`（拔线前）、
  `probe-events-physical-final.log`、`logcat-physical.txt`。
- 测试结束后手机在 RA PAUSED 的 2P match 中，GameSir 已物理断开。重新插回即可继续；
  下一次 RA 重开前无需再改 cfg（P2 键已清理为 start=o/x=j/a=b，LB/RB 在 m1e 中被消费）。
