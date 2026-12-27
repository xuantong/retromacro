# 六款街机游戏的四肩键配置

[默认分享码与按键表](../README.md) · [动作定义](../core/src/main/kotlin/retromacro/core/ArcadePack.kt)

1. 完成首页的 Shizuku、无障碍和 RetroArch 网络命令设置，选择 MAME 2003-Plus Classic Gamepad。确认 RetroPad B 是攻击、A 是跳跃。自定义过核心按键时先核实这两项。
2. 默认配置随 APK 安装。RetroArch 运行游戏时会按 mame 和 ROM 文件名匹配。只匹配分享码第二段所示的名字，如 dino.zip。改版、其他核心和其他文件名暂不自动套用。
3. 想换招时，在「热门街机 · 修改或分享四肩键」选游戏，点肩键选择动作，再保存。选择游戏只用于编辑，不会改变正在运行的游戏。「恢复默认按键」也需保存才会生效。
4. 「复制分享码」复制当前预览，即使还没保存也可以分享。「粘贴分享码」只接受单行短码。预览后确认游戏再保存，取消不会更改布局。

RM1 按游戏、LB、RB、LT、RT 的顺序引用内置动作。不能传脚本、任意事件、设备权限或 ROM。《电精2》角色配置和 SF2 暂不使用该格式。连打为单次按键序列，实际命中次数取决于距离和状态。冲刺、前跳、重斩和格挡按最近横向输入推测前后，亦可固定朝向。格挡只持续短时间。双键解围可能耗血，手雷需要库存。

## 验证范围

0.3.0 在 KB2000 上通过无线 ADB 输入惩罚者的手雷分享码，确认预览显示 RT 跳投手雷。保存后读取到 bomb，再从游戏列表恢复默认并保存，RT 回到 fly。《电精2》的朝向和连续施放设置保持原值。自动测试覆盖六款游戏精确匹配、每个肩键可选动作的分享码往返和左右朝向的按键序列。尚未验证这六款游戏内的实际施放效果。

## 招式参考

动作时长为本项目按 60 fps 编排的试用值。以下链接用于核对招式，实机效果待逐款确认。

- [恐龙快打](https://retroplayergame.com/zh-cn/guides/cadillacs-and-dinosaurs-walkthrough) 的下上攻击和冲刺。
- [名将](https://www.arcadequartermaster.com/captcomm_characters.html) 的冲刺与冲刺跳攻，队长喷火，其他角色动作不同。
- [惩罚者官方说明](https://game.capcom.com/manual/MVCFC/en/steam/page/8/1)和[街机攻略](https://gamefaqs.gamespot.com/arcade/583713-the-punisher/faqs/25956)的空中投弹与下上攻击。
- [快打旋风](https://gamefaqs.gamespot.com/arcade/563208-final-fight/faqs/53865) 的空中下击。
- [赤壁之战](https://read01.com/zh-cn/BJxJ8BM.html) 的步战下上攻击，骑马时不保证适用。
- [圆桌骑士](https://www.downkuai.com/soft/165510.html) 的攻击后接方向。
