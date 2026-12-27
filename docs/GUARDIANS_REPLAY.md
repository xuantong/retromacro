# 《电精2》存档回放与交接

## m1l 单发验收

构建 13，代码 b8565f2，开启泽尔迪亚连续施放。按[汇总](../acceptance/guardians-single-m1l.json)核对同一会话下 120 份输入报告和 120 张截图，逐张确认招式。四组均通过固定存档的单发门槛。

| 动作 | 朝左 | 朝右 | 最大输入晚点 |
|---|---|---|---|
| LB 螺旋奔袭 | 30/30 | 30/30 | 1.109 ms |
| RT 羽翼折 | 30/30 | 30/30 | 4.282 ms |

固定实际朝向，故意反转 LB 方向顺序。左 3 次、右 3 次的输入均完成，但 420 ms 采样点均未见螺旋奔袭，角色留在原位。实战若角色和 FOLLOW_INPUT 估计不一致，优先核查这一点。当前无法直接观测游戏朝向。该对照不能证明受击、锁向、跨设备时同样有效。

取消试验中两次 LB 请求相隔约 192 ms。第一招完成，等待期间发出取消，第二次报告 CANCELLED_BEFORE_PREPARATION，无第二组注入。结束后游戏暂停，槽位回到 0，原档 SHA-256 未变。手机保留测试槽 2/3/4、FOLLOW_INPUT 和已开启的实验开关。

## 已建立的对照

OnePlus 8T KB2000，Android 14，Shizuku shell UID 2000，RetroArch 1.22.2_GIT，MAME 2003-Plus a60dad8，正常速度，音频同步开、视频同步关、线程视频开、输入轮询 2，关闭预运行与倒带。Classic / RetroPad 输入，键盘设备 1，B=z，左右上下为方向键。核心覆盖文件仅设置触摸布局和倒带，未发现该核心的 remap。使用 debug 广播，不需要接手柄。

ROM 为 grdians.zip，SHA-256 为 `697119db6699304e91ea8c3ef23ad72cf94c3ee3f5fbee675af7de5fd215ef12`。手机存档目录为 RetroArch/states/MAME 2003-Plus，0 号为既有贴身战斗存档。测试时只读加载，不要覆盖原档。

| 槽位 | 画面与用途 | SHA-256 |
|---|---|---|
| 2 | 泽尔迪亚第一关开场跑入，重建场景用 | `915515dbffcde15ae4260d44af1223cf8daea8a07eadf0912ae768b192dd1eaf` |
| 3 | 计时 39，底部第一组油桶左侧，未接敌，面向右 | `13db563c35e89b26c4249928208ec208307aedc48fb2972a41f8a7854629684a` |
| 4 | 同一位置稍后，左下短按后回中，面向左 | `7ba1c6710b86cf567ea00475507103596028f94806eef359285c6aa49263c40c` |

换电脑可直接使用同一手机的槽位。换手机需自行建立同类场景，核对生命、能量、敌人位置和朝向，记录新校验值。两档存在时间差，向右会接近敌人，向左会撞墙，不能仅按成功率差异归因朝向。

## 复跑

1. 安装 debug 包，确认 Shizuku 已绑定。启动对应核心和游戏，选择已有测试槽位，关闭快捷菜单并在游戏画面暂停。脚本要求 UDP 55355、手机 shell 支持 nc 与 timeout，且可通过 run-as 读取 debug 报告。暂停和读档会丢弃当前未保存进度。
2. 在 PowerShell 填入当前无线 ADB 地址，使用从未创建的输出目录。连按测试先在应用中开启「泽尔迪亚连续施放」。单发基线可关闭。保存截图期间请保持游戏在前台。
3. 若脚本因状态不符中断，先检查暂停、前台、游戏和槽位，保留失败记录。只对尚未触发的次数补采。不要将游戏失败样本删除重跑。

```powershell
$serial = '<手机地址:端口>'
$common = @('--adb','adb','--serial',$serial,'--slot','3','--facing','RIGHT','--sha256','13db563c35e89b26c4249928208ec208307aedc48fb2972a41f8a7854629684a')
python scripts/replay_guardians.py @common --trigger L1 --trials 30 --output device-assets/right-single
python scripts/replay_guardians.py @common --trigger L1 --intervals 0 100 250 500 750 1000 1500 --capture-ms 450 --output device-assets/right-lb
python scripts/replay_guardians.py @common --trigger R2 --intervals 0 100 250 500 750 1000 1500 --capture-ms 550 --output device-assets/right-rt
```

