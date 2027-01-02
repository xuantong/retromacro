package retromacro.app

import android.accessibilityservice.AccessibilityService
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.Toast
import retromacro.core.*
import java.util.concurrent.Executors

/** All UI/input state lives on the main thread. UDP and pause ownership are serialized. */
internal class WofOverlay(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val windows = service.getSystemService(WindowManager::class.java)
    private val io = Executors.newSingleThreadExecutor()
    private val pause = WofPause { MacroRuntime.verifyForegroundNow() && MacroRuntime.wofReady() }
    private var owner: Int? = null
    private var gesture = PanelGesture()
    private var editor: WofPanel? = null
    private var view: Sheet? = null
    private var previousMask = 0
    private var closing = false
    private var session = 0
    val active get() = owner != null
    private val open = Runnable {
        if (gesture.fire() && MacroRuntime.wofReady() && MacroRuntime.verifyForegroundNow()) {
            begin()
        }
    }
    private var candidate = -1

    fun cancelGesture() {
        main.removeCallbacks(open)
        gesture.fire()
    }

    fun motion(id: Int, x: Float, y: Float, mask: Int, idle: Boolean): Boolean {
        if (!active) {
            if (candidate != id) {
                cancelGesture()
                candidate = id
                gesture = PanelGesture()
            }
            if (gesture.update(x, y, idle && mask == 0 && MacroRuntime.wofReady())) {
                main.postDelayed(open, 950)
            } else if (!gesture.waiting) main.removeCallbacks(open)
            return false
        }
        if (id != owner) return false
        // The opening stick normally returns to center while the sheet is still open.
        // Observe that release without ever scheduling another open inside the menu.
        gesture.update(x, y, idle = false)
        val e = editor
        if (mask != 0 && previousMask == 0 && e != null && !closing) {
            when (mask) {
                1 -> e.move(-1, 0)
                2 -> e.move(1, 0)
                4 -> e.move(0, -1)
                8 -> e.move(0, 1)
            }
            view?.invalidate()
        }
        previousMask = mask
        return true
    }

    fun handles(id: Int) = owner == id

    fun key(code: Int) {
        val e = editor ?: return
        if (closing) return
        val result = when (code) {
            KeyEvent.KEYCODE_BUTTON_A -> e.confirm()
            KeyEvent.KEYCODE_BUTTON_B -> e.back()
            else -> {
                when (code) {
                    KeyEvent.KEYCODE_BUTTON_R1 -> e.shortcut(MacroTrigger.R1)
                    KeyEvent.KEYCODE_BUTTON_R2 -> e.shortcut(MacroTrigger.R2)
                    KeyEvent.KEYCODE_BUTTON_L1 -> e.shortcut(MacroTrigger.L1)
                    KeyEvent.KEYCODE_BUTTON_L2 -> e.shortcut(MacroTrigger.L2)
                    KeyEvent.KEYCODE_DPAD_UP -> e.move(-1, 0)
                    KeyEvent.KEYCODE_DPAD_DOWN -> e.move(1, 0)
                    KeyEvent.KEYCODE_DPAD_LEFT -> e.move(0, -1)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> e.move(0, 1)
                }
                WofPanel.Result.EDIT
            }
        }
        if (result == WofPanel.Result.EDIT) view?.invalidate()
        else finish(result == WofPanel.Result.SAVE)
    }

    private fun begin() {
        val token = ++session
        owner = candidate
        previousMask = 0
        MacroRuntime.cancel("wof panel")
        io.execute {
            val ready = runCatching { pause.enter() }.getOrDefault(false)
            main.post {
                if (token != session) return@post
                if (!ready || !MacroRuntime.wofReady()) {
                    if (MacroRuntime.retroArchForeground) Toast.makeText(service, "无法确认游戏暂停，未打开面板", Toast.LENGTH_SHORT).show()
                    finish(false)
                    return@post
                }
                val e = WofPanel(MacroRuntime.wofHero(), MacroRuntime::wofSlot) { hero, slot ->
                    MacroRuntime.arcadeLayout(WofHero.game, hero, slot)
                }
                editor = e
                val sheet = Sheet(e)
                val params = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT)
                runCatching { windows.addView(sheet, params) }.onFailure {
                    MacroRuntime.log("panel window failed: $it")
                    finish(false)
                    return@post
                }
                view = sheet
                MacroRuntime.log("wof panel opened device=$owner")
                main.postDelayed(check, 800)
            }
        }
    }

    private val check = object : Runnable {
        override fun run() {
            val token = session
            io.execute {
                val paused = pause.paused()
                main.post {
                    if (token == session) {
                        if (!paused || !MacroRuntime.wofReady()) finish(false)
                        else main.postDelayed(this, 800)
                    }
                }
            }
        }
    }

    fun dismiss() {
        cancelGesture()
        if (active) finish(false)
    }

    private fun finish(save: Boolean) {
        if (closing || !active) return
        closing = true
        ++session
        main.removeCallbacks(check)
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
        val e = editor
        editor = null
        io.execute {
            val (valid, resumed) = runCatching {
                pause.leave {
                    if (save && e != null) MacroRuntime.saveLayout(e.layout, e.hero, e.slot)
                }
            }.getOrDefault(WofPause.Exit(false, false))
            main.post {
                owner = null
                closing = false
                MacroRuntime.log("wof panel closed saved=${valid && save}")
                if (!resumed && MacroRuntime.retroArchForeground) {
                    Toast.makeText(service, "请在 RetroArch 中检查暂停状态", Toast.LENGTH_SHORT).show()
                } else if (save && MacroRuntime.retroArchForeground) {
                    val message = if (valid && e != null) "已启用 ${e.hero?.title ?: "通用"} · ${e.slots[e.slot]}" else "游戏状态变化，未保存"
                    Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun destroy() {
        dismiss()
        io.shutdown()
    }

    private inner class Sheet(val e: WofPanel) : View(service) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        private val mint = Color.rgb(132, 239, 194)
        private val soft = Color.rgb(192, 210, 216)
        override fun onDraw(c: Canvas) {
            val scale = minOf(width / 554f, height / 358f)
            c.drawColor(0x44000000)
            c.translate((width - 530 * scale) / 2, (height - 340 * scale) / 2)
            c.scale(scale, scale)
            fun box(x: Float, y: Float, w: Float, h: Float, color: Int) {
                pen.color = color
                c.drawRoundRect(x, y, x+w, y+h, 10f, 10f, pen)
            }
            fun text(s: String, x: Float, y: Float, size: Float, color: Int, max: Float = 470f) {
                pen.color = color
                pen.textSize = size
                pen.textSize *= minOf(1f, max / pen.measureText(s).coerceAtLeast(1f))
                c.drawText(s, x, y, pen)
            }
            box(0f, 0f, 530f, 340f, 0xeb11212a.toInt())
            val hero = e.hero?.title ?: "通用"
            val title = if (e.picking) "选择招式   /   ${ArcadePack.shoulders[e.trigger]}" else "三国志Ⅱ    /    武将配置"
            text(title, 22f, 32f, 19f, Color.WHITE)
            text("$hero  ·  ${e.slots[e.slot]}${if (e.dirty) "  *" else ""}", 315f, 31f, 15f, mint, 145f)
            text("×", 488f, 33f, 25f, soft)
            val first = if (e.picking) (e.cursor - 3).coerceIn(0, e.actions.size - 7) else 0
            for (i in 0..6) {
                val n = first + i
                val y = 46f + 34f * i
                val selected = if (e.picking) n == e.cursor else n == e.row
                if (selected) box(13f, y, 504f, 32f, mint)
                val ink = if (selected) Color.BLACK else Color.WHITE
                val (label, value) = if (e.picking) {
                    val action = e.actions[n]
                    val mark = if (action.id == e.layout.keys[e.trigger]) "✓ " else ""
                    "${n+1} / ${e.actions.size}" to (mark + action.title)
                } else when (i) {
                    0 -> "武将" to "‹    $hero    ›      只切换按键配置"
                    1 -> "方案" to "‹    ${e.slots[e.slot]}    ›"
                    6 -> "保存" to "启用当前方案并退出"
                    else -> {
                        val key = e.keys[i-2]
                        ArcadePack.shoulders.getValue(key) to WofHero.game.action(e.layout.keys.getValue(key))!!.title
                    }
                }
                text(label, 27f, y+22, 15f, if (selected) ink else mint)
                text(value, 117f, y+22, 16f, ink, 380f)
            }
            text(if (e.picking) "↑↓ 选招     ←→ 翻页     A 选用     B 返回" else "↑↓ 选择     ←→ 切换     肩键改招     A 确认     B 放弃退出",
                23f, 312f, 15f, soft, 486f)
        }
        // Allow dismissal if a controller sleeps without an Android disconnect event.
        private var closePressed = false
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val scale = minOf(width / 554f, height / 358f)
            val x = (event.x - width / 2f) / scale + 265f
            val y = (event.y - height / 2f) / scale + 170f
            val inside = x in 470f..525f && y in 0f..46f
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> closePressed = inside
                MotionEvent.ACTION_CANCEL -> closePressed = false
                MotionEvent.ACTION_UP -> if (inside && closePressed) dismiss()
            }
            return true
        }
    }
}
