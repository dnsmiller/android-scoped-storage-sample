package com.sample.scoped_storage.modules.app_storage

import com.sample.scoped_storage.core.data.SessionLogs
import com.sample.scoped_storage.modules.app_storage.data.FileAppStorageGateway
import com.sample.scoped_storage.modules.app_storage.data.InsufficientSpaceException
import com.sample.scoped_storage.modules.app_storage.data.StorageUnavailableException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import kotlin.test.assertFailsWith

class FileAppStorageGatewayTest {
    @get:Rule
    val temp = TemporaryFolder()
    private val timestamp = "21.12.2026 10:00:00"

    @Test
    fun concurrentSavesInTheSameSecondNeverOverwriteEachOther() = runTest {
        val storage = FileAppStorageGateway({ 4096L }) { temp.root }
        val saved = (1..8).map { index ->
            async {
                val content = "log $index\ntest \u2713\n"
                storage.writeLog(SessionLogs(timestamp, content)) to content
            }
        }.awaitAll()

        assertEquals(8, saved.map { it.first }.distinct().size)
        assertEquals(8, storage.load().files.size)
        for ((file, content) in saved) {
            assertEquals(content, storage.openFile(file.name).content)
            storage.removeFile(file.name)
        }
        assertTrue(storage.load().files.isEmpty())
    }

    @Test
    fun unavailableVolumeCanReturnWithoutRecreatingTheGateway() = runTest {
        var root: File? = null
        val storage = FileAppStorageGateway({ 512L }) { root }
        assertFailsWith<StorageUnavailableException> {
            storage.load()
        }
        assertFailsWith<StorageUnavailableException> {
            storage.writeLog(SessionLogs(timestamp, "text"))
        }
        root = temp.root
        assertEquals(512L, storage.load().availableBytes)
    }

    @Test
    fun insufficientSpaceUsesUtf8ByteCountAndKeepsPreviousLog() = runTest {
        var space = 4096L
        val storage = FileAppStorageGateway({ space }) { temp.root }
        val saved = storage.writeLog(SessionLogs(timestamp, "original"))
        space = 1L
        assertFailsWith<InsufficientSpaceException> {
            storage.writeLog(SessionLogs(timestamp, "\u00A2")) // Two bytes in UTF-8.
        }
        assertEquals(listOf(saved), storage.load().files)
        assertEquals("original", storage.openFile(saved.name).content)
    }

    @Test
    fun unrelatedFilesAreExcludedFromListingOpeningAndDeletion() = runTest {
        val storage = FileAppStorageGateway({ 4096L }) { temp.root }
        val legacy = temp.newFile("log $timestamp.txt").apply { writeText("legacy") }
        val other = temp.newFile("private.txt").apply { writeText("unrelated") }
        temp.newFolder("logs")
        temp.newFile("logs/other.txt")
        temp.newFolder("log 21.12.2026 10:00:01.txt")
        assertEquals(listOf(legacy.name), storage.load().files.map { it.name })
        assertEquals("legacy", storage.openFile(legacy.name).content)
        for (name in listOf(other.name, "../private.txt", "logs/other.txt", "other.txt")) {
            assertFailsWith<FileNotFoundException> {
                storage.openFile(name)
            }
            assertFailsWith<FileNotFoundException> {
                storage.removeFile(name)
            }
        }
        storage.removeFile(legacy.name)
        assertEquals("unrelated", other.readText())
        assertFailsWith<FileNotFoundException> {
            storage.removeFile(legacy.name)
        }
    }

    @Test
    fun unreadableLogDirectoryIsNotAnEmptyListing() = runTest {
        val storage = FileAppStorageGateway({ 4096L }) { temp.root }
        temp.newFile("logs")
        assertFailsWith<StorageUnavailableException> {
            storage.load()
        }
        assertFailsWith<StorageUnavailableException> {
            storage.writeLog(SessionLogs(timestamp, "new"))
        }
    }
}