朝左需一起换为槽位 4、LEFT 和对应摘要。朝向参数只改变宏的方向，角色朝向取决于存档。0 代表单发对照，其余数字是两次广播的目标间隔。查看 summary.json 的 triggerGapMs 和 injectionGapMs 区分实际请求间隔与注入起始间隔。后者取自应用调用 Binder 前的时钟，不是模拟器帧计数。每次回放后脚本暂停、保存截图和独立输入报告，退出恢复原朝向偏好。无论退出码如何，脚本都不自行判定出招。

## 视觉判据与审计

LB 看水平冲刺、伸臂方向与紫色翼残影，RT 看羽翼上挑与腾空。普通攻击、受击、仅残留特效和被遮挡到无法判断的画面不能记成功。连按需要与单发动作结束时间对照，两个输入报告和一张末帧只能作为探索性证据，要正式确认双发需保存两次独立动作的画面或连续录像。

对单发批次，在输出目录按 [环境模板](../acceptance/environment.example.json) 填写 environment.json，另建 review.json 数组，每张图按顺序填一条 [观察记录](../acceptance/observation.example.json)，evidenceFile 填 001.png 等，另加 frameSha256 绑定逐张审阅的原图。使用 `python scripts/verify_guardians_batch.py device-assets/right-single` 检查 30 组报告、观察、朝向、按键顺序及图片摘要。工具只校验记录，不识别画面。原图、手机信息与存档留在本机，Git 只提交汇总与复跑方法。

## 已有结果

- 0098311 / m1j，泽尔迪亚固定朝向 LB 单发。左 30/30，右 30/30，逐张检查水平冲刺与残影，两个批次均通过审计。最大输入晚点左 5.043 ms，右 7.616 ms。右侧第 23 次触发前读档后仍暂停，保留原 22 次并在相同会话、存档下补齐 8 次。此结论限定在该版本、存档与广播路径。
- m1j 朝左连续 LB 的实际请求间隔约 199、349、602、863 ms 时，第二组输入已完成，截图仍在第一招动作中。m1k 试验 1.5 秒起始间隔，朝右冲入敌群，第二次采样出现受击。由此缩短 LB 窗口。RT 单独测试，不沿用 LB 时长。
- m1l 实验开关默认关闭。本机测试时已开启。等待窗口从上一招调用后端前开始计算，同一按键 LB 1200 ms、RT 1000 ms。只保留最新待执行请求，切换动作不套用上一动作的等待时间。期间允许方向输入，执行前重新读取朝向估计、前台与游戏状态。切出、取消或设备移除会使旧请求失效。等待不会判断受击、生命或游戏内部帧。
- [m1l 连按实测](../acceptance/guardians-repeat-m1l.json)含两侧、两招的 100/250/500/750/1000/1500 毫秒目标间隔，另有四组快速双按关键帧，共 28 组、56 份输入报告通过。约 100 毫秒快速双按的关键帧组，LB 实际起始间隔左 1233、右 1235 ms，RT 左 1039、右 1034 ms。可见水平冲刺或羽翼腾空在后段再次出现。截屏采样稀疏，尤其靠墙受遮挡，不能据此推算双发稳定率或认定每次都有两招。
- 复跑关键帧可加 `--intervals 100 --frames`，每次尝试多取四张 PNG，慢速设备可能重复末帧。命令通过 ADB 捕获屏幕，保持游戏前台并避免通知露出个人信息。此机 screenrecord 连帮助命令也异常退出。正式双发验收需逐段确认起手、收招与再起手。
- 可先运行 `python scripts/verify_guardians_batch.py device-assets/right-single --prepare-review` 创建默认未核验的 review.json，不覆盖已有观察。填写独立观察后去掉该参数执行审计。
## 跨批次核对

四组在同一应用会话中完成后，运行以下命令。汇总只包含构建信息、存档与本地观察文件摘要、例数和最大晚点。复查图像仍需原始证据。审计不会把其他设备、会话、重复请求或反向对照拼到同一组。

```powershell
python scripts/summarize_guardians.py device-assets/review-lb-R device-assets/review-rt-R device-assets/review-lb-L device-assets/review-rt-L
```

反向对照保持存档与 `--facing` 描述的实际朝向一致，另加 `--opposite`。例如槽 3 用 `--facing RIGHT --opposite --trigger L1 --trials 3 --capture-ms 420`。脚本仅翻转要发送的横向顺序，标记单独的对照用例，不能计入正向通过数。
