package com.teamposhan.biomed.data

import com.teamposhan.biomed.data.remote.AppUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    private fun page(tag: String, file: String = "poshan-v0.40.0.apk") = """
        {"tag_name":"$tag","body":"## Poshan 0.40.0\n\n- **Bigger pictures** in `every` question\n* See [the guide](https://example.org/x)\n\nmore text",
         "assets":[{"name":"notes.txt","browser_download_url":"https://example.org/notes"},
                   {"name":"$file","browser_download_url":"https://example.org/app","size":1234,"digest":"sha256:ABcd"}]}"""

    @Test fun `a newer version is offered with what is new`() {
        val update = AppUpdate.read(page("v0.40.0"), "0.39.0")!!
        assertEquals("0.40.0", update.version)
        assertEquals("https://example.org/app", update.url)
        assertEquals(1234L, update.bytes)
        assertEquals("ABcd", update.sha256)
        assertEquals(listOf("Bigger pictures in every question", "See the guide"), update.news)
    }

    @Test fun `this version, an older one, or a page without the app offer nothing`() {
        assertNull(AppUpdate.read(page("v0.39.0"), "0.39.0"))
        assertNull(AppUpdate.read(page("v0.37.0"), "0.39.0"))
        assertNull(AppUpdate.read(page("v0.40.0", file = "app.zip"), "0.39.0"))
    }

    @Test fun `versions are compared as numbers`() {
        assertTrue(AppUpdate.newer("0.10.0", "0.9.9"))
        assertTrue(AppUpdate.newer("1.0", "0.99.1"))
        assertTrue(AppUpdate.newer("0.39.1", "0.39"))
        assertFalse(AppUpdate.newer("0.39.0", "0.39"))
        assertFalse(AppUpdate.newer("0.39.0-preview", "0.39.0"))
    }
}
