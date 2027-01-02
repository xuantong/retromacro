# RetroMacro｜把街机招式放到手柄肩键上

用 Android 手机玩 RetroArch，想让《名将》的队长冲刺喷火，或给《惩罚者》留一个跳投手雷键？**选好招式，按一下肩键就能发出整套指令。** 切换游戏时自动换布局，喜欢的配置可以用一行短码分享。

**8 款内置游戏** · **6 款支持分享码** · Android 11+ · MIT 开源

[安装与排错](docs/INSTALL.md) · [查看六款配置](docs/ARCADE_PACK.md) · [赤壁之战五武将](docs/WOF.md) · [电精2 八角色](docs/GUARDIANS_ROSTER.md) · [提交你常用的招式](CONTRIBUTING.md)

| 《电精2》手柄连击 | 《街头霸王Ⅱ》波动拳 |
|:---:|:---:|
| ![GameSir X5 Lite 触发连击](docs/images/grdians-physical-rb.png) | ![波动拳实测画面](docs/images/sf2-forward.png) |

## 先试一局

**当前为 0.3.7 源码试用版，尚未发布正式签名 APK。** 有开发环境可按[构建说明](docs/BUILD.md)生成测试包。已有测试包的玩家从下面开始。

1. 安装 [RetroArch Android 64 位版](https://www.retroarch.com/?page=platforms)，选 MAME 2003-Plus 核心，打开网络命令，端口保留 55355。
2. 按 [Shizuku 启动指南](https://shizuku.rikka.app/zh-hans/guide/setup/)启动服务。Android 11 及以上可用无线调试，无需 Root。
3. 打开 RetroMacro，跟随首页提示连接 Shizuku、启用「RetroMacro 手柄宏」。程序自动读取键位。
4. 接上手柄，在首页按 **RB**，确认显示「已收到 RB」。**游戏已经开着？直接切回 RetroArch。** 也可以先开 RetroMacro，再到 RetroArch 加载游戏。识别后会显示游戏名和 RB、RT 绑定。进入可操作画面后按 **RB** 试必杀、**LB** 试连打。无需先编辑按键或导入分享码。

**《三国志Ⅱ》游戏内改键（Android 14+）** 松开其他键，右摇杆向上推到底保持 1 秒。游戏暂停后，用十字键选武将和方案，按肩键挑招，A 确定，选底部「保存」启用。B 返回或放弃修改。[面板操作与验收](docs/WOF.md#游戏内配置面板)

快速开始会检查手机 `ROMs/mame2003_plus` 目录的七款街机 ZIP。其他目录可直接在 RetroArch 中加载。若无障碍开关已开却提示未运行，请关闭再开启「RetroMacro 手柄宏」。[查看重连和电脑辅助启动方法](docs/INSTALL.md)

**插上 USB 手柄后 A/B 正常，方向和肩键却失效？** 先看 Shizuku 是否仍在运行。建议先接手柄，再用无线调试启动 Shizuku。服务断开时 RetroMacro 会停止接管摇杆，方向由模拟器处理。恢复连接后会自动重新识别前台游戏。

首次使用遇到问题？查看[安装检查表](docs/INSTALL.md)。方向转发需要 Android 14 及以上。游戏中的动作、命中和连段取决于角色、时机与距离。

## 选游戏，抄一条分享码

左手掌方向，右手放招。**RB、RT** 优先放需要快速换向或衔接的招式。《三国志Ⅱ》黄忠预设的 **LB** 为三发连珠箭，通用布局用 **LB** 连按四次攻击，**LT** 同按攻击和跳跃解围，可能耗血。四键都可改绑。六款配置已做输入序列测试，游戏内效果仍需逐招验证。

| 游戏 | RB | RT | 默认分享码 |
|---|---|---|---|
| 恐龙快打 | 下上必杀 | 冲刺攻击 | `RM1/dino/combo/rise/escape/rush` |
| 名将 | 冲刺跳攻（队长喷火） | 冲刺攻击 | `RM1/captcomm/combo/cannon/escape/rush` |
| 惩罚者 | 下上必杀 | 三拳接反摔 | `RM1/punisher/combo/rise/escape/backthrow` |
| 快打旋风 | 两拳接上摔 | 空中下击（角色限定） | `RM1/ffight/combo/throwup/escape/drop` |
| 三国志Ⅱ · 赤壁之战 | 下上必杀 | 冲撞接下上杀（赵云、黄忠） | `RM1/wof/combo/rise/escape/tacklerise` |
| 圆桌骑士 | 重斩 | 格挡 | `RM1/knights/combo/heavy/escape/block` |

**《赤壁之战》可以按武将换招。** 在「热门街机 · 修改或分享四肩键」选三国志Ⅱ，点武将后保存。关羽、张飞、赵云、黄忠、魏延各有一套独立按键，通用布局也会保留。[看五人配置与实机结果](docs/WOF.md)

**想自己把握出招时机？** 复制下面这行，RT 单独出下杀（↓＋跳冲撞），RB 出下上杀（↓、↑＋攻）。[查看马战、抓人和赵云空擒配置](docs/ARCADE_PACK.md)

```text
RM1/wof/combo/rise/escape/tackle
```

在 **粘贴分享码 → 预览 → 保存** 确认游戏和按键。升级会保留已保存的布局。想用新版按键，请在对应游戏点「恢复默认按键」再保存。也可以进入「热门街机 · 修改或分享四肩键」，换招后点「复制分享码」。短码只引用内置动作，保存仅修改这款游戏。

## 还有两款实测游戏

- **《电精2》** 支持八名角色独立改键。默认 RB 水平必杀、RT 垂直必杀、LB 连打、LT 保险。在同一台手机上，36 组双发有 32 组看清两段动作。[查看实测结果和未通过项](docs/GUARDIANS_MOTION.md)
- **《街头霸王Ⅱ》** 用 FBNeo 加载 `sf2.zip`。RB 发右向波动拳，RT 发左向波动拳（兼容 LB）。此配置用于方向测试，可能占用原来的格斗按键。[查看按键记录](docs/PROJECT_NOTES.md)

## 帮下一位玩家少试几次

欢迎在 [GitHub](https://github.com/xuantong/retromacro/issues) 或 [Gitee](https://gitee.com/xuantong11607/retromacro/issues) 留下 **游戏名、角色、分享码和实际效果**。如果只出了普通攻击，请补充朝向和是否连续按键。无需上传 ROM 或存档。

[参与开发](CONTRIBUTING.md) · [开发路线图](docs/ROADMAP.md) · [验收基线](docs/ACCEPTANCE_BASELINE.md) · [历史测试](docs/PROJECT_NOTES.md)

仅用于单机或允许自动输入的场景。启用后，RetroArch 前台的肩键会被占用，包括原有快进和慢动作快捷键。代码采用 [MIT 许可](LICENSE)，游戏和商标归各自权利人所有。本仓库不提供 ROM、模拟器核心或游戏存档。
