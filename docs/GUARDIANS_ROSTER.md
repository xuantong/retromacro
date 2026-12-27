# 《电精2》八角色配置与真机复测

## 在手机上使用

在 RetroMacro 的「内置宏 profile」中点「电精2 · 角色与按键」，选游戏里实际使用的角色，再点 LB、RB、LT 或 RT，把列表中的任一动作分配给该键。每位角色单独保存，重新选人可切回自己的布局。角色选择只改变宏，游戏中的角色仍由玩家选择。X5 Lite 不需要有可按下的摇杆才能用大保险或超必杀，直接改绑肩键即可。注意大保险耗血，挑衅会发送 Start。

默认 LB 水平必杀，RT 垂直必杀，RB 原地连拳，LT 双键保险。L3 默认前冲，R3 默认大保险。选回默认动作即可恢复。连按实验开关控制两种必杀技，其他动作不会按此间隔排队。

## 动作范围

[帧表](../profiles/guardians.tsv)按角色列出所有可绑定项。281 条包含重复的通用动作、同一输入在不同前提下的用途和连段变体。动作条数不能当作互不相同的必杀技数量。招式名称和前提参考 [3DM 出招表](https://www.3dmgame.com/gl/3774348.html)、[天幻网玩家整理](https://www.ffsky.com/article/bc0_a13900.aspx)和游戏选人画面。帧数与衔接由本项目编排。名称未确定的招式按动作描述，资料中的命中追加按固定时间尝试，程序无法确认命中或自动选择分支。

| 游戏角色 | 条目 | 水平 / 垂直必杀 | 特色动作举例 | 右向测试槽 |
|---|---:|---|---|---:|
| Zeldia 泽尔迪亚 | 35 | 螺旋奔袭 / 羽翼折 | 极地风暴、飞爪、滑翔、浮空、剑技 | 3 |
| Jinrei 刃零 | 34 | 天龙牙 / 光环对空 | 忍法妖火、双刃斩、翻越、蹬墙 | 6 |
| Skullbyule 异形兽 | 37 | 蜂刃 / 背刺 | 蜂刺、倒地追加、改装雷、空中大保险 | 7 |
| P.BELVA 机器人 | 34 | 音速拳 / 升空扫击 | 超音速拳、二级跳、下扫、坐击 | 10 |
| Tulks 塔鲁克斯 | 36 | 火焰屐 / 暴力摔投 | 近身搓背、炼狱火轮、电击、钻击 | 11 |
| Girulian 吉鲁利安 | 34 | 烈脚三连袭 / 火烈弹 | 三连袭改、浮空移动、追踢、剑技 | 13 |
| Rou 胧天明 | 35 | 雷霆鞭袭 / 腕电斩 | 夺命追魂斩、集气、鞭电、鞭拉、鞭挑 | 14 |
| Kurokishi 黑骑士 | 36 | 红莲肘 / 通天碎 | 地面及空中红莲乱舞、蹬墙、挑衅 | 15 |

帧表的 steps 每段为「延迟帧数,持续帧数,同时按住的 RetroPad 键」，分号分隔步骤。空输入为回中，非零延迟会先释放。B 为攻击、A 为跳跃、Y 为射击，relative=true 时朝左镜像。表内是基础序列，自动模式的水平必杀会另外追加反向 5 帧、仅保留攻击 2 帧。APK 从 [Kotlin 动作定义](../core/src/main/kotlin/retromacro/core/GuardianMoves.kt)构建。TSV 是导出物，目前不支持 App 直接导入。

## 连按与自动朝向

- FOLLOW_INPUT 优先按最近横向输入推测。单次攻击按住期间依次输入后、前、后，使左右两种顺序都出现。该策略只用于 universal_special_lr。固定 LEFT/RIGHT 继续用原来的后、前两段。其他有方向的动作按估计或固定方向镜像，不会自动读取角色朝向。
- 快速连续按任意两个水平或垂直必杀，按前一招开始时间计算间隔。水平 1200 ms、垂直 1000 ms。等待过程中恢复方向转发，最新请求替代等待中的旧请求，执行前再次核对前台和游戏。换键依旧按动作计算。两个等待值来自泽尔迪亚开场样本，其他角色暂用相同试验值。受击、抓投、离地、无能量等状态仍可能拒绝出招。
- 实际手柄操作还需覆盖按住方向、等待中转身、断开与恢复。日常复跑可用无线 ADB，实体测试另约时间。

## 复跑

设备准备详见[旧版单发基线与存档操作](GUARDIANS_REPLAY.md)。本机 0 号旧档保留，5 号为选人画面，4 号为泽尔迪亚左向，其余角色见上表。8、9、12 为选人路径探索产生的重复档，不纳入结果。脚本不写入存档，不分发游戏或状态文件。换设备需自行准备对应角色的开场档并复制修改[槽位与摘要清单](../acceptance/guardian-states.json)，通过 --fixtures 指定本地文件。换电脑继续使用原手机可沿用原摘要。脚本会读档，未保存的游戏进度会丢失。

1. 安装 debug APK，选择 FOLLOW_INPUT，启用 Shizuku，打开对应核心、ROM 并在游戏画面暂停。不要停在菜单。截图会记录屏幕内容，测试时只保留游戏在前台。
2. 使用下列命令。示例中的 adb 需在 PATH 中，也可传 --adb 指定。输出目录需未创建。脚本只向 debug 接收器提交本次角色和动作，不改玩家保存的按键布局。
3. 中断后确认游戏已暂停，再用相同参数加 --resume 继续。跨版本、跨应用会话或换档应使用新目录。执行后检查结果文件与图片，退出码为零仅说明输入验收成功。

```powershell
.\gradlew.bat :core:test :core:guardianCatalog :app:assembleDebug
python -m unittest discover -s scripts
$serial = '<手机IP:端口>'
python scripts/replay_guardian_catalog.py --serial $serial --slots 15 14 13 11 10 7 6 3 --output device-assets/catalog-n
python scripts/audit_guardian_catalog.py device-assets/catalog-n
python scripts/replay_guardian_catalog.py --serial $serial --slots 15 14 13 11 10 7 6 4 3 --moves universal_special_lr --estimate opposite --trials 2 --output device-assets/wrong-estimate
python scripts/audit_guardian_catalog.py device-assets/wrong-estimate --sample
```

全量审计按独立帧表还原每个按键的预期时间、按下与释放，核对截图摘要、请求去重、同一版本和会话、角色、动作、镜像以及注入报告。--sample 只核对采集到的子集。--estimate opposite 模拟与存档实际朝向相反的最后输入，与强制固定反方向的 --opposite 对照不同。--capture-ms 可指定更晚的观察点。

## 证据边界

开场档只适合验证空闲状态。抓住后、持武器、满气、低气、墙边、倒地、冲刺命中和空中追加需要另建前置档。未触发专属动画、只看到普通攻击、特效遮挡或缺少条件时保持未确认。普通动作与条件技即使输入相同也分别保留标签。更换角色、版本或按键后，之前的 30 次单发结论不能直接沿用。
