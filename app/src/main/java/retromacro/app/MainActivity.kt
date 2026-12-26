package retromacro.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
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

        root.addView(label("RetroMacro · SF2 MVP", 26f))
        root.addView(label("0.2.0-m1 · RetroArch + FBNeo · Android 11+", 13f))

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

        root.addView(section("3. 内置宏 profile"))
        root.addView(label(
            "已注册: " + MacroProfiles.all.joinToString(" | ") { it.title } + "\n" +
                "按 UDP GET_STATUS(PLAYING) 的 core/rom 自动选择 profile。\n" +
                "SF2: R3/R1→正向 Hadoken；L3/L1→镜像 Hadoken。\n" +
                "电精2: RB=攻击连段；LB=通用必杀1(攻击+←→)；RT=通用必杀2(攻击+↓↑)；LT=保险(A+B)；R3=大保险；L3=前冲。\n" +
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
            "keyboard deviceId=${MacroRuntime.deviceId()}"
    }

    private fun refreshAllFilesAndConfig() {
        val file = MacroRuntime.configFile()
        val allFiles = Environment.isExternalStorageManager()
        configStatus.text = when {
            !file.exists() -> "RA config: 不存在 ($file) · 全文件权限=${if (allFiles) "有" else "无"}"
            !file.canRead() -> "RA config: 不可读（请授予所有文件访问）· 全文件权限=${if (allFiles) "有" else "无"}"
            else -> "RA config: 可读 · 全文件权限=${if (allFiles) "有" else "无"}\n" +
                "实际按键: " + MacroRuntime.describeKeyMap()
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
            MacroRuntime.trigger(mirror, source = "ui-delayed", force = true)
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
