package retromacro.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ControllerDirectionsTest {
    @Test fun `neutral and deadzone do not press anything`() {
        assertEquals(0, ControllerDirections.mask(0f, 0f, 0.49f, -0.49f))
        assertEquals(0, ControllerDirections.mask(Float.NaN, Float.NaN, Float.NaN, Float.NaN))
    }

    @Test fun `stick supports four diagonals`() {
        assertEquals(5, ControllerDirections.mask(0f, 0f, -1f, -1f))
        assertEquals(9, ControllerDirections.mask(0f, 0f, 1f, -1f))
        assertEquals(6, ControllerDirections.mask(0f, 0f, -1f, 1f))
        assertEquals(10, ControllerDirections.mask(0f, 0f, 1f, 1f))
    }

    @Test fun `hat overrides opposing stick independently on each axis`() {
        assertEquals(5, ControllerDirections.mask(-1f, -1f, 1f, 1f))
        assertEquals(10, ControllerDirections.mask(1f, 1f, -1f, -1f))
        assertEquals(9, ControllerDirections.mask(1f, 0f, -1f, -1f))
    }

    @Test fun `threshold is inclusive`() {
        assertEquals(6, ControllerDirections.mask(0f, 0f, -0.5f, 0.5f))
    }
}
