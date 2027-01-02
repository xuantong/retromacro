package retromacro.app

import android.app.Activity
import android.app.AlertDialog
import retromacro.core.ArcadePack
import retromacro.core.WofHero
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import retromacro.core.RetroArchGameResolver
import retromacro.core.MacroProfiles
import retromacro.core.Guardian
import retromacro.core.GuardianMoves
import retromacro.core.MacroTrigger
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var setupStatus: TextView
    private lateinit var setupAction: Button
    private lateinit var padStatus: TextView
    private lateinit var recentStatus: TextView
    private var padPress = ""
    private var retryWhenBack = false
    private var localGames = emptyList<String>()
    private var networkDisabled = false
    private var observedService: IUserService? = null
    private var configResult: Result<String>? = null
    private lateinit var shizukuStatus: TextView
    private lateinit var accessibilityStatus: TextView
    private lateinit var configStatus: TextView
    private lateinit var udpStatus: TextView
    private lateinit var gameStatus: TextView
    private lateinit var logView: TextView
    private lateinit var deviceIdInput: EditText
    private val handler = Handler(Looper.getMainLooper())
    private var udpQueryInFlight = false
    private var configQueryInFlight = false

    private val ticker = object : Runnable {
        override fun run() {
            refreshDynamic()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            gravity = Gravity.TOP
        }

        root.addView(label("RetroMacro", 26f))
        root.addView(label("${BuildConfig.VERSION_NAME} · RetroArch · Android 11+（方向转发需 Android 14+）", 13f))

        setupStatus = label("", 16f)
        root.addView(setupStatus)
        setupAction = button("") {}
        root.addView(setupAction)
        padStatus = label("", 14f)
        recentStatus = label("", 14f)
        root.addView(padStatus)
        root.addView(recentStatus)
        root.addView(button("打开 RetroArch 64 位版") { launchPackage(ArcadeLaunch.PACKAGE) })
        root.addView(label("首次使用请在 RetroArch 开启「设置 → 网络 → 网络命令」，端口 55355。游戏开始后按 RB，无需先导入分享码。", 14f))

        val advanced = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = android.view.View.GONE
        }
        val toggle = button("连接状态与高级设置 ▾") {}
        toggle.setOnClickListener {
            val expand = advanced.visibility != android.view.View.VISIBLE
            if (expand) showLog()
            advanced.visibility = if (expand) android.view.View.VISIBLE else android.view.View.GONE
            toggle.text = if (expand) "收起高级设置 ▴" else "连接状态与高级设置 ▾"
        }
        root.addView(toggle)
        root.addView(advanced)
        shizukuStatus = label("", 14f)
        accessibilityStatus = label("", 14f)
        configStatus = label(getString(R.string.awaiting_shizuku), 14f)
        udpStatus = label("尚未查询游戏状态", 14f)
        gameStatus = label("", 14f)
        advanced.addView(shizukuStatus)
        advanced.addView(button("重新绑定 Shizuku") { ShizukuManager.requestPermission() })
        advanced.addView(button("解绑 Shizuku") { ShizukuManager.unbind() })
        advanced.addView(accessibilityStatus)
        advanced.addView(button("打开无障碍设置") { openAccessibility() })
        advanced.addView(configStatus)
        advanced.addView(button("重新读取 RetroArch 键位") { refreshConfig() })
        advanced.addView(gameStatus)
        advanced.addView(udpStatus)
        advanced.addView(button("查询当前游戏") { queryUdp() })

        val deviceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        deviceRow.addView(label("keyboard deviceId: ", 14f))
        deviceIdInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(MacroRuntime.deviceId().toString())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        deviceRow.addView(deviceIdInput)
        advanced.addView(deviceRow)
        advanced.addView(button("保存键盘设备 ID（默认 1）") {
            val v = deviceIdInput.text.toString().trim().toIntOrNull()
            if (v == null || v < 0) {
                toast("请输入非负整数 deviceId")
            } else {
                MacroRuntime.setDeviceId(v)
                toast("已保存 deviceId=$v")
                refreshDynamic()
            }
        })

        root.addView(section("游戏与按键"))
        root.addView(button("热门街机 · 修改或分享四肩键") {
            AlertDialog.Builder(this).setTitle("选择游戏编辑 · 运行时自动识别")
                .setItems(ArcadePack.games.map { it.title }.toTypedArray()) { _, i ->
                    val game = ArcadePack.games[i]
                    if (game.id == WofHero.ID) chooseWof() else editLayout(MacroRuntime.arcadeLayout(game))
                }.show()
        })
        root.addView(button("粘贴分享码") {
            val input = EditText(this).apply { hint = "RM1/…"; setSingleLine() }
            AlertDialog.Builder(this).setTitle("导入四肩键").setView(input)
                .setPositiveButton("预览") { _, _ ->
                    val layout = ArcadePack.parse(input.text.toString())
                    if (layout == null) toast("分享码不完整，或包含不支持的游戏或动作")
                    else if (layout.game.id == WofHero.ID) chooseWof(layout) else editLayout(layout)
                }.setNegativeButton("取消", null).show()
        })
        root.addView(label("恐龙快打 · 名将 · 惩罚者 · 快打旋风 · 三国志Ⅱ · 圆桌骑士\n三国志Ⅱ · 游戏中右摇杆上推 1 秒改键（Android 14+）", 14f))
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            root.addView(android.widget.CheckBox(this).apply {
                text = "启用三国志Ⅱ游戏内配置面板"
                isChecked = MacroRuntime.panelEnabled
                setOnCheckedChangeListener { _, enabled -> MacroRuntime.panelEnabled = enabled }
            })
        }
        val facingButton = button("朝向模式：${MacroRuntime.facingMode()}（点击切换）") { }
        facingButton.setOnClickListener {
            val modes = MacroRuntime.FacingMode.entries
            val next = modes[(MacroRuntime.facingMode().ordinal + 1) % modes.size]
            MacroRuntime.setFacingMode(next)
            facingButton.text = "朝向模式：$next（点击切换）"
        }
        root.addView(facingButton)
        root.addView(button("电精2 · 角色与按键（${MacroRuntime.guardian().label}）") {
            val heroes = Guardian.entries
            android.app.AlertDialog.Builder(this).setTitle("选择当前角色，按角色保存键位")
                .setItems(heroes.map { it.label }.toTypedArray()) { _, index ->
                    MacroRuntime.selectGuardian(heroes[index])
                    recreate()
                }.show()
        })
        val hero = MacroRuntime.guardian()
        val moves = GuardianMoves.actions(hero)
        for ((trigger, name) in listOf(MacroTrigger.R1 to "RB", MacroTrigger.R2 to "RT",
                MacroTrigger.L1 to "LB", MacroTrigger.L2 to "LT", MacroTrigger.L3 to "L3", MacroTrigger.R3 to "R3")) {
            val selected = moves.firstOrNull { it.id == MacroRuntime.guardianBinding(hero, trigger) }
            val binding = button("$name · ${selected?.title ?: "未绑定"}") {}
            binding.setOnClickListener {
                android.app.AlertDialog.Builder(this).setTitle("${hero.label} · $name")
                    .setItems(moves.map { it.title }.toTypedArray()) { _, i ->
                        MacroRuntime.bindGuardian(hero, trigger, moves[i].id)
                        binding.text = "$name · ${moves[i].title}"
                    }.show()
            }
            root.addView(binding)
        }
        root.addView(label("按游戏实际选人设置。满气、持武器、抓取和命中技需满足前提，时机需实测。", 13f))
        root.addView(android.widget.CheckBox(this).apply {
            text = "电精2 · 连续施放（实验）\n两种必杀连按仅补最后一次，水平必杀约 1.2 秒，垂直必杀约 1 秒。其他角色间隔暂为估算。"
            isChecked = MacroRuntime.recoveryEnabled()
            setOnCheckedChangeListener { _, enabled -> MacroRuntime.setRecovery(enabled) }
        })
        root.addView(label("FOLLOW_INPUT 按最近横向输入推测朝向，电精2 水平必杀尝试两个方向。LEFT / RIGHT 固定朝向。", 13f))
        advanced.addView(label(
            "已注册: " + MacroProfiles.all.joinToString(" | ") { it.title } + "\n" +
                "按 UDP GET_STATUS(PLAYING) 的 core/rom 自动选择 profile。\n" +
                "SF2: R3/R1→正向 Hadoken；L3/L1/R2→镜像 Hadoken。\n" +
                "电精2 默认: LB=攻击连段；RB=必杀1(攻击+后→前)；RT=必杀2(攻击+↓↑)；LT=保险(A+B)；R3=大保险；L3=前冲。\n" +
                "GameSir 方向由 onMotionEvent relay（HAT/左摇杆→键盘方向）。\n" +
                "fps: " + MacroProfiles.all.joinToString { "${it.id}=${it.fps}" } + " · Single-shot only\n" +
                "按键映射从 RA config 实际读取（缺失/nul 会拒绝触发）",
            14f
        ))
        advanced.addView(button("诊断：2 秒后触发 R3 绑定动作（期间请切回 RetroArch）") {
            scheduleUiTrigger(false)
        })
        advanced.addView(button("诊断：2 秒后触发 L3 绑定动作（期间请切回 RetroArch）") {
            scheduleUiTrigger(true)
        })

        advanced.addView(section("诊断日志"))
        logView = label("", 12f).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        advanced.addView(ScrollView(this).apply {
            addView(logView, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        if (retryWhenBack) {
            retryWhenBack = false
            if (ShizukuManager.liveService() == null && ShizukuManager.hasPermission()) ShizukuManager.bind()
        }
        if (observedService != null) refreshConfig()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun chooseWof(imported: ArcadePack.Layout? = null) {
        val choices = listOf(null) + WofHero.entries
        val selected = MacroRuntime.wofHero()
        val names = choices.map { hero ->
            (if (hero == selected) "✓ " else "") + (hero?.title ?: "通用布局") +
                (hero?.let { "\n${it.hint}" } ?: "")
        }
        AlertDialog.Builder(this).setTitle(if (imported == null) "选择武将 · 保存后启用" else "导入到哪位武将？")
            .setItems(names.toTypedArray()) { _, i ->
                val hero = choices[i]
                editLayout(imported ?: MacroRuntime.arcadeLayout(WofHero.game, hero), hero)
            }.show()
    }

    private fun editLayout(initial: ArcadePack.Layout, hero: WofHero? = null) {
        val game = initial.game
        val draft = initial.keys.toMutableMap()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(6), dp(18), dp(6))
        }
        panel.addView(label("MAME 2003-Plus · ${game.romPatterns.single()}.zip · 试用配置\n点肩键换招。保存仅修改本游戏。", 14f))
        if (hero != null) {
            panel.addView(label("默认：${hero.hint}\n保存后启用本武将的布局，游戏内需自行选人。分享码仅包含按键。", 14f))
        } else if (game.id == "mame:wof") {
            panel.addView(label("步战按 RB 出下上杀，RT 冲撞接必杀需掌握距离。骑马时可改绑真空波和旋风斩。", 14f))
        }
        val bindings = ArcadePack.displayOrder.map { key ->
            val name = ArcadePack.shoulders.getValue(key)
            val row = button("") {}
            fun refresh() { row.text = "$name · " + game.action(draft.getValue(key))!!.title }
            row.setOnClickListener {
                AlertDialog.Builder(this).setTitle("${game.title} · $name")
                    .setItems(game.actions.map { it.title }.toTypedArray()) { _, i ->
                        draft[key] = game.actions[i].id
                        refresh()
                    }.show()
            }
            panel.addView(row)
            refresh()
            ::refresh
        }
        panel.addView(button("恢复默认按键") {
            draft.putAll(hero?.defaults()?.keys ?: game.triggerBindings)
            bindings.forEach { it() }
        })
        val title = game.title + (hero?.let { " · ${it.title}" } ?: "") +
            if (game.id == WofHero.ID) " · " + listOf("主方案", "备用一", "备用二")[MacroRuntime.wofSlot(hero)] else ""
        AlertDialog.Builder(this).setTitle(title)
            .setView(ScrollView(this).apply { addView(panel) })
            .setNeutralButton("复制分享码", null)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                MacroRuntime.saveLayout(ArcadePack.Layout(game, draft.toMap()), hero)
                toast("已启用${title}按键")
            }.show().apply {
                getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    val code = ArcadePack.Layout(game, draft.toMap()).code
                    getSystemService(android.content.ClipboardManager::class.java)
                        .setPrimaryClip(android.content.ClipData.newPlainText(game.title, code))
                    toast("已复制当前布局的分享码")
                }
            }
    }

    private fun label(text: String, size: Float): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun section(text: String): TextView = label(text, 18f).apply {
        setPadding(0, dp(18), 0, dp(6))
    }

    private fun button(text: String, onClick: () -> Unit): Button = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(3) }
    }

    private fun refreshDynamic() {
        if (shizukuStatus.isShown) {
            val info = ShizukuManager.service?.let { runCatching { it.info }.getOrNull() } ?: "未绑定"
            val permission = if (ShizukuManager.hasPermission()) "已授予" else "未授予"
            shizukuStatus.text = getString(R.string.connection_details, ShizukuManager.refresh(), info, permission)
        }
        val enabled = isMacroAccessibilityEnabled()
        val connected = MacroAccessibilityService.connected
        accessibilityStatus.text = when {
            connected -> "手柄宏正在监听"
            enabled -> "开关已开，手柄宏未运行"
            else -> "手柄宏未启用"
        }
        val service = ShizukuManager.liveService()
        val pads = InputDevice.getDeviceIds().map { InputDevice.getDevice(it) }.filterNotNull()
            .filter { !it.isVirtual && it.supportsSource(InputDevice.SOURCE_GAMEPAD) }
        if (pads.isEmpty()) padPress = ""
        padStatus.text = if (pads.isEmpty()) "未检测到手柄 · 接入后可在本页试按 RB"
            else "手柄 · ${pads.joinToString { it.name }}\n${padPress.ifEmpty { "按 RB 或 RT 测试按键，本页不会出招" }}"
        recentStatus.text = listOf(MacroRuntime.recentGameText(), MacroRuntime.lastFeedback)
            .filter { it.isNotBlank() }.joinToString("\n")
        recentStatus.visibility = if (recentStatus.text.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        if (observedService !== service) {
            observedService = service
            localGames = emptyList()
            networkDisabled = false
            configResult = null
            configStatus.setText(R.string.awaiting_shizuku)
        }
        if (service != null && configResult == null) refreshConfig()
        fun next(status: String, title: String, action: () -> Unit) {
            setupStatus.text = status
            setupAction.text = title
            setupAction.setOnClickListener { action() }
        }
        when {
            !ShizukuManager.running() -> next("1/3 · Shizuku 未连接。启动服务后返回这里。", "打开 Shizuku") {
                openShizuku()
            }
            service == null && !ShizukuManager.hasPermission() -> next("1/3 · 请允许 RetroMacro 连接 Shizuku。", "授权并连接") {
                ShizukuManager.requestPermission()
            }
            service == null -> next("1/3 · 已授权，等待输入服务连接。若持续等待，打开 Shizuku 后返回重试。", "打开 Shizuku 并重连") { openShizuku() }
            !connected && enabled -> next("2/3 · 手柄宏开关已开，但服务未运行。请关闭再开启「RetroMacro 手柄宏」。", "重新开启手柄宏") { openAccessibility() }
            !connected -> next("2/3 · 在系统无障碍设置中启用「RetroMacro 手柄宏」。", "打开无障碍设置") { openAccessibility() }
            configResult == null -> next("3/3 · 正在读取 RetroArch 键位", "刷新键位") { refreshConfig() }
            configResult?.isFailure == true -> next("3/3 · 请先运行 RetroArch 64 位版，保存配置后重试。错误详情见高级设置。", "重试读取键位") { refreshConfig() }
            networkDisabled -> next("3/3 · 请开启网络命令并设为 55355，保存 RetroArch 配置后返回。", "打开 RetroArch 设置网络") { launchPackage(ArcadeLaunch.PACKAGE) }
            else -> next("自动识别已开启 · 切回游戏即可使用，无需重新启动游戏。", "快速开始 · 选择街机游戏") { quickStart() }
        }
        gameStatus.text = "前台: ${MacroRuntime.lastForegroundPackage ?: "?"} " +
            "(RetroArch=${MacroRuntime.retroArchForeground}) · 最近游戏: ${MacroRuntime.lastGame} · " +
            "keyboard deviceId=${MacroRuntime.deviceId()} · facing=${MacroRuntime.facing()} · input result=${MacroRuntime.lastOutcome}（游戏招式未自动验证）"
    }

    private fun openShizuku() {
        retryWhenBack = true
        launchPackage("moe.shizuku.privileged.api")
    }

    private fun launchPackage(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) toast("请先安装${if (pkg == ArcadeLaunch.PACKAGE) "RetroArch 64 位版" else "Shizuku"}")
        else runCatching { startActivity(intent) }.onFailure { toast("无法打开应用") }
    }

    private fun quickStart() {
        val games = localGames
        if (games.isEmpty()) {
            AlertDialog.Builder(this).setTitle("请在 RetroArch 加载游戏")
                .setMessage("未在 ${ArcadeLaunch.FOLDER} 找到支持的 ZIP。其他目录可从 RetroArch 手动加载，宏会自动匹配。")
                .setPositiveButton("打开 RetroArch") { _, _ -> launchPackage(ArcadeLaunch.PACKAGE) }
                .setNegativeButton("取消", null).show()
            return
        }
        val names = games.map { id ->
            val title = ArcadeLaunch.games.getValue(id)
            when (id) {
                "wof" -> "$title · ${MacroRuntime.wofHero()?.title ?: "通用"}"
                "grdians" -> "$title · ${MacroRuntime.guardian().label}"
                else -> title
            }
        }
        AlertDialog.Builder(this).setTitle("启动游戏 · MAME 2003-Plus")
            .setItems(names.toTypedArray()) { _, index ->
                val id = games[index]
                MacroRuntime.expectLaunch(id)
                runCatching { startActivity(ArcadeLaunch.intent(id)) }
                    .onFailure { MacroRuntime.expectLaunch(null); toast("启动失败，请用 RetroArch 手动加载") }
            }.show()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            val name = when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_R1 -> "RB"
                KeyEvent.KEYCODE_BUTTON_R2 -> "RT"
                KeyEvent.KEYCODE_BUTTON_L1 -> "LB"
                KeyEvent.KEYCODE_BUTTON_L2 -> "LT"
                else -> return super.dispatchKeyEvent(event)
            }
            if (event.action == KeyEvent.ACTION_DOWN) {
                padPress = "已收到 $name · 进入游戏后再按即可出招"
                refreshDynamic()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun refreshConfig() {
        if (configQueryInFlight) return
        val service = ShizukuManager.service ?: return
        configResult = null
        configQueryInFlight = true
        configStatus.setText(R.string.reading_config)
        thread(name = "config-ui-query") {
            val result = runCatching { MacroRuntime.describeKeyMap() }
            val games = runCatching { service.installedArcadeGames().filter { it in ArcadeLaunch.games } }.getOrDefault(emptyList())
            val disabled = MacroRuntime.networkDisabled()
            runOnUiThread {
                configQueryInFlight = false
                if (!isDestroyed && service === ShizukuManager.service) {
                    localGames = games
                    networkDisabled = disabled
                    configResult = result
                    configStatus.text = "${MacroRuntime.configFile()}\n" + result.getOrElse { it.message ?: "读取失败" }
                }
            }
        }
    }

    private fun isMacroAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        val list = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return enabled && list.split(':').any {
            it.contains("$packageName/.MacroAccessibilityService") ||
                it.contains("$packageName/${MacroAccessibilityService::class.java.name}")
        }
    }

    private fun openAccessibility() {
        runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .onFailure { toast(it.message) }
    }

    private fun queryUdp() {
        if (udpQueryInFlight) return
        udpQueryInFlight = true
        udpStatus.text = "UDP: 查询中 ..."
        thread(name = "udp-ui-query") {
            val started = System.nanoTime()
            val reply = RetroArchGameResolver().queryStatus()
            val game = reply?.let { RetroArchGameResolver.parseStatus(it) }
            val elapsedMs = (System.nanoTime() - started) / 1_000_000
            runOnUiThread {
                udpQueryInFlight = false
                if (isDestroyed) return@runOnUiThread
                val match = game?.let { MacroProfiles.find(it) }
                val message = when {
                    reply == "GET_STATUS CONTENTLESS" -> "已连通 RetroArch，请加载游戏"
                    reply?.startsWith("GET_STATUS PAUSED ") == true -> "已连通 RetroArch，游戏已暂停，返回游戏后再试"
                    game == null -> "请先运行 RetroArch 并开启网络命令（端口 55355）"
                    match == null -> "暂未支持 ${game.romStem}"
                    else -> "已识别 ${match.title}"
                }
                toast(message)
                udpStatus.text = getString(R.string.network_result, message, elapsedMs)
                refreshDynamic()
            }
        }
    }

    private fun scheduleUiTrigger(mirror: Boolean) {
        MacroRuntime.log("UI: scheduled trigger in 2s mirror=$mirror")
        toast("2 秒后触发；请立即切回 RetroArch")
        handler.postDelayed({
            MacroRuntime.trigger(mirror, source = "ui-delayed")
            refreshDynamic()
        }, 2000)
    }

    private fun showLog() {
        val f = File(filesDir, ProbeLog.FILE_NAME)
        logView.text = if (f.exists()) f.readText().takeLast(16000)
        else "(no events logged yet)"
    }

    private fun toast(message: String?) {
        Toast.makeText(this, message ?: "error", Toast.LENGTH_SHORT).show()
    }
}
