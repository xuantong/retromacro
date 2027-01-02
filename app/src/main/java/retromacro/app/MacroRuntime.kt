package retromacro.app

import android.content.Context
import android.app.KeyguardManager
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import retromacro.core.ArcadePack
import retromacro.core.WofHero
import retromacro.core.MacroProfile
import retromacro.core.GameContext
import retromacro.core.KeyAction
import retromacro.core.MacroProfiles
import retromacro.core.MacroScheduler
import retromacro.core.MacroTrigger
import retromacro.core.RetroArchGameResolver
import retromacro.core.RetroArchKeyboard
import retromacro.core.RetroPadButton
import retromacro.core.Facing
import retromacro.core.Guardian
import retromacro.core.GuardianMoves
import retromacro.core.GrdiansCombo
import retromacro.core.TriggerAdmission
import retromacro.core.TriggerMailbox
import retromacro.core.ZeldiaRecovery
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.UUID

/**
 * Shared app-process controller used by the AccessibilityService, the UI and
 * the debug broadcast receiver. Actual privileged key injection happens only
 * inside the Shizuku UserService.
 */
object MacroRuntime {
    const val CONFIG_PATH =
        "/storage/emulated/0/Android/data/com.retroarch.aarch64/files/retroarch.cfg"
    private const val PREFS = "retromacro"
    private const val KEY_DEVICE_ID = "keyboard_device_id"
    private const val KEY_FACING_MODE = "facing_mode"
    enum class FacingMode { FOLLOW_INPUT, LEFT, RIGHT }
    private data class TriggerRequest(val id: Long, val trigger: MacroTrigger, val source: String,
        val force: Boolean, val epoch: Long, val receivedNanos: Long, val facing: Facing, val expectedGame: GameContext?,
        val hero: Guardian, val move: String, val follow: Boolean, val testEstimate: Facing?, val testSuperFrames: Int)

