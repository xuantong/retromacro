# 六款街机游戏的四肩键配置

[默认分享码与按键表](../README.md) · [动作定义](../core/src/main/kotlin/retromacro/core/ArcadePack.kt)

1. 完成首页的 Shizuku、无障碍和 RetroArch 网络命令设置，选择 MAME 2003-Plus Classic Gamepad。确认 RetroPad B 是攻击、A 是跳跃。自定义过核心按键时先核实这两项。
2. 默认配置随 APK 安装。RetroArch 运行游戏时会按 mame 和 ROM 文件名匹配。只匹配分享码第二段所示的名字，如 dino.zip。改版、其他核心和其他文件名暂不自动套用。
3. 想换招时，在「热门街机 · 修改或分享四肩键」选游戏，点肩键选择动作，再保存。选择游戏只用于编辑，不会改变正在运行的游戏。「恢复默认按键」也需保存才会生效。
4. 「复制分享码」复制当前预览，即使还没保存也可以分享。「粘贴分享码」只接受单行短码。预览后确认游戏再保存，取消不会更改布局。

RM1 按游戏、LB、RB、LT、RT 的顺序引用内置动作。不能传脚本、任意事件、设备权限或 ROM。《电精2》角色配置和 SF2 暂不使用该格式。连打为单次按键序列，实际命中次数取决于距离和状态。冲刺、前跳、重斩和格挡按最近横向输入推测前后，亦可固定朝向。格挡只持续短时间。双键解围可能耗血，手雷需要库存。

## 《三国志Ⅱ · 赤壁之战》怎么选

选游戏后，可以进入[五武将独立布局](WOF.md)或通用布局。共 17 项可选动作，含连打、解围等通用操作。黄忠预设用 LB 触发三发连珠箭，其他示例保留 LB 连打。LT 均为攻击＋跳跃。编辑器先显示 RB 和 RT，分享码仍沿用旧顺序。已保存的布局需手动恢复默认并保存才会换键。

| 场景 | RB | RT | 分享码 |
|---|---|---|---|
| 黄忠步战 · LB 三发连珠箭 | 回转弓 | 滑铲接回转弓 | `RM1/wof/volley/rise/escape/tacklerise` |
| 通用步战（默认） | 下上杀 | 冲撞接下上杀 | `RM1/wof/combo/rise/escape/tacklerise` |
| 自己选衔接时机 | 下上杀 | ↓＋跳冲撞 | `RM1/wof/combo/rise/escape/tackle` |
| 赵云追击 | 前移必杀 | 前跳空擒 | `RM1/wof/combo/reachrise/escape/skygrab` |
| 近身 | 两拳接上摔 | 抓住后两拳接下上杀 | `RM1/wof/combo/throwup/escape/grabrise` |
| 骑马 | 真空波 | 旋风斩 | `RM1/wof/combo/wave/escape/spin` |
| 马上摔人 | 前摔 | 后摔 | `RM1/wof/combo/horsecast/escape/horseback` |

- 步战时，RB 输入 ↓、↑＋攻击。默认 RT 先发 ↓＋跳，再按固定间隔发下上杀。建议在冲撞刚好够到敌人的距离试。程序无法判断是否命中。前移必杀把第二段改成斜上前＋攻击，赵云空擒需要起跳后靠近敌人。
- 连拳接摔要先打中。上摔和下摔指最后一拳按的方向，摔向随角色变化，黄忠不适用。抓人连招要先自行抓住，张飞抓住后可直接试下上杀。
- 上马后手动换布局，步战的 ↓＋跳可能导致下马。真空波输入后、前＋攻，旋风斩输入前＋跳、再跳。马上摔人需要 ↓＋攻刺中再转向，黄忠不适用。

## 其他值得换上的动作

《惩罚者》可选三拳接正摔、前冲拳或跳投手雷（`RM1/punisher/combo/rise/escape/bomb`）。《快打旋风》用凯或科迪试空中下击，哈格可把 RT 改为抓住后跳起打桩。《恐龙快打》可选冲刺跳攻，《圆桌骑士》可选攻击后按上的上挑或弹腿。普通前跳攻击仍可手动选择。

## 验证范围

0.3.0 在 KB2000 上通过无线 ADB 输入惩罚者的手雷分享码，确认预览显示 RT 跳投手雷。保存后读取到 bomb，再从游戏列表恢复默认并保存，RT 回到当时的默认值 fly。0.3.2 的默认值已改为 backthrow。《电精2》的朝向和连续施放设置保持原值。自动测试覆盖六款游戏精确匹配、每个肩键可选动作的分享码往返和左右朝向的按键序列。《赤壁之战》已开始按武将实测，其他五款仍待游戏内验收。

## 招式参考

动作时长为本项目按 60 fps 编排的试用值。以下链接用于核对招式，实机效果待逐款确认。

- [恐龙快打](https://retroplayergame.com/zh-cn/guides/cadillacs-and-dinosaurs-walkthrough) 的下上攻击和冲刺。
- [名将](https://www.arcadequartermaster.com/captcomm_characters.html) 的冲刺与冲刺跳攻，队长喷火，其他角色动作不同。
- [惩罚者官方说明](https://game.capcom.com/manual/MVCFC/en/steam/page/8/1)和[街机攻略](https://gamefaqs.gamespot.com/arcade/583713-the-punisher/faqs/25956)的空中投弹与下上攻击。
- [快打旋风](https://gamefaqs.gamespot.com/arcade/563208-final-fight/faqs/53865) 的空中下击。
- [赤壁之战](https://read01.com/zh-cn/BJxJ8BM.html) 的步战冲撞、下上攻击与抓人条件，以及[街机与家用版对照](https://www.ptt.cc/bbs/Old-Games/M.1423895549.A.790.html)中的马战指令。
- [惩罚者连拳派生](https://www.maigoo.com/goomai/283458.html)和[快打旋风角色招式](https://www.3dmgame.com/gl/3706186.html)。
- [圆桌骑士](https://www.downkuai.com/soft/165510.html) 的攻击后接方向。
