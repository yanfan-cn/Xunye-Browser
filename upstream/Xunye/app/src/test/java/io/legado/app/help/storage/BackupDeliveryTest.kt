package io.legado.app.help.storage

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupDeliveryTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun onlyRequestedDestinationsRunAndCompletionIsLast() = runBlocking {
        for ((mode, expected) in mapOf("local" to "LC", "webdav" to "RC", "both" to "LRC")) {
            var calls = ""
            BackupDelivery.deliver(mode, { calls += "L" }, { calls += "R" }) { calls += "C" }
            assertEquals(expected, calls)
        }
    }

    @Test
    fun neitherLocalNorRemoteFailureAdvancesTimestamp() = runBlocking {
        for (mode in listOf("local", "webdav", "both")) {
            var completed = false
            val result = runCatching {
                BackupDelivery.deliver(mode, {
                    if (mode == "local") throw IOException()
                }, { throw IOException() }) { completed = true }
            }
            assertTrue(result.exceptionOrNull() is IOException)
            assertFalse(completed)
        }
    }

    @Test
    fun invalidArchiveLeavesOriginalIntactAndNoPartFiles() {
        val target = folder.newFile("backup.zip").apply { writeText("old") }
        val source = folder.newFile("tmp_backup.zip")
        assertTrue(runCatching { BackupDelivery.replace(source, folder.root, target.name) }.isFailure)
        assertEquals("old", target.readText())
        source.writeText("new")
        BackupDelivery.replace(source, folder.root, target.name)
        assertEquals("new", target.readText())
        assertEquals(2, folder.root.listFiles()!!.size)
    }
}
