package com.teamposhan.biomed.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadAloudTest {
    /** One sentence at a time, so a long page can be stopped and starts without a wait. */
    @Test fun `text is read sentence by sentence in every script`() {
        assertEquals(listOf("Sit down.", "Is the light good?", "Start"), sentencesOf("Sit down. Is the light good?\nStart"))
        assertEquals(listOf("बैठ जाइए।", "शुरू करें।"), sentencesOf("बैठ जाइए। शुरू करें।"))
        assertEquals(listOf("Weighs 8.5 kg."), sentencesOf("Weighs 8.5 kg."))
    }

    @Test fun `the voice follows the words, not the phone`() {
        assertEquals("te", localeOf("బిడ్డ పేరు Asha").language)
        assertEquals("hi", localeOf("बच्चे का नाम").language)
        assertEquals("en", localeOf("Asha, 14 months").language)
    }
}
