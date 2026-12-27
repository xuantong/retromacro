# 参与 RetroMacro

优先解决按键较少的横板过关游戏，贡献单位是带适用条件和验证证据的动作配置。请先阅读 [验收基线](docs/ACCEPTANCE_BASELINE.md)和 [配置复用边界](docs/CONFIG_COMPATIBILITY.md)。

## 报告问题

请提供应用版本、手机/系统、手柄、RetroArch/核心/ROM 标识、角色、朝向、触发键、连续按键节奏、失败表现与复现步骤。尤其区分：触发被拒绝、输入报告失败、输入完成但游戏只出普通攻击、角色状态不允许施放。

可运行 `scripts/collect-device-diagnostics.ps1` 保存只读诊断。原始数据在忽略目录 `device-assets/`；分享前检查地址、个人路径和配置。不需要上传 ROM、核心或游戏存档。

## 贡献配置

当前 App 仍使用 Kotlin 内置 profile，**尚不能直接导入外部 JSON**。可以提交现有数据模型的 PR，或提交用于转换适配器的真实宏样本及格式说明。样本须说明来源和可再分发许可，不能把未确认的网络出招表直接标成已验证宏。

每项动作说明：游戏与角色、核心/布局、逻辑按钮、输入帧序列、相对或绝对方向、资源/状态前提、可用连发节奏，以及 draft / input-verified / move-verified / portable-verified 状态和证据。

手机键位和个人手柄绑定属于设备层。不要把某台手机上的 z/x/a 或某款手柄的 RB 当成所有用户的通用游戏按钮。未实现的循环、提前取消、Lua 行为或模拟轴转换必须明确拒绝，不能省略后当作转换成功。

## 验证

```bash
./gradlew :core:test :app:assembleDebug :app:lintDebug :app:assembleRelease
python -m unittest discover -s scripts -p 'test_*.py' -v
```

JDK 17、Android SDK 35、Build Tools 34.0.0。Windows 使用 `gradlew.bat`。软件测试和 CI 不需要实体手柄；游戏施放验证需要固定的本地游戏条件和独立观察记录。没有这些证据，配置保持 input-verified 或 draft。

GitHub Actions 工作流只覆盖软件及输入模型关卡，不会自动产生“游戏内稳定出招”的结论。正式发布签名不使用仓库里的 debug keystore。
