package com.teamposhan.biomed.data.local

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JsonFileStoreTest {
    @get:Rule val dir = TemporaryFolder()

    private fun store() = JsonFileStore(dir.root, "t.json", ListSerializer(Int.serializer())) { emptyList() }

    @Test fun `after a flush the newest queued value is on disk`() {
        val s = store()
        repeat(200) { round ->
            for (i in 0..20) s.writeLater(listOf(round, i))
            s.flush()
            assertEquals(listOf(round, 20), store().read())
        }
    }

    @Test fun `queued values reach the disk without a flush`() {
        store().writeLater(listOf(7))
        val deadline = System.currentTimeMillis() + 5_000
        while (store().read() != listOf(7) && System.currentTimeMillis() < deadline) Thread.sleep(10)
        assertEquals(listOf(7), store().read())
    }

    @Test fun `a corrupt file falls back to the previous good write`() {
        store().write(listOf(1))
        store().write(listOf(2))
        File(dir.root, "t.json").writeText("{broken")
        assertEquals(listOf(1), store().read())
    }

    /** The next save would write over it, and with it the last chance of rescuing the record. */
    @Test fun `a file nobody can read is kept under another name`() {
        File(dir.root, "t.json").writeText("[1,2")
        val s = store()
        assertEquals(emptyList<Int>(), s.read())
        s.write(listOf(9)); s.write(listOf(10))
        assertEquals("[1,2", File(dir.root, "t.json.unreadable").readText())
        assertEquals(listOf(10), store().read())
    }
}
