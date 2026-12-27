# 稳定性检查与真机回归（0.2.1-m1i）

本轮聚焦输入生命周期、取消与可复现构建。外部 profile 编辑器、循环宏和更多游戏并未在本轮实现。

## 已修复

- 肩键只在 RetroArch 前台被消费；已消费的 DOWN 对应的 UP 即使跨应用也继续消费，防止不成对事件。相同设备/键在释放前的重复 DOWN 不会再次触发。
- 输入来源使用完整 SOURCE 掩码匹配，避免把普通键盘误判为手柄。
- 前台包名使用明确白名单，避免匹配以 `com.retroarch` 开头的其他包。
- 取消具有两层代次：应用层阻止 UDP/配置读取期间已经取消的工作；UserService 层原子校验执行代次，阻止取消后才到达的旧 IPC。
- 长延迟每次最多休眠 16ms 检查取消；线程中断后退出时间表。这个值是轮询间隔，并非系统调度或 Binder 延迟的实时保证。
- 特权服务重新校验事件数量、数组长度、动作、键码、偏移范围/顺序和按下释放配对。
- 注入失败时停止宏；失败的普通 UP 保留在待清理表中，让 finally 再尝试释放。
- 宏期间暂停方向 relay，完成后恢复最近收到的物理方向；不再因开始宏而丢失仍然按住的方向。
- HAT 与左摇杆冲突时每轴优先 HAT，避免同时按左右或上下；多设备分别记录方向。
- 方向键从真实 RetroArch 配置读取；读取失败时停用 relay 并记录原因，不回退到写死的键位。
- UserService 解绑前先取消/释放；方向 DOWN 注入失败不再被应用视为成功。
- 诊断广播仅存在于 debug manifest，并要求 shell 的 `android.permission.DUMP` 权限；默认遵守前台限制。显式 `--ez force true` 仅用于开发诊断。
- UI 延时触发也遵守前台限制；配置状态通过后台线程实际尝试 Shizuku 回退，不再把 scoped storage 下的不可见误报为文件不存在。
- 日志写入串行化，避免共享日期格式器并发问题；超过 512KiB 轮转，保留一份 previous。
- Gradle 插件版本移至根项目，消除 Kotlin 插件重复加载警告；修复两处 MotionEvent 来源常量的 Lint 错误。

## 自动验证

```powershell
.\gradlew.bat :core:test :app:assembleDebug :app:lintDebug :app:assembleRelease
```

44 个 JVM 测试通过（原有 32 个，新增 12 个）。新增用例覆盖所有内置动作的 IPC 时间表合法性、异常时间表、HAT/摇杆冲突、取消期间的执行准入。Debug 和未签名 release 可构建；Lint 无错误，仍有现有的权限、隐藏 API、界面国际化等警告。Release 尚未配置正式签名，不代表已可发布。

## 实体回归：2026-12-27

设备为 OnePlus 8T / Android 14、RetroArch 1.22.2、实体 GameSir X5 Lite。通过无线 ADB 测试，Shizuku 以 shell UID 运行，无需本轮依赖 `su`。

| 检查 | 结果与边界 |
|---|---|
| 手柄能力 | `/dev/input/event9`，HAT、左摇杆、四肩键均存在；设备 ID 是动态值，不写入配置 |
| 主菜单误触 | LB/RB/LT/RT 均收到；没有 PLAYING 内容时四次均拒绝宏执行 |
| 新 APK 四肩键 | LB→`universal_special_lr` 256ms；RB→`attack_combo` 689ms；LT→`guard_attack_ab` 91ms；RT→`universal_special_du` 255ms；四次 UserService 均 `failures=0` |
| 十字键 | 上右下左均各有一对方向按下/释放，最终 mask=0 |
| 左摇杆 | 上右下左均各有一对方向按下/释放，最终 mask=0 |
| 取消准备中的宏 | 配置读取开始后取消，记录 `cancelled during preparation`，没有执行该时间表 |
| 最终 APK 运行中取消 | 8 事件攻击连段执行中取消，约 473ms 结束（正常约 689ms），UserService `failures=0` |
| 最终 APK 后台拦截 | 桌面触发记录 `blocked: RetroArch is not foreground` |
| 实体拔线 | 记录 `input device removed id=7 -> cancel macro`；此次拔线时没有持续按住方向，不代替长按拔线测试 |

上述实体宏检查证明触发、匹配与注入链路，不代表四个招式都在战斗中命中。最新附加的 UI 配置状态/注入错误处理改动在最终安装后做自动冒烟；实体四肩键和八方向结果来自同轮较早的 m1i 构建。下一轮范围与验收条件见 [路线图](ROADMAP.md)。

原始采集放在 git 忽略的 `.tools/` 和 `device-assets/`，不会把设备地址或个人配置写入公开源码。无线 ADB 端口会变化，使用 `adb mdns services` 发现后再连接，不假定一定是 5555。

## 后续优先级

1. 将配置路径和方向 relay 开关放到设置页；支持不同 RetroArch 包和核心/游戏覆盖配置。当前读取固定 aarch64 主配置，仍不能保证反映运行时 override/remap。
2. 将 IPC 调用和磁盘日志从输入回调进一步移出，增加有界队列和服务死亡恢复测试；对进程被系统强杀时的方向清理补专门验证。
3. 补充“持续按住方向时触发宏”“按住方向时切应用/拔线”“运行中暂停或换 ROM”的集中真机测试。现有退出应用会取消，但没有持续监视 UDP 游戏状态。
4. 外置 JSON profile、严格 schema/大小校验、导入导出、触发绑定编辑与一键还原；沿用现有 scheduler 和 IPC 校验。
5. 提供正式签名和发布流水线；补 Android 11–13 的兼容性说明（方向 MotionEvent 回调仅 Android 14+ 可用）。

手柄不在线不阻塞这些开发项。实体回归提前通知、集中操作；常规开发使用核心测试和 ADB 自动冒烟。

## 采集工具

```powershell
# 自动选择唯一在线设备；可用 -Adb 指定 adb.exe 路径
.\scripts\collect-device-diagnostics.ps1
# 开始采集后再通知操作者；输出位于忽略目录 device-assets
.\scripts\collect-device-diagnostics.ps1 -Serial '<IP:端口>' -CaptureSeconds 60
```

脚本只读取设备状态与日志，不改变游戏配置；设备断开时会保留已采集内容并继续其余步骤。输入采集覆盖所有设备，包括触屏，只在测试窗口开启。
