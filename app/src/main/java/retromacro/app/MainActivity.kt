package retromacro.app

import android.app.Activity
import android.app.AlertDialog
import retromacro.core.ArcadePack
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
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

        root.addView(section("1. 权限与执行服务"))
        shizukuStatus = label("Shizuku: ...", 15f)
        root.addView(shizukuStatus)
        root.addView(button("请求 Shizuku 权限 / 绑定 UserService") {
            ShizukuManager.requestPermission()
            refreshDynamic()
        })
        root.addView(button("重试绑定 UserService") {
            ShizukuManager.refresh()
            ShizukuManager.bind()
            refreshDynamic()
        })
        root.addView(button("解绑 UserService") {
            ShizukuManager.unbind()
            refreshDynamic()
        })

        accessibilityStatus = label("无障碍: ...", 15f)
        root.addView(accessibilityStatus)
        root.addView(button("打开无障碍设置（启用 MacroAccessibilityService）") {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure { toast(it.message) }
        })

        configStatus = label("RA config: ...", 14f)
        root.addView(configStatus)
        root.addView(button("授予所有文件访问（读取 RA 键盘配置）") {
            openAllFilesAccessSettings()
        })
        root.addView(button("刷新配置 / 权限状态") {
            refreshAllFilesAndConfig()
            refreshDynamic()
            showLog()
        })

        root.addView(section("2. 当前游戏与键盘"))
        udpStatus = label("UDP: 尚未查询", 15f)
        root.addView(udpStatus)
        gameStatus = label("前台: ? · 最近触发: none", 13f)
        root.addView(gameStatus)
        root.addView(button("查询 UDP GET_STATUS (127.0.0.1:55355)") { queryUdp() })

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
        root.addView(deviceRow)
        root.addView(button("保存 deviceId（本机实测需要已登记的 keyboard id，手机为 1）") {
            val v = deviceIdInput.text.toString().trim().toIntOrNull()
            if (v == null || v < 0) {
                toast("请输入非负整数 deviceId")
            } else {
                MacroRuntime.setDeviceId(v)
                toast("已保存 deviceId=$v")
                refreshDynamic()
            }
        })

        root.addView(section("3. 游戏与按键"))
        root.addView(button("热门街机 · 修改或分享四肩键") {
            AlertDialog.Builder(this).setTitle("选择游戏编辑 · 运行时自动识别")
                .setItems(ArcadePack.games.map { it.title }.toTypedArray()) { _, i ->
                    editLayout(MacroRuntime.arcadeLayout(ArcadePack.games[i]))
                }.show()
        })
        root.addView(button("粘贴分享码") {
            val input = EditText(this).apply { hint = "RM1/…"; setSingleLine() }
            AlertDialog.Builder(this).setTitle("导入四肩键").setView(input)
                .setPositiveButton("预览") { _, _ ->
                    val layout = ArcadePack.parse(input.text.toString())
                    if (layout == null) toast("分享码不完整，或包含不支持的游戏或动作")
                    else editLayout(layout)
                }.setNegativeButton("取消", null).show()
        })
        root.addView(label("恐龙快打 · 名将 · 惩罚者 · 快打旋风 · 三国志Ⅱ · 圆桌骑士\n默认 RB 连打、LT 解围（可能耗血）。LB 和 RT 依游戏而定。", 14f))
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
        for ((trigger, name) in listOf(MacroTrigger.L1 to "LB", MacroTrigger.R1 to "RB",
                MacroTrigger.L2 to "LT", MacroTrigger.R2 to "RT", MacroTrigger.L3 to "L3", MacroTrigger.R3 to "R3")) {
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
        root.addView(label(
            "已注册: " + MacroProfiles.all.joinToString(" | ") { it.title } + "\n" +
                "按 UDP GET_STATUS(PLAYING) 的 core/rom 自动选择 profile。\n" +
                "SF2: R3/R1→正向 Hadoken；L3/L1→镜像 Hadoken。\n" +
                "电精2 默认: RB=攻击连段；LB=必杀1(攻击+后→前)；RT=必杀2(攻击+↓↑)；LT=保险(A+B)；R3=大保险；L3=前冲。\n" +
                "GameSir 方向由 onMotionEvent relay（HAT/左摇杆→键盘方向）。\n" +
                "fps: " + MacroProfiles.all.joinToString { "${it.id}=${it.fps}" } + " · Single-shot only\n" +
                "按键映射从 RA config 实际读取（缺失/nul 会拒绝触发）",
            14f
        ))
        root.addView(button("诊断：2 秒后触发 R3 绑定动作（期间请切回 RetroArch）") {
            scheduleUiTrigger(false)
        })
        root.addView(button("诊断：2 秒后触发 L3 绑定动作（期间请切回 RetroArch）") {
            scheduleUiTrigger(true)
        })

        root.addView(section("诊断日志"))
        logView = label("", 12f).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        root.addView(ScrollView(this).apply {
            addView(logView, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))

        setContentView(ScrollView(this).apply { addView(root) })
        refreshAllFilesAndConfig()
        refreshDynamic()
        showLog()
    }

    override fun onResume() {
        super.onResume()
        refreshAllFilesAndConfig()
        refreshDynamic()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun editLayout(initial: ArcadePack.Layout) {
        val game = initial.game
        val draft = initial.keys.toMutableMap()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(6), dp(18), dp(6))
        }
        panel.addView(label("MAME 2003-Plus · ${game.romPatterns.single()}.zip · 试用配置\n点肩键换招。保存仅修改本游戏。", 14f))
        val bindings = ArcadePack.shoulders.map { (key, name) ->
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
            draft.putAll(game.triggerBindings)
            bindings.forEach { it() }
        })
        AlertDialog.Builder(this).setTitle(game.title)
            .setView(ScrollView(this).apply { addView(panel) })
            .setNeutralButton("复制分享码", null)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                MacroRuntime.saveLayout(ArcadePack.Layout(game, draft.toMap()))
                toast("已保存${game.title}按键")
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
        shizukuStatus.text = ShizukuManager.refresh() + "\n" +
            "UserService: " + (ShizukuManager.service?.let { runCatching { it.info }.getOrNull() } ?: "未绑定") +
            "\n权限: " + if (ShizukuManager.hasPermission()) "已授予" else "未授予"
        accessibilityStatus.text = "无障碍 MacroAccessibilityService: " +
            if (isMacroAccessibilityEnabled()) "已启用" else "未启用"
        gameStatus.text = "前台: ${MacroRuntime.lastForegroundPackage ?: "?"} " +
            "(RetroArch=${MacroRuntime.retroArchForeground}) · 最近游戏: ${MacroRuntime.lastGame} · " +
            "keyboard deviceId=${MacroRuntime.deviceId()} · facing=${MacroRuntime.facing()} · input result=${MacroRuntime.lastOutcome}（游戏招式未自动验证）"
    }

    private fun refreshAllFilesAndConfig() {
        if (configQueryInFlight) return
        configQueryInFlight = true
        configStatus.text = "RA config: 读取中（必要时经 Shizuku 读取）..."
        thread(name = "config-ui-query") {
            val description = MacroRuntime.describeKeyMap()
            runOnUiThread {
                configQueryInFlight = false
                if (!isDestroyed) configStatus.text = "RA config: ${MacroRuntime.configFile()}\n$description"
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

    private fun openAllFilesAccessSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }
            .onFailure {
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }.onFailure { e -> toast(e.message) }
            }
    }

    private fun queryUdp() {
        if (udpQueryInFlight) return
        udpQueryInFlight = true
        udpStatus.text = "UDP: 查询中 ..."
        thread(name = "udp-ui-query") {
            val started = System.nanoTime()
            val game = RetroArchGameResolver().getCurrentGame()
            val elapsedMs = (System.nanoTime() - started) / 1_000_000
            runOnUiThread {
                udpQueryInFlight = false
                udpStatus.text = if (game == null) {
                    "UDP: null（CONTENTLESS / PAUSED / 超时或未开 Network Commands）· ${elapsedMs}ms"
                } else {
                    "UDP: PLAYING core=${game.core} rom=${game.rom} crc=${game.crc32} " +
                        "romStem=${game.romStem} · ${elapsedMs}ms"
                }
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
