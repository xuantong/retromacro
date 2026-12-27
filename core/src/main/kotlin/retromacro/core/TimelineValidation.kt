package retromacro.core

/** Bounds and balanced transitions are checked again at the privileged IPC boundary. */
object TimelineValidation {
    val MAX_EVENTS = MacroScheduler.MAX_STEPS * RetroPadButton.entries.size * 2

    fun validate(offsets: LongArray, actions: IntArray, keys: IntArray) {
        require(offsets.size == actions.size && actions.size == keys.size) { "timeline arrays must have the same length" }
        require(offsets.isNotEmpty() && offsets.size <= MAX_EVENTS) { "invalid timeline event count" }
        var previous = 0L
        val held = mutableSetOf<Int>()
        for (i in offsets.indices) {
            require(offsets[i] in previous..MacroScheduler.MAX_TOTAL_NANOS) { "invalid offset at event $i" }
            require(keys[i] > 0) { "invalid key at event $i" }
            when (actions[i]) {
                0 -> require(held.add(keys[i])) { "duplicate key down at event $i" }
                1 -> require(held.remove(keys[i])) { "unmatched key up at event $i" }
                else -> throw IllegalArgumentException("invalid action at event $i")
            }
            previous = offsets[i]
        }
        require(held.isEmpty()) { "timeline leaves keys held" }
    }
}
