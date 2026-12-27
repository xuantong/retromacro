# 验收基线 v1：输入执行不等于稳定出招

用户实测仍存在连续施放失败、朝向影响技能和映射不足。本基线替代“注入无错误即可认定宏稳定”的口径。

机器可读用例见 [baseline-v1.json](../acceptance/baseline-v1.json)。当前状态为**基线已定义，稳定施放与跨设备验收未通过**，不能把历史截图或本轮输入日志升级为已经通过这些关卡。

## 五层证据

| 层级 | 验证什么 | 通过条件 | 不能推出什么 |
|---|---|---|---|
| L0 配置 | 匹配、绑定、按键语义、帧序列 | 编译结果与声明一致；输入完整配对 | Android 或游戏已收到 |
| L1 执行器 | 取消、晚点、失败释放、重触发准入 | 可控时钟/假后端测试通过；晚点不挤压补发 | 真机能以相同时序交付 |
| L2 设备输入 | 真实按键码/轴、后端接收、逐事件时间 | 完整事件数、配对释放、无超时/注入失败 | 角色施放了指定招式 |
| L3 游戏招式 | 同一条件下是否识别并成功施放 | 固定存档、角色、朝向、资源；逐次独立证据 | 所有角色、所有设备都稳定 |
| L4 迁移 | 换设备/核心/映射后的行为 | 重新校准并重复 L0–L3，至少两台设备才能声明迁移验证 | 任意 Android/手柄都兼容 |

`COMPLETED_INPUT` 仅表示本次输入时间表完整且注入调用被接受。每份报告明确写 `gameResult=UNVERIFIED`。Android 的异步注入返回值不证明应用消费了事件；真实模拟器的帧采样仍须用 L3 验证。

## 当前已定位与待定位

1. 旧代码忙碌时直接丢弃后续按键：已替换为“一个执行中 + 一个最新待执行”的有界策略。新的请求可替换旧待执行请求，日志记录 `QUEUED` / `REPLACED_PENDING`；等待超过 1 秒则显式过期，切游戏或取消不重放旧任务。这是输入准入策略，不等于游戏动画允许连发。
2. 旧《电精2》左右宏是绝对 `←→`：现加入相对朝向模式，朝右时后→前为左→右，朝左时相反。可固定 LEFT/RIGHT；FOLLOW_INPUT 只是最近横向输入的估计，不读取角色真实朝向。该修正仍待左右朝向的游戏招式对照验收。
3. 旧执行器会追赶过期时间表：可控时钟已复现这种风险，新执行器晚点达到一个声明帧周期时停止并释放，不把错过的 DOWN/UP 挤成补发事件。
4. 原来每次触发重新读取约 130KB 配置：现进入 RetroArch/重连/手动刷新时加载，触发复用快照。覆盖配置和 remap 的运行时有效值尚未解决，报告记录配置路径和实际使用键位。
5. 游戏内前置条件尚未逐项固定：攻击恢复时间、受击、能量、敌人距离、角色差异都可能造成“输入完成但没出招”。目前没有证据可以把这些全部归因为同一个时序错误，也不能靠随意加长 delay 宣布修复。

## 固定环境与存档

每个 L3 用例记录：应用版本、手机型号/系统指纹、控制器型号/VID/PID、RetroArch 与核心构建、ROM 标识/校验和、有效映射与覆盖配置、声明帧率及倍速/同步设置、角色、关卡、存档校验和、真实朝向、能量/生命、敌人状态、输入途径和 profile 版本。未知项写 UNKNOWN，不能默认为一致。

建立左右各一份独立的 idle 测试存档。存档须在入场动画、攻击、受击、跳跃都结束后建立。加载后查询 PLAYING，再确认画面和控制状态；不要把加载、暂停和触发塞进固定 sleep 链里。每次招式试验都从相同初态恢复，不能让前一次耗掉资源或打走敌人后继续比较。

ROM/核心/游戏存档及个人配置只在用户本地保留，仓库只记录模板、元数据和校验值。校验值用于复现实验，不分发游戏内容。

## 稳定施放矩阵

先以《电精2》Zeldia 为基准，验证 LB、RT、RB、LT。其他角色保持待验证，不以“全员共通输入”的资料结论替代逐角色结果。

