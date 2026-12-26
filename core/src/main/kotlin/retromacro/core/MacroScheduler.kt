package retromacro.core

import kotlin.math.roundToLong

/**
 * Expands MAME-style frame steps into a single-shot, absolute-offset key timeline.
 *
 * This is the only macro timing logic in the MVP. It is deliberately pure so it can
 * be unit-tested without Android. `early_cancel`/`loop` from the v0.4 schema are
 * NOT implemented here yet; the MVP accepts single-shot macros only.
 */
object MacroScheduler {
    const val MAX_STEPS = 128
    const val MAX_TOTAL_NANOS = 5_000_000_000L

    fun compile(
        steps: List<MacroStep>,
        fps: Double,
        mirrorHorizontal: Boolean,
        keyMap: Map<RetroPadButton, Int>
    ): List<ScheduledKeyAction> {
        require(fps.isFinite() && fps > 0.0) { "fps must be a positive finite number" }
        require(steps.isNotEmpty()) { "macro must have at least one step" }
        require(steps.size <= MAX_STEPS) { "macro has too many steps (max $MAX_STEPS)" }

        var totalFrames = 0L
        for ((i, step) in steps.withIndex()) {
            require(step.delay >= 0) { "step[$i].delay must be >= 0" }
            require(step.duration >= 1) { "step[$i].duration must be >= 1" }
            totalFrames += step.delay.toLong() + step.duration.toLong()
        }
        val frameNanos = 1_000_000_000.0 / fps
        require(totalFrames * frameNanos <= MAX_TOTAL_NANOS.toDouble()) {
            "macro is too long (max 5 seconds)"
        }

        fun nanosAt(frame: Long): Long = (frame * frameNanos).roundToLong()

        val timeline = mutableListOf<ScheduledKeyAction>()
        var currentFrame = 0L
        var activeKeys = emptySet<Int>()

        for ((i, step) in steps.withIndex()) {
            // MAME Input Macro semantics: a non-zero delay of the NEXT step comes
            // after the previous step's duration, and previous inputs are released
            // during that delay.
            if (step.delay > 0 && activeKeys.isNotEmpty()) {
                val releaseAt = nanosAt(currentFrame)
                for (k in activeKeys) timeline += ScheduledKeyAction(releaseAt, KeyAction.UP, k)
                activeKeys = emptySet()
            }
            currentFrame += step.delay.toLong()

            val nextKeys = step.inputs.mapTo(linkedSetOf()) { btn ->
                val resolved = if (mirrorHorizontal) btn.mirrorHorizontal() else btn
                keyMap[resolved] ?: throw IllegalArgumentException(
                    "No key mapping for ${step.inputs} (step[$i], resolved $resolved)"
                )
            }
            val stepStart = nanosAt(currentFrame)

            // Diff update: shared keys (e.g. DOWN in DOWN -> DOWN+RIGHT) stay held.
            for (k in activeKeys - nextKeys)
                timeline += ScheduledKeyAction(stepStart, KeyAction.UP, k)
            for (k in nextKeys - activeKeys)
                timeline += ScheduledKeyAction(stepStart, KeyAction.DOWN, k)

            activeKeys = nextKeys
            currentFrame += step.duration.toLong()
        }

        val endAt = nanosAt(currentFrame)
        for (k in activeKeys) timeline += ScheduledKeyAction(endAt, KeyAction.UP, k)
        return timeline
    }
}
