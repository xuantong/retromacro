package retromacro.core

/** HAT takes precedence on each axis; never press opposing directions together. */
object ControllerDirections {
    fun mask(hatX: Float, hatY: Float, stickX: Float, stickY: Float): Int {
        fun axis(hat: Float, stick: Float): Float =
            if (hat.isFinite() && kotlin.math.abs(hat) >= 0.5f) hat else stick
        val x = axis(hatX, stickX)
        val y = axis(hatY, stickY)
        return (if (x <= -0.5f) 4 else if (x >= 0.5f) 8 else 0) or
            (if (y <= -0.5f) 1 else if (y >= 0.5f) 2 else 0)
    }
}
