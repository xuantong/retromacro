# 《电精2》游戏画面验收

本轮在 KB2000、Android 14、RetroArch 1.22.2_GIT 和 MAME 2003-Plus a60dad8 上进行。设备与[槽位摘要](../acceptance/guardian-states.json)同前。应用开 FOLLOW_INPUT 和连按等待，触发源为无线 ADB。未接 X5 Lite。原图只留在本机，仓库保留[逐组观察与帧摘要](../acceptance/guardian-motion.json)。每条 frameSet 为按采集顺序拼接各 PNG 的小写十六进制 SHA-256 后再取 SHA-256。

## 构建 18 结果

最终反向估计组由 rearm（槽 6、14）和 final-q（槽 3、4、7、10、11、13、15）组成。每档 2 个单发对照，4 个双发组合，单个组合只有一次观察。首轮 36 组双发中 32 组看到两段目标动作，按角色和场景拆分如下。这里只评动作，未要求伤害或连段命中。同一台设备同一组存档的覆盖结果不能外推为稳定率。

| 存档 | LB→LB | LB→RT | RT→LB | RT→RT |
|---|---|---|---|---|
| 3、4 泽尔迪亚左右向 | 可见 | 可见 | 可见 | 可见 |
| 6 刃零、7 异形兽、13 吉鲁利安、14 胧天明、15 黑骑士 | 可见 | 可见 | 可见 | 可见 |
| 10 机器人 | 可见 | 可见 | 可见 | 第二招被拦截 |
| 11 塔鲁克斯 | 可见 | 距离不足 | 距离不足 | 第二招抓到人 |

- 塔鲁克斯 11-01-R2+R2 的第一招翻滚落空，第二招翻身接触对手后把对手带起摔下。保留 PARTIAL。后续应建立第一招可抓取的近身存档。
- 机器人 10-01-R2+R2 只有 4 张不同画面，第二次请求未取得 PLAYING，记录为 BLOCKED_GAME_STATE。robot-retry 原档两轮均看到两次升空，保留首轮失败。未跳过暂停和前台保护。
- 所有版本合计 147 组、1579 张截图，含诊断和复测。采集脚本只记录 UNREVIEWED，仓库中的 gameResult 依据逐组画面复核填写。每次更换设备、游戏核心或参数都应采集独立记录，不能直接继承这些结果。

## 观察标准

1. 同档先看单发的招式特征，再看连续截图中是否出现两次独立的起手或特效。双发间隔目标为 140 ms，在手机端发送。采样占用时间受网络和编码速度影响，列号不能直接换算模拟器帧。
2. VISIBLE 表示本次看清目标动作，双发需两次都辨认出来。PARTIAL 为漏帧、遮挡或只能辨认部分动作。NOT_SEEN 表示没看到目标效果。NEEDS_CONTACT 需要抓住对手等前提。SUPER_UNCONFIRMED 表示没有确认超必杀。只有 VISIBLE 计入可见样本。命中数、伤害和稳定率还需要独立测试。
3. 读取 P1 能量条右侧十个可见格子的黄色占比，避开透明按键。满格约 9.6，常规单发后约 7.7。两组单发对照最低值均在 7.3 到 8.3 且双发再降低至少 1.3 才标 EXTRA_SPEND。自动报告始终保留 UNREVIEWED，人工逐行复核后记录画面结论。回气、挨打、不同招式消耗及采样不足会影响判断。
4. 构建 15 的 motion 记录覆盖 9 个档，每档 2 个单发和 4 个双发，故意将估计方向设为存档反向。36 组双发中 27 组达到额外耗气阈值，3 组未达到，6 组单发对照无法校准。黑骑士连续红莲肘可看到两轮残影，即使耗气阈值未达到也保留画面结论。不能将 27/36 当成施放成功率。

## 验收清单和版本对照

[281 项快照清单](../acceptance/guardian-visual.tsv)逐条保留构建 15 首轮截图摘要与所缺条件。58 项可辨认姿势或特效，222 项证据不足，刃零双键投 1 项输入被拦截。POSE_VISIBLE 只能表明观察到相符姿势，不能判断动作全程，也不能替代本页的多帧结果。旧记录固定保留，后续版本另列。

- 胧天明在槽 14 实际朝右。反向估计时，构建 15 的 22 帧长按与构建 17 的 16 帧长按均未见鞭击。相同存档换成正确估计能出鞭。构建 18 仅对他的自动水平必杀在 16 帧后松开 6 帧，再反向尝试 15 帧。反向估计的双鞭、双腕刃、两种交替均见两段动作，正确估计下单发与双发再各跑两轮也看到预期次数。系统不读取敌我状态，后半段总会执行，仍需检查近身误出、受击取消及实际朝左。固定方向模式没有增加按键。
- 刃零在构建 15 的一次 LB 接 RT 中途没有明显第二次耗气，密集采样复跑能看到两个动作。保留两次结果，尚无证据证明偶发问题已根除。
- 构建 18 的 advance 组先右移 850 ms 再尝试超必杀。机器人出现多段命中，胧天明上挑，黑骑士踢飞敌人。尚不能区分超必杀与普通命中追加。grab11 组右移 625 ms，塔鲁克斯出现一组花屏和一组大量重复帧，三组均不计通过。工具对能量条丢失或不同截图不足一半的样本标记 visualIssues，禁止据其判断额外耗气。