    private lateinit var appContext: Context
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "retromacro-trigger").apply { isDaemon = true }
    }
    private val focusMonitor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "retromacro-foreground").apply { isDaemon = true }
    }
    private val requests = TriggerMailbox<TriggerRequest>()
    private val recovery = ZeldiaRecovery()
    @Volatile private var injecting = false

    private val settings get() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun wofHero() = WofHero.entries.find { it.name == settings.getString("wof.hero", null) }

    fun wofSlot(hero: WofHero?) = settings.getInt("wof.slot.${hero?.name ?: "generic"}", 0).coerceIn(0, 2)

    var panelEnabled: Boolean
        get() = settings.getBoolean("wof.panel", true)
        set(value) { settings.edit().putBoolean("wof.panel", value).apply() }

    @Volatile private var detectedLaunch = -1L
    fun wofReady() = detectedLaunch == launchId.get() && detected?.game?.let { MacroProfiles.find(it)?.id } == WofHero.ID &&
        canRelayDirections() && panelEnabled

    fun arcadeLayout(game: MacroProfile, hero: WofHero? = if (game.id == WofHero.ID) wofHero() else null,
                     slot: Int = if (game.id == WofHero.ID) wofSlot(hero) else 0): ArcadePack.Layout =
        ArcadePack.parse(settings.getString(layoutKey(game, hero, slot), null).orEmpty())
            ?.takeIf { it.game == game } ?: hero?.defaults() ?: ArcadePack.Layout(game)

    private fun layoutKey(game: MacroProfile, hero: WofHero?, slot: Int): String {
        require(slot in 0..2 && (slot == 0 || game.id == WofHero.ID))
        require(hero == null || game.id == WofHero.ID)
        return "layout.${game.id}" + (hero?.let { ".${it.name}" } ?: "") + (if (slot == 0) "" else ".slot$slot")
    }

    fun saveLayout(layout: ArcadePack.Layout, hero: WofHero?,
                   slot: Int = if (layout.game.id == WofHero.ID) wofSlot(hero) else 0) {
        val edit = settings.edit().putString(layoutKey(layout.game, hero, slot), layout.code)
        if (layout.game.id == WofHero.ID) {
            edit.putString("wof.hero", hero?.name)
            edit.putInt("wof.slot.${hero?.name ?: "generic"}", slot)
        }
        edit.apply()
    }

    fun guardian(): Guardian = Guardian.entries.firstOrNull { it.name == settings.getString("guardian", null) }
        ?: Guardian.ZELDIA

    fun selectGuardian(hero: Guardian) {
        settings.edit().putString("guardian", hero.name).apply()
    }

    fun guardianBinding(hero: Guardian, trigger: MacroTrigger): String =
        settings.getString("move.${hero.name}.${trigger.token}", null)
            ?: GrdiansCombo.profile.triggerBindings.getValue(trigger)

    fun bindGuardian(hero: Guardian, trigger: MacroTrigger, id: String) {
        require(GuardianMoves.actions(hero).any { it.id == id })
        settings.edit().putString("move.${hero.name}.${trigger.token}", id).apply()
    }

    fun recoveryEnabled() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean("zeldia_recovery", false)

    fun setRecovery(enabled: Boolean) {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("zeldia_recovery", enabled).apply()
    }
    private val requestIds = AtomicLong()
    private val sessionId = UUID.randomUUID().toString()
    private val cancellationEpoch = AtomicLong()
    private val configLock = Any()
    private var cachedConfig: Map<String, String>? = null
    @Volatile private var lastInputFacing = Facing.RIGHT
    @Volatile var lastOutcome = "none"
        private set
    @Volatile var lastFeedback = ""
        private set
    private val launchId = AtomicLong()
    private var lastHintAt = 0L

    fun networkDisabled(): Boolean = synchronized(configLock) {
        val config = cachedConfig ?: return@synchronized false
        config["network_cmd_enable"] == "false" ||
            (config["network_cmd_port"] ?: "55355") != "55355"
    }

    private fun hint(message: String, remember: Boolean = true) {
        if (remember) lastFeedback = message
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (retroArchForeground && SystemClock.elapsedRealtime() - lastHintAt > 3000) {
                android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_SHORT).show()
                lastHintAt = SystemClock.elapsedRealtime()
            }
        }
    }

    // Only poll while RetroArch has focus. Never block the foreground guard or trigger worker.
    private val detector = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "retromacro-game").apply { isDaemon = true }
    }
    @Volatile private var detected: RetroArchGameResolver.Snapshot? = null
    @Volatile private var expectedRom: String? = null

    fun expectLaunch(id: String?) {
        expectedRom = id
        lastFeedback = if (id == null) "" else "正在检查 ${ArcadeLaunch.games[id]}…"
    }

    private fun bindings(game: GameContext): String {
        val profile = MacroProfiles.find(game) ?: return "暂不支持 ${game.core} / ${game.romStem}"
        val title = when (profile.id) {
            WofHero.ID -> "${profile.title} · ${wofHero()?.title ?: "通用"}"
            GrdiansCombo.ID -> "电精2 · ${guardian().label}"
            else -> profile.title
        }
        val layout = if (profile in ArcadePack.games) arcadeLayout(profile) else null
        fun name(key: MacroTrigger): String {
            val action = when {
                layout != null -> profile.action(layout.keys.getValue(key))
                profile.id == GrdiansCombo.ID -> {
                    val hero = guardian()
                    GuardianMoves.actions(hero).find { it.id == guardianBinding(hero, key) }
                }
                else -> profile.actionFor(key)
            }
            return action?.title?.substringBefore(" · ") ?: "未绑定"
        }
        return "$title\nRB ${name(MacroTrigger.R1)} · RT ${name(MacroTrigger.R2)}"
    }

    fun recentGameText(): String = detected?.let {
        "上次识别${if (it.paused) "（暂停）" else ""} · ${bindings(it.game)}"
    }.orEmpty()

    private fun watchGame(token: Long) {
        val resolver = RetroArchGameResolver()
        var previous: RetroArchGameResolver.Snapshot? = null
        var misses = 0
        fun active() = retroArchForeground && launchId.get() == token
        fun check() {
            if (!active()) return
            val reply = resolver.queryStatus()
            if (!active()) return
            val current = reply?.let { RetroArchGameResolver.snapshot(it) }
            if (current == null) {
                if (reply == "GET_STATUS CONTENTLESS") {
                    detected = null
                    previous = null
                    misses = 0
                } else if (++misses == 5) {
                    detected = null
                    previous = null
                    hint("未收到游戏状态，请检查网络命令 55355")
                }
            } else {
                misses = 0
                detected = current
                detectedLaunch = token
                if (previous != current) {
                    previous = current
                    val wanted = expectedRom
                    expectedRom = null
                    val status = when {
                        wanted != null && current.game.romStem != wanted -> "仍在运行其他游戏"
                        current.paused -> "已暂停，恢复后可用"
                        !MacroAccessibilityService.connected -> "手柄监听未运行，请重开无障碍服务"
                        MacroProfiles.find(current.game)?.id == WofHero.ID && panelEnabled && android.os.Build.VERSION.SDK_INT >= 34 ->
                            "右摇杆上推 1 秒改键"
                        else -> "已识别"
                    }
                    val description = bindings(current.game)
                    log("auto-detect ${current.game.core},${current.game.romStem} paused=${current.paused} ${description.replace('\n',' ')}")
                    lastFeedback = ""
                    hint("$status · $description", remember = false)
                }
            }
            if (active()) detector.schedule({ check() }, 1500, TimeUnit.MILLISECONDS)
        }
        detector.execute { check() }
    }
    private val directionLock = Any()
    private var directionKeyCodes: IntArray? = null
    private val directionButtons = linkedSetOf(
        RetroPadButton.UP, RetroPadButton.DOWN, RetroPadButton.LEFT, RetroPadButton.RIGHT
    )
    // Bit 0=up, 1=down, 2=left, 3=right. This is the direction state whose
    // DOWN/UP events are currently held via UserService's independent relay.
    private var heldDirectionMask = 0
    private var requestedDirectionMask = 0

    @Volatile
    var retroArchForeground: Boolean = false
        private set
    @Volatile
    var lastForegroundPackage: String? = null
        private set
    @Volatile
    var lastGame: GameContext? = null
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        // Preserve the other key of an existing partially customized LB/RB pair.
        if (!settings.getBoolean("guardian.rightHandDefaults", false)) {
            val edit = settings.edit()
            for (hero in Guardian.entries) {
                val lb = "move.${hero.name}.L1"
                val rb = "move.${hero.name}.R1"
                if (settings.contains(lb) && !settings.contains(rb)) edit.putString(rb, GrdiansCombo.ACTION_ATTACK_COMBO)
                if (settings.contains(rb) && !settings.contains(lb)) edit.putString(lb, GrdiansCombo.ACTION_SPECIAL_LR)
            }
            edit.putBoolean("guardian.rightHandDefaults", true).apply()
        }
        focusMonitor.scheduleWithFixedDelay({ runCatching { verifyForegroundNow() } }, 0, 250, TimeUnit.MILLISECONDS)
    }

    fun refreshForeground() { focusMonitor.execute { runCatching { verifyForegroundNow() } } }

    fun verifyForegroundNow(): Boolean {
        val locked = (appContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
        val actual = if (locked) null else runCatching { ShizukuManager.service?.foregroundPackage }
            .getOrNull()?.takeIf { it.isNotEmpty() }
        onForegroundPackage(actual)
        return retroArchForeground
    }

    fun log(message: String) {
        ProbeLog.append(appContext.filesDir, message)
    }

    fun deviceId(): Int =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_DEVICE_ID, 1)

    fun setDeviceId(value: Int) {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_DEVICE_ID, value).apply()
        log("keyboard deviceId=$value")
    }

    fun facingMode(): FacingMode = runCatching {
        FacingMode.valueOf(appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_FACING_MODE, FacingMode.FOLLOW_INPUT.name)!!)
    }.getOrDefault(FacingMode.FOLLOW_INPUT)

    fun setFacingMode(mode: FacingMode) {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_FACING_MODE, mode.name).apply()
        log("facing mode=$mode (FOLLOW_INPUT is an estimate, not observed game state)")
    }

    fun facing(): Facing = when (facingMode()) {
        FacingMode.LEFT -> Facing.LEFT
        FacingMode.RIGHT -> Facing.RIGHT
        FacingMode.FOLLOW_INPUT -> lastInputFacing
    }

    fun isRetroArch(pkg: String?) = pkg in setOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32")

    fun canRelayDirections() = retroArchForeground && ShizukuManager.liveService() != null &&
        synchronized(directionLock) { directionKeyCodes != null }

    fun notifyDisconnected() {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (ShizukuManager.liveService() == null && SystemClock.elapsedRealtime() - lastHintAt > 3000) {
                lastFeedback = "宏已暂停，请启动 Shizuku 并检查连接"
                android.widget.Toast.makeText(appContext, lastFeedback, android.widget.Toast.LENGTH_SHORT).show()
                lastHintAt = SystemClock.elapsedRealtime()
            }
        }
    }

    fun backendLost() {
        if (retroArchForeground) notifyDisconnected()
        synchronized(directionLock) { directionKeyCodes = null }
        onForegroundPackage(null)
        MacroAccessibilityService.refreshCapture()
    }

    @Synchronized private fun onForegroundPackage(packageName: String?) {
        lastForegroundPackage = packageName
        val wasForeground = retroArchForeground
        val now = isRetroArch(packageName) && ShizukuManager.liveService() != null
        retroArchForeground = now
        if (wasForeground && !now) {
            cancel("left RetroArch")
            synchronized(directionLock) { directionKeyCodes = null }
            MacroAccessibilityService.refreshCapture()
        }
        if (!wasForeground && now) {
            refreshDirectionBindings()
            watchGame(launchId.incrementAndGet())
        }
    }

    /** Resolve on the worker, never read another app's config on the input callback. */
    fun refreshDirectionBindings() {
        val epoch = cancellationEpoch.get()
        worker.execute {
            try {
                val map = resolveKeyMap(directionButtons, refresh = true)
                val keys = directionButtons.map { map.getValue(it) }.toIntArray()
                require(keys.toSet().size == 4) { "direction bindings must be distinct" }
                synchronized(directionLock) {
                    if (epoch != cancellationEpoch.get()) return@execute
                    clearHeldDirections()
                    directionKeyCodes = keys
                    updateDirectionMask(requestedDirectionMask)
                }
                log("direction bindings: $map")
            } catch (t: Exception) {
                synchronized(directionLock) {
                    clearHeldDirections()
                    directionKeyCodes = null
                }
                log("direction bindings unavailable: ${t.message}")
            } finally {
                MacroAccessibilityService.refreshCapture()
            }
        }
    }

    /** Manual diagnostics entry points bypass the foreground check, but never the UDP match. */
    fun trigger(trigger: MacroTrigger, source: String, force: Boolean = false,
                hero: Guardian = guardian(), move: String? = null, testEstimate: Facing? = null,
                testSuperFrames: Int = 0): Boolean {
        val request = TriggerRequest(requestIds.incrementAndGet(), trigger, source, force,
            cancellationEpoch.get(), SystemClock.elapsedRealtimeNanos(), testEstimate ?: facing(),
            if (requests.isRunning()) lastGame else null, hero, move ?: guardianBinding(hero, trigger),
            facingMode() == FacingMode.FOLLOW_INPUT, testEstimate, testSuperFrames)
        val admission = requests.offer(request)
        log("request=${request.id} $source admission=$admission facing=${request.facing}")
        if (admission != TriggerAdmission.START) return true
        worker.execute {
            try {
                var current: TriggerRequest? = request
                while (current != null) {
                    awaitRecovery(current)
                    current = requests.nextOrFinish()
                }
            } finally {
                synchronized(directionLock) { updateDirectionMask(requestedDirectionMask) }
            }
        }
        return true
    }

    /** Legacy call shape used by the UI/debug receiver: false=R3, true=L3. */
    fun trigger(mirror: Boolean, source: String, force: Boolean = false): Boolean =
        trigger(if (mirror) MacroTrigger.L3 else MacroTrigger.R3, source, force)

    fun cancel(reason: String) {
        cancellationEpoch.incrementAndGet()
        requests.cancelPending()
        log("cancel: $reason")
        synchronized(directionLock) { requestedDirectionMask = 0 }
        clearHeldDirections()
        runCatching { ShizukuManager.service?.cancel() }
            .onFailure { log("cancel failed: ${it.javaClass.simpleName}: ${it.message}") }
    }

    /**
     * App-level direction relay for controller axes that RetroArch 1.22.2's
     * Android driver does not turn into D-pad input (observed with GameSir X5
     * Lite ABS_HAT0X and left-stick ABS_X).
     *
     * mask bit 0=up, 1=down, 2=left, 3=right. The relay uses the same keyboard
     * codes RetroArch has bound to input_player1_{up,down,left,right}, so the
     * core sees ordinary RetroPad directions. It deliberately uses a separate
     * held-key path in UserService so it does not conflict with macro timelines.
     */
    fun updateDirectionMask(mask: Int) {
        synchronized(directionLock) {
            requestedDirectionMask = if (retroArchForeground) mask and 0xF else 0
            when (requestedDirectionMask and 12) {
                4 -> lastInputFacing = Facing.LEFT
                8 -> lastInputFacing = Facing.RIGHT
            }
            val wanted = if (injecting) 0 else requestedDirectionMask
            if (wanted == heldDirectionMask) return
            val keys = directionKeyCodes ?: return
            val service = ShizukuManager.service
            if (service == null) {
                if (heldDirectionMask != 0 || wanted != 0)
                    log("directions 0x${Integer.toHexString(heldDirectionMask)} -> 0x${Integer.toHexString(wanted)}: UserService 未绑定")
                heldDirectionMask = 0
                return
            }
            try {
                for (i in 0 until 4) {
                    val bit = 1 shl i
                    if ((heldDirectionMask and bit) != 0 && (wanted and bit) == 0)
                        service.releaseDirectionKey(keys[i])
                    if ((heldDirectionMask and bit) == 0 && (wanted and bit) != 0)
                        service.holdDirectionKey(keys[i], InputDevice.SOURCE_KEYBOARD, deviceId())
                }
                log("held directions 0x${Integer.toHexString(heldDirectionMask)} -> 0x${Integer.toHexString(wanted)}")
                heldDirectionMask = wanted
            } catch (t: Throwable) {
                log("directions relay error: ${t.javaClass.simpleName}: ${t.message}")
                heldDirectionMask = 0
                runCatching { service.releaseAllDirectionKeys() }
            }
        }
    }

    fun clearHeldDirections() {
        synchronized(directionLock) {
            if (heldDirectionMask == 0) return
            runCatching { ShizukuManager.service?.releaseAllDirectionKeys() }
            log("clear held directions 0x${Integer.toHexString(heldDirectionMask)}")
            heldDirectionMask = 0
        }
    }

    fun configFile(): File = File(CONFIG_PATH)

    /** Read the actual RA keyboard config and resolve the requested RetroPad buttons. */
    fun resolveKeyMap(buttons: Set<RetroPadButton>, refresh: Boolean = false): Map<RetroPadButton, Int> {
        val config = synchronized(configLock) {
            if (!refresh && cachedConfig != null) cachedConfig!! else {
                val file = configFile()
                val text = if (file.canRead()) file.readText() else {
                    log("RA config direct read denied (scoped storage); reading via Shizuku UserService")
                    ShizukuManager.readText(CONFIG_PATH)
                }
                RetroArchKeyboard.parseConfig(text).also { cachedConfig = it }
            }
        }
        return RetroArchKeyboard.resolveKeyMap(config, buttons)
    }

    // Setup checks the six common layouts. Other actions validate extra keys when selected.
    fun describeKeyMap(): String {
        val needed = ArcadePack.games
            .flatMap { p -> p.actions.flatMap { a -> Facing.entries.flatMap { MacroProfiles.requiredButtons(a, it) } } }
            .toSet()
        val map = resolveKeyMap(needed, refresh = true)
        require(map.values.distinct().size == map.size) { "RetroArch 方向、攻击和跳跃键不可重复" }
        return map.entries.joinToString(", ") { "${it.key}->${it.value}" }
    }

    private fun awaitRecovery(initial: TriggerRequest) {
        var request = initial
        var waited = false
        while (recoveryEnabled() && request.epoch == cancellationEpoch.get()) {
            val remaining = recovery.remaining(request.trigger, request.epoch, SystemClock.elapsedRealtimeNanos(), request.hero, request.move)
            if (remaining <= 0) break
            if (!waited) {
                request = request.copy(expectedGame = lastGame)
                synchronized(directionLock) { updateDirectionMask(requestedDirectionMask) }
                waited = true
            }
            SystemClock.sleep((remaining / 1_000_000).coerceIn(1, 16))
            val newer = requests.pollPending() ?: continue
            recordAttempt(request, "REPLACED_DURING_RECOVERY")
            request = newer
        }
        // A direction change during a buffered repeat can turn the player before injection.
        runTrigger(if (request.follow && request.testEstimate == null) request.copy(facing = lastInputFacing) else request, waited)
    }

    private fun runTrigger(request: TriggerRequest, waited: Boolean) {
        val trigger = request.trigger
        val source = "request=${request.id} ${request.source}"
        val epoch = request.epoch
        val force = request.force
        val preparationStarted = SystemClock.elapsedRealtimeNanos()
        try {
            if (epoch != cancellationEpoch.get()) {
                recordAttempt(request, "CANCELLED_BEFORE_PREPARATION")
                return
            }
            if (preparationStarted - request.receivedNanos > (if (waited) 1_750_000_000L else 1_000_000_000L)) {
                recordAttempt(request, "EXPIRED_PENDING_TRIGGER")
                return
            }
            val service = ShizukuManager.service ?: run {
                log("$source: Shizuku UserService 未绑定")
                recordAttempt(request, "BACKEND_UNAVAILABLE")
                return
            }
            if (!force && !verifyForegroundNow()) {
                recordAttempt(request, "BLOCKED_FOREGROUND")
                return
            }
            val generation = service.cancellationGeneration
            val game = RetroArchGameResolver().getCurrentGame()
            lastGame = game
            if (game == null) {
                log("$source: UDP GET_STATUS 没返回 PLAYING 游戏")
                recordAttempt(request, "BLOCKED_GAME_STATE")
                return
            }
            if (request.expectedGame != null && (request.expectedGame.core != game.core || request.expectedGame.romStem != game.romStem)) {
                recordAttempt(request, "GAME_CHANGED_WHILE_QUEUED")
                return
            }
            val profile = MacroProfiles.find(game)
            if (profile == null) {
                log("$source: 当前游戏无匹配 profile core=${game.core} rom=${game.rom} crc=${game.crc32}")
                recordAttempt(request, "NO_PROFILE")
                return
            }
            val guardianGame = profile.id == GrdiansCombo.ID
            val base = if (guardianGame) GuardianMoves.actions(request.hero).firstOrNull { it.id == request.move }
                else if (BuildConfig.DEBUG && profile.id == WofHero.ID && request.move.startsWith("wof:"))
                    WofHero.entries.find { request.move == "wof:${it.name}" }?.defaults()?.keys?.get(trigger)?.let { profile.action(it) }
                else if (profile in ArcadePack.games) arcadeLayout(profile).keys[trigger]?.let { profile.action(it) }
                else profile.actionFor(trigger)
            val action = if (guardianGame && request.follow && base != null) GuardianMoves.adaptive(base, request.hero) else base
            if (action == null) {
                log("$source: trigger=${trigger.token} 未绑定 profile=${profile.id}")
                recordAttempt(request, "UNBOUND_TRIGGER")
                return
            }
            val mirror = action.shouldMirror(request.facing)
            val keyMap = resolveKeyMap(MacroProfiles.requiredButtons(action, request.facing))
            require(keyMap.values.distinct().size == keyMap.size) { "Conflicting keyboard bindings for ${action.id}" }
            val steps = if (BuildConfig.DEBUG && guardianGame && action.id == "super" &&
                request.testSuperFrames in 1..8) GuardianMoves.probeSuper(action, request.testSuperFrames)
                else action.steps
            val timeline = MacroScheduler.compile(
                steps, profile.fps, mirrorHorizontal = mirror, keyMap = keyMap
            )
            val offsets = timeline.map { it.offsetNanos }.toLongArray()
            val actions = timeline.map {
                if (it.action == KeyAction.DOWN) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
            }.toIntArray()
            val keys = timeline.map { it.keyCode }.toIntArray()
            if (epoch != cancellationEpoch.get() || (!force && !verifyForegroundNow())) {
                log("$source: cancelled during preparation")
                recordAttempt(request, "CANCELLED_DURING_PREPARATION")
                return
            }
            injecting = true
            clearHeldDirections()
            val started = SystemClock.elapsedRealtimeNanos()
            log("$source: execute profile=${profile.id} action=${action.id} " +
                    "mirror=$mirror facing=${request.facing} events=${timeline.size} " +
                    "keyMap=${keyMap.entries.joinToString(",")} deviceId=${deviceId()}")
            val report = JSONObject(service.execute(offsets, actions, keys, InputDevice.SOURCE_KEYBOARD,
                deviceId(), generation, (1_000_000_000.0 / profile.fps).toLong().coerceAtLeast(1)))
            if (report.getString("outcome") == "COMPLETED_INPUT") {
                recovery.completed(profile.id, trigger, epoch, started, request.hero, action.id)
            }
            if (steps !== action.steps) report.put("testSuperFrames", request.testSuperFrames)
            if (guardianGame) report.put("guardian", request.hero.name).put("followInput", request.follow)
                .put("adaptiveHorizontal", action !== base)
            report.put("profileId", profile.id).put("actionId", action.id).put("fps", profile.fps)
                .put("startedNanos", started).put("waitedForRecovery", waited)
                .put("queueNanos", preparationStarted - request.receivedNanos)
                .put("mirrorHorizontal", mirror).put("keyMap", JSONObject(keyMap.mapKeys { it.key.token }))
                .put("configSource", CONFIG_PATH).put("timebase", "host_elapsed_realtime_not_emulator_frames")
                .put("preparationNanos", started - preparationStarted)
            recordAttempt(request, report.getString("outcome"), report)
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
            log("$source: outcome=${report.getString("outcome")} elapsed=${elapsedMs}ms lateNs=${report.getLong("maxLatenessNanos")} cleanupFailures=${report.getInt("cleanupFailures")}; game result unverified")
        } catch (t: Throwable) {
            log("$source error: ${t.javaClass.simpleName}: ${t.message}")
            recordAttempt(request, "ERROR", JSONObject().put("error", "${t.javaClass.simpleName}: ${t.message}"))
        } finally {
            injecting = false
        }
    }

    private fun recordAttempt(request: TriggerRequest, outcome: String, report: JSONObject = JSONObject()) {
        lastOutcome = outcome
        val key = ArcadePack.shoulders[request.trigger] ?: request.trigger.token
        when (outcome) {
            "COMPLETED_INPUT" -> lastFeedback = "最近一次 · $key 已发送按键，出招以游戏画面为准"
            "BLOCKED_GAME_STATE" -> hint("$key 未发送 · 请恢复游戏并开启网络命令 55355")
            "NO_PROFILE" -> hint("$key 未发送 · 暂不支持 ${lastGame?.romStem} 或当前核心")
            "BACKEND_UNAVAILABLE" -> hint("请返回 RetroMacro 重连 Shizuku")
            "ERROR" -> hint("$key 出错 · 请检查键位与 Shizuku 连接")
        }
        report.put("requestId", request.id).put("sessionId", sessionId).put("outcome", outcome).put("trigger", request.trigger.token)
            .put("facing", request.facing.name).put("sourceLabel", request.source)
            .put("triggerNanos", request.receivedNanos).put("appVersion", BuildConfig.VERSION_NAME)
            .put("appBuildCode", BuildConfig.VERSION_CODE)
            .put("gameResult", "UNVERIFIED")
        runCatching {
            val json = report.toString()
            File(appContext.filesDir, "last-execution.json").writeText(json)
            val history = File(appContext.filesDir, "execution-history.jsonl")
            if (history.length() + json.length > 2_000_000) {
                File(appContext.filesDir, "execution-history.previous.jsonl").writeText(history.readText())
                history.writeText("")
            }
            history.appendText(json + "\n")
        }
        log("request=${request.id} result=$outcome (gameResult=UNVERIFIED)")
    }
}