- 单次：每个动作、每个朝向 30 次，要求该固定用例 30/30 有明确招式证据。只代表该样本用例通过，不表示普遍成功概率。
- 连续：分开测试“快速重复输入”和“游戏恢复后重复施放”。前者按 100/250/500ms 记录准入、替换、过期和释放；后者按 750/1000/1500ms 测量实际出招，由结果确定每个动作的可用节奏，不能假定它们有相同恢复时间。
- 朝向：固定 LEFT/RIGHT 验证相对输入，随后才测试 FOLLOW_INPUT。移动中、转身后、背对敌人分别记结果，不能混在一起统计。
- 状态：idle、按住方向、攻击恢复、受击、资源不足各自有预期。资源不足等可以定义为不支持施放，但必须明确，不能把未知失败偷偷排除出样本。
- 释放：宏期间保持方向、执行中切应用、长按方向拔线、服务死亡、权限撤销、暂停/换 ROM。确认无残留；清理失败必须可见。
- 映射：更改方向/动作键、禁用某键、不同手柄触发码、多个控制器；禁用键必须拒绝，不能静默回到猜测的默认值。

当前还没有采齐上述 L3/L4 样本，不能标为已完成。

## 自动工具

核心用例与宿主报告校验：

```powershell
.\gradlew.bat :core:test :app:assembleDebug :app:lintDebug
python -m unittest discover -s scripts -p 'test_*.py' -v
```

手机加载目标游戏且在前台后，可在没有实体手柄的情况下采样 L2。脚本不会加载或重置游戏存档，所以这些自动样本默认不能作为 L3：

```powershell
python scripts/run_input_baseline.py --adb <adb.exe> --serial <IP:端口> `
  --case-id guardians-special-lr-idle --expected-profile mame:grdians `
  --expected-action universal_special_lr --trigger L1 --facing RIGHT --trials 5
```

每次保存独立的 `trial-NNN.json`，核对目标 profile/action，通过会话 ID、请求 ID 和独立标签拒绝复用旧报告，最后恢复原朝向设置。输出在被 git 忽略的 `device-assets/`。结构化历史和触发准入日志由诊断脚本一并收集。

校验某份输入报告：

```powershell
python scripts/verify_execution_report.py <trial-001.json>
# 要求游戏级验收时，必须另附匹配 requestId/caseId 的人工或独立 oracle 观察
python scripts/verify_execution_report.py <trial-001.json> --require-game-success --observation <observation.json> --environment <environment.json>
```

[观察模板](../acceptance/observation.example.json) 默认 UNVERIFIED。确认招式后填写匹配的 sessionId/requestId/caseId、真实观察者、前置条件、朝向和证据文件；工具只检查这些记录关联是否完整，不会自行识别截图里的招式。没有这些记录时，游戏级校验必定失败。

同时填写本地 [环境模板](../acceptance/environment.example.json)。未填项/UNKNOWN、构建或会话不匹配、朝向/帧率/键位不一致均不能通过游戏级校验。控制器固件未知可明确保留 UNKNOWN，但不得据此宣称其他固件已测。单条记录通过仍不等于 30 次完整用例或跨设备关卡通过。

## 固定存档回放

见[泽尔迪亚回放、逐帧判据和进度](GUARDIANS_REPLAY.md)。m1j 的固定左右 LB 单发已达到单场景门槛。连续施放、其他动作和设备迁移独立验收。

## 早期输入样本

m1j 在 OnePlus 8T / Android 14 / Shizuku shell 后端、没有实体手柄在线时，完成左右各 3 次 LB 输入采样。朝右报告 `mirrorHorizontal=false`，朝左为 true；六次均 COMPLETED_INPUT，最大观测晚点约 2ms，清理失败为 0。三次快速 RB 触发中，中间请求被最新待执行请求替换，实际完成首尾两次，没有无限排队。以上全部仍为输入级证据，游戏招式结果 UNVERIFIED。

基线首次采样还复现了“实际前台为 RA、缓存窗口事件却是本应用”的误拦截。新增 Shizuku focused-task 元数据核对、前台状态定期协调和锁屏拦截后完成上述采样。该内部 API 只允许 shell/root UserService 调用；不兼容时拒绝宏并在诊断中报告，不回退为猜测的前台。

这些小样本不满足 30/30 游戏级门槛，也不代替实体肩键、受击/能量条件或跨设备测试。

新执行器的取消样本另记录 CANCELLED，包含成功的清理 UP，cleanupFailures=0；真实前台为桌面时返回 BLOCKED_FOREGROUND。59 个 JVM 测试与报告工具测试均为自动软件证据。GitHub Actions 工作流已添加并校验 YAML，线上 CI 状态需另行确认。

## 发布门槛

配置验证状态采用 draft → input-verified → move-verified → portable-verified，各级必须附证据和适用环境。单台设备输入成功的配置最多标 input-verified。故障修复按 L0–L4 的实际证据逐级升级，任何 UNKNOWN/PENDING 都不能算 PASS。
