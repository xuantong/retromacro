# 三国志Ⅱ · 赤壁之战｜五武将

在「热门街机 · 修改或分享四肩键」选「三国志Ⅱ · 赤壁之战」，再选武将，确认四键后保存。勾号标出当前布局。游戏内要自行选择同一名武将，程序不读取角色内存。取消编辑不会切换。每名武将和「通用布局」单独保存，原来的游戏配置保留在「通用布局」。

## 第一关步战

先下马，走离马鞍再试。LB 连按四次攻击，LT 攻击＋跳跃解围，可能消耗体力。

| 武将（国际版） | RB | RT | 分享码 |
|---|---|---|---|
| 关羽 PORTOR | 空中飞扑 | 两拳接前抛，第三拳按下 | `RM1/wof/combo/rise/escape/throwdown` |
| 张飞 KASSAR | 直拳 | 两拳接前抛，第三拳按上 | `RM1/wof/combo/rise/escape/throwup` |
| 赵云 SUBUTAI | 前移升龙剑 | 近身升龙剑 | `RM1/wof/combo/reachrise/escape/rise` |
| 黄忠 KADAN | 回转弓 | 滑铲接回转弓 | `RM1/wof/combo/rise/escape/tacklerise` |
| 魏延 ABAKA | 脚刀 | 两拳接背摔，第三拳按上 | `RM1/wof/combo/rise/escape/throwup` |

分享码只含四键。张飞和魏延指令相同，摔出方向不同。导入时选择接收配置的武将，核对后保存。「恢复默认按键」恢复的是所选武将的默认值。想用马战、空擒等动作可参考[其他分享码](ARCADE_PACK.md)。

- **摔投** 走到和敌人同一横线，距离以第一拳能打中、还没自动抓人为准。RT 已包括两次攻击，不必先手打两拳。第一拳打空、被打断或敌人离开范围都可能只出普通攻击。
- **赵云** RB 含斜上前，朝向跟随最近的横向输入。换向后先点一下敌人所在的方向。RT 直接下上攻击，不依赖左右估计。
- **黄忠** 在滑铲末端能碰到敌人的距离起手。两段按固定间隔发送，不读取命中。视距离可能只中一段。

出招条件参考[街机操作与各角色的差异](https://www.ptt.cc/bbs/Emulator/M.1370522156.A.BC1.html)和[步战衔接实战记录](https://read01.com/zh-cn/BJxJ8BM.html)。张飞的螺旋摔在本轮测试中多次变成普通攻击或直拳，暂不收录。

## 实机验收

KB2000，RetroArch，MAME 2003-Plus，`wof.zip` 国际版，第一关向右步战。通过 Debug 广播按武将读取出厂四键，调用应用的调度和注入逻辑。每次从存档重新开始，记录多帧画面，人工核对动作、敌人位置和分数。没有覆盖真实手柄回调、个人改键、左向、马战或连续施放。不能由单次画面推算成功率。

最终 APK 共记录 21 次尝试，20 次执行，1 次游戏状态检查拦截。五人十键各有至少一次看清目标动作。每个键的尝试数量和距离不同，以下数字仅用于复查样本。

| 武将 | RB 画面 | RT 画面 |
|---|---|---|
| 关羽 | 飞扑命中 | 两次攻击后枪兵被抛向右上方 |
| 张飞 | 直拳击飞 | 4 次有 2 次看清前抛，另 2 次被遮挡。两次清晰样本均先向右走 165 毫秒 |
| 赵云 | 前移升空挥剑 | 从同一存档升空，落点比 RB 靠左。两招均未确认伤害 |
| 黄忠 | 转弓起跳，未确认伤害 | 滑铲后接转弓，分数从 1000 经 1700 到 2500，不能据此认定同一敌人连续受击 |
| 魏延 | 脚刀翻身击飞 | **试验中**。8 次执行仅 1 次看清向左背摔，其余向前击退或未摔出。另 1 次触发被拦截 |

下一轮优先给魏延建立没有背后干扰的单兵存档，分开测试第二拳到第三拳的间隔与出招距离。当前向右走 240 毫秒有成功和失败两种画面。调试时用过两种不同启动耗时的走近工具，不能只凭移动时长对齐游戏帧。

[逐项观察与画面摘要](../acceptance/wof-motion.json)中的 frameSet 为按顺序拼接各 PNG 的 SHA-256 十六进制字符串再取 SHA-256。原图、ROM 和存档仅在测试环境保留。

## 0.3.5 中途启动验收

在 KB2000 上从 RetroArch 单独启动 `wof.zip`，保持游戏运行，安装新版并打开 RetroMacro，直接从最近任务切回原游戏。首次按键前，日志已出现 `auto-detect mame,wof paused=false` 和通用布局的 RB、RT。暂停后回首页可见暂停状态，再次切回可重新识别。后台的模拟器可能不回复 UDP，首页只显示上次识别结果。

从黄忠步战存档 13 分别回放四键，用 Android uinput 虚拟手柄走系统无障碍回调，未指定角色或动作覆盖。每键采集 12 帧，[四键记录](../acceptance/wof-auto.json)的摘要算法同上。RB 看见转弓起跳，RT 看见滑铲后起跳挥弓，LB 看见射箭，LT 看见旋转解围并击飞敌兵。首轮每键一次，未测实体 X5 Lite。没有修改分享码或保存的布局。

## 复测

使用测试 APK，确保 RetroArch 在前台暂停，已开启网络命令。用自己的存档建立 JSON 文件，每个值为槽位和该文件的 SHA-256。本文测试机的[存档指纹](../acceptance/wof-fixtures.json)只适用于本轮现场。脚本核对游戏、槽位、摘要和触发记录，不写存档，退出时尝试恢复原来的槽号。复测会改变当前游戏进度，请先存好自己要保留的进度。

先按[采帧工具构建说明](GUARDIANS_MOTION.md)编译并推送 GuardianFrames。需要向右走近敌人时，再在同一个 PowerShell 窗口构建辅助程序。它仅用于本测试机的 Android 14 键盘设备 1。

```powershell
javac --release 11 -cp $lib -d .tools scripts/WofApproach.java
& "$sdk/build-tools/34.0.0/d8.bat" --min-api 29 --lib $lib --output .tools/approach.jar .tools/WofApproach.class
adb -s $serial push .tools/approach.jar /data/local/tmp/retromacro-approach.jar
python scripts/wof_motion.py --serial $serial --fixtures acceptance/wof-fixtures.json --heroes GUAN --keys idle R2 --right-ms 220 --output .tools/guan-review
```

`R1` 对应 RB，`R2` 对应 RT，`idle` 只回放场景。按实际距离调整 `--right-ms`。每轮使用单独的输出目录，保留未通过样本。脚本只生成 UNREVIEWED，需逐帧验收。