## 角色观察

| 角色 | 观察到的游戏画面 | 仍需补测 |
|---|---|---|
| 泽尔迪亚 | 水平羽翼残影、垂直展翅，左墙双发有额外耗气 | 中场左向、极地风暴 |
| 刃零 | 横向突进、升空、冲刺双刃斩 | 交替双发漏招与敌人接触时机、忍法妖火 |
| 异形兽 | 水平弧光和背部长刺 | 快速动作需密集采样，持雷分支 |
| 机器人 | 水平拳影、空中扫击 | 冲刺命中后超必杀 |
| 塔鲁克斯 | 火焰飞踢；空场垂直技只看到翻滚 | 第一招贴身命中、满气抓投、棍技 |
| 吉鲁利安 | 腾空踢和火焰柱 | 踢击次数与三连袭改 |
| 胧天明 | 鞭击、升空腕刃 | 拉人和挑起需实际命中 |
| 黑骑士 | 红色冲肘残影和上翻踢 | 地面与空中红莲乱舞 |

构建 16 的 close 组是读档后额外等待 930 ms 再尝试八人 super。敌人未必已在命中位置。speed2 组把四人的方向保持时长改为 2 帧。没有确认超必杀特效。普通拳、上挑和敌人接近不能据此通过。281 条基础映射的输入记录与本次画面验收分别统计。

## 复测方法

先按[八角色准备说明](GUARDIANS_ROSTER.md)启动游戏并暂停。以下命令会读档，未保存的进度会丢失。保持游戏独占前台，截图包含整块屏幕。使用带 Pillow 的 Python 环境。普通模式不依赖手机录屏或额外工具。每次更换 APK、新会话或更换档位条件时换一个输出目录。

```powershell
$serial = '<IP:端口>'
python scripts/guardian_motion.py --serial $serial --slots 3 4 6 7 10 11 13 14 15 --opposite --output device-assets/matrix
python scripts/guardian_sheet.py device-assets/matrix '14-*' device-assets/rou.jpg
python scripts/audit_guardian_motion.py device-assets/matrix device-assets/matrix-review.json
```

密集采样适用于本机 2400×1080 RGBA 横屏。先编译仓库中的独立 Java 工具，在手机 shell 下把截图缩到 800×360 后传回电脑。工具不在 APK 内，不需要安装服务。其他分辨率需重新校准色块和裁剪。普通截图模式也能使用，采样间隔较大。

```powershell
$sdk = $env:ANDROID_HOME
$lib = "$sdk/platforms/android-35/android.jar"
javac --release 11 -cp $lib -d .tools scripts/GuardianFrames.java
& "$sdk/build-tools/34.0.0/d8.bat" --min-api 29 --lib $lib --output .tools/guardianframes.jar .tools/GuardianFrames.class
adb -s $serial push .tools/guardianframes.jar /data/local/tmp/retromacro-frames-v1.jar
adb -s $serial shell chmod 444 /data/local/tmp/retromacro-frames-v1.jar
python scripts/guardian_motion.py --serial $serial --slots 10 --opposite --dense --cases R2 R2+R2 --trials 2 --output device-assets/robot-retry
python scripts/guardian_motion.py --serial $serial --slots 4 3 7 10 11 13 15 --opposite --dense --output device-assets/final-q
python scripts/guardian_motion.py --serial $serial --slots 11 10 14 15 3 6 7 13 --approach-ms 850 --cases super --dense --output device-assets/advance
python scripts/guardian_motion.py --serial $serial --slots 11 --approach-ms 625 --cases R2 super wheel --dense --output device-assets/grab11
python scripts/guardian_motion.py --serial $serial --slots 14 6 --opposite --dense --output device-assets/rearm
python scripts/guardian_motion.py --serial $serial --slots 14 --cases L1 L1+L1 --dense --trials 2 --output device-assets/rearm-f
python scripts/guardian_motion.py --serial $serial --slots 3 6 7 10 11 13 14 15 --lead-ms 930 --cases super --dense --output device-assets/close
python scripts/guardian_motion.py --serial $serial --slots 3 6 7 13 --cases super --super-frames 2 --dense --output device-assets/speed2
```

--super-frames 只用于 debug 的 super 诊断，保留冲刺与命中准备，调整按住攻击期间各方向的帧数。--approach-ms 在右向档先向右步行，--lead-ms 再等待指定毫秒数。应逐帧检查走位后角色是否抓到敌人。相同参数再次执行会跳过已写完的样本，失败复测另建目录。
