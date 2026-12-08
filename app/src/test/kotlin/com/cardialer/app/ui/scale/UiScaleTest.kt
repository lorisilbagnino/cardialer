package com.cardialer.app.ui.scale

import org.junit.Assert.assertEquals
import org.junit.Test

class UiScaleTest {
    private fun auto(w: Int, h: Int, dpi: Int) = UiScale.auto(DisplaySpec(w, h, dpi))

    @Test fun reference1024x600() = assertEquals(1.0f, auto(1024, 600, 160), 0.001f)
    @Test fun atoto1280x720() = assertEquals(1.2f, auto(1280, 720, 160), 0.001f)
    @Test fun wide1920x720() = assertEquals(1.2f, auto(1920, 720, 160), 0.001f)
    @Test fun portrait720x1280() = assertEquals(1.2f, auto(720, 1280, 160), 0.001f)
    @Test fun hiRes2000x1200at240() = assertEquals(1.35f, auto(2000, 1200, 240), 0.001f)
    @Test fun wrongDensityIsClampedToMin() = assertEquals(0.75f, auto(1024, 600, 240), 0.001f)
    @Test fun hugeScreenIsClampedToMax() = assertEquals(1.5f, auto(3840, 2160, 160), 0.001f)
}
