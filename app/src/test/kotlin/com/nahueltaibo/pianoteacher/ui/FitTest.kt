package com.nahueltaibo.pianoteacher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FitTest {
    @Test fun `the screens the design was made for are drawn at their own size`() {
        assertEquals(1f, fit(960, 600), 0f); assertEquals(1f, fit(854, 384), 0f)
    }
    @Test fun `a larger tablet gets everything larger`() = assertEquals(1.333f, fit(1333, 800), 0.001f)
    @Test fun `a squarer tablet is limited by its width`() = assertEquals(1.067f, fit(1024, 768), 0.001f)
    @Test fun `a smaller phone gets everything a little smaller`() = assertEquals(0.9375f, fit(780, 360), 0.03f)
}
