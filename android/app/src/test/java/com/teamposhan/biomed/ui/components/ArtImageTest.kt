package com.teamposhan.biomed.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtImageTest {
    @Test fun `sampling never drops below the displayed size`() {
        assertEquals(4, sampleSizeFor(720, 138))
        assertEquals(1, sampleSizeFor(720, 720))
        assertEquals(1, sampleSizeFor(720, 1080))
        assertEquals(1, sampleSizeFor(-1, 100))
    }
}
