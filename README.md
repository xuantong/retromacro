# RetroMacro｜把街机招式放到手柄肩键上

用 Android 手机玩 RetroArch，想让《名将》的队长冲刺喷火，或给《惩罚者》留一个跳投手雷键？**选好招式，按一下肩键就能发出整套指令。** 切换游戏时自动换布局，喜欢的配置可以用一行短码分享。

**8 款内置游戏** · **6 款支持分享码** · Android 11+ · MIT 开源

[安装与排错](docs/INSTALL.md) · [查看六款配置](docs/ARCADE_PACK.md) · [电精2 八角色](docs/GUARDIANS_ROSTER.md) · [提交你常用的招式](CONTRIBUTING.md)

| 《电精2》手柄连击 | 《街头霸王Ⅱ》波动拳 |
|:---:|:---:|
| ![GameSir X5 Lite 触发连击](docs/images/grdians-physical-rb.png) | ![波动拳实测画面](docs/images/sf2-forward.png) |

## 先试一局

**当前为 0.3.1 源码试用版，尚未发布正式签名 APK。** 有开发环境可按[构建说明](docs/BUILD.md)生成测试包。已有测试包的玩家从下面开始。

1. 安装 [RetroArch Android 64 位版](https://www.retroarch.com/?page=platforms)，选 MAME 2003-Plus 核心，打开网络命令，端口保留 55355。
2. 按 [Shizuku 启动指南](https://shizuku.rikka.app/zh-hans/guide/setup/)启动服务。Android 11 及以上可用无线调试，无需 Root。
3. 打开 RetroMacro，跟随首页提示连接 Shizuku、启用「RetroMacro 手柄宏」。程序自动读取键位。
4. 用自己的游戏文件加载《恐龙快打》原版 `dino.zip`，进入可操作画面后轻按 **RB** 试连打。切到其他支持的游戏，无需手动切换配置。

首次使用遇到问题？查看[安装检查表](docs/INSTALL.md)。方向转发需要 Android 14 及以上。游戏中的动作、命中和连段取决于角色、时机与距离。

## 选游戏，抄一条分享码

下面六款默认 **RB 连打、LT 双键解围**。解围可能耗血。LB 和 RT 留给每款游戏的特色动作，四键都可改绑。六款配置已做输入序列测试，游戏内效果仍需逐招验证。

| 游戏 | LB | RT | 默认分享码 |
|---|---|---|---|
| 恐龙快打 | 下上必杀 | 冲刺攻击 | `RM1/dino/rise/combo/escape/rush` |
| 名将 | 冲刺跳攻 | 冲刺攻击 | `RM1/captcomm/cannon/combo/escape/rush` |
| 惩罚者 | 下上必杀 | 前跳攻击 | `RM1/punisher/rise/combo/escape/fly` |
| 快打旋风 | 空中下击 | 前跳攻击 | `RM1/ffight/drop/combo/escape/fly` |
| 三国志Ⅱ · 赤壁之战 | 下上必杀 | 前跳攻击 | `RM1/wof/rise/combo/escape/fly` |
| 圆桌骑士 | 重斩 | 格挡 | `RM1/knights/heavy/combo/escape/block` |

例如，把《惩罚者》的 RT 换成跳投手雷，复制下面这行分享码。

```text
RM1/punisher/rise/combo/escape/bomb
```

在 **粘贴分享码 → 预览 → 保存** 确认游戏和按键。手雷会消耗库存。也可以进入「热门街机 · 修改或分享四肩键」，换招后点「复制分享码」。短码只引用内置动作，保存仅修改这款游戏。

## 还有两款实测游戏

- **《电精2》** 支持八名角色独立改键。默认 LB 水平必杀、RT 垂直必杀、RB 连打、LT 保险。在同一台手机上，36 组双发有 32 组看清两段动作。[查看实测结果和未通过项](docs/GUARDIANS_MOTION.md)
- **《街头霸王Ⅱ》** 用 FBNeo 加载 `sf2.zip`。RB 发右向波动拳，LB 发左向波动拳。此配置用于方向测试，可能占用原来的格斗按键。[查看按键记录](docs/PROJECT_NOTES.md)

## 帮下一位玩家少试几次

欢迎在 [GitHub](https://github.com/xuantong/retromacro/issues) 或 [Gitee](https://gitee.com/xuantong11607/retromacro/issues) 留下 **游戏名、角色、分享码和实际效果**。如果只出了普通攻击，请补充朝向和是否连续按键。无需上传 ROM 或存档。

[参与开发](CONTRIBUTING.md) · [开发路线图](docs/ROADMAP.md) · [验收基线](docs/ACCEPTANCE_BASELINE.md) · [历史测试](docs/PROJECT_NOTES.md)

仅用于单机或允许自动输入的场景。启用后，RetroArch 前台的肩键会被占用，包括原有快进和慢动作快捷键。代码采用 [MIT 许可](LICENSE)，游戏和商标归各自权利人所有。本仓库不提供 ROM、模拟器核心或游戏存档。
