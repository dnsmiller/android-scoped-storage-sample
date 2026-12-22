package com.sample.scoped_storage.modules.app_storage

import android.app.Application
import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.platform.app.InstrumentationRegistry
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.data.ComponentToast
import com.sample.scoped_storage.core.data.CurrentTimeImpl
import com.sample.scoped_storage.core.data.LoggerImpl
import com.sample.scoped_storage.core.data.SessionLogs
import com.sample.scoped_storage.core.koin
import com.sample.scoped_storage.core.utils.ComponentFactory
import com.sample.scoped_storage.modules.app_storage.data.AppStorageGateway
import com.sample.scoped_storage.modules.app_storage.data.StorageSnapshot
import com.sample.scoped_storage.modules.app_storage.data.StorageUnavailableException
import com.sample.scoped_storage.modules.app_storage.domain.FileName
import com.sample.scoped_storage.modules.app_storage.domain.FileNameWithContent
import com.sample.scoped_storage.modules.app_storage.ui.AppStorageComponent
import com.sample.scoped_storage.modules.app_storage.ui.DirectoryState
import com.sample.scoped_storage.modules.app_storage.ui.RealAppStorageComponent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class AppStorageComponentTest {
    private val internal = Storage("internal", 100)
    private val external = Storage("external", 200)
    private val messages = mutableListOf<Int>()
    private val toast = ComponentToast { messages += it }

    private class Storage(val name: String, val bytes: Long) : AppStorageGateway {
        var snapshot: suspend () -> StorageSnapshot =
            { StorageSnapshot(listOf(FileName(name)), bytes) }

        var write: suspend () -> FileName = { FileName(name) }
        var read: suspend () -> FileNameWithContent = { FileNameWithContent(name, "text") }
        var remove: suspend () -> Unit = {}
        override suspend fun load() = snapshot()
        override suspend fun writeLog(session: SessionLogs) = write()
        override suspend fun openFile(fileName: String) = read()
        override suspend fun removeFile(fileName: String) = remove()
    }

    private fun checkScreen(test: suspend AppStorageComponent.() -> Unit) =
        runBlocking(Dispatchers.Main) {
            val lifecycle = LifecycleRegistry()
            lifecycle.resume()
            try {
                val screen = RealAppStorageComponent(
                    DefaultComponentContext(lifecycle),
                    toast,
                    LoggerImpl(CurrentTimeImpl()),
                    internal,
                    external
                )
                withTimeout(5000) { screen.test() }
            } finally {
                lifecycle.destroy()
            }
        }

    @Test
    fun lateRefreshCannotMixVolumesEvenAfterSwitchingBack() {
        val previous = CompletableDeferred<StorageSnapshot>()
        internal.snapshot = { withContext(NonCancellable) { previous.await() } }
        checkScreen {
            assertEquals(DirectoryState.Loading, directory)
            onStorageSelected(false)
            assertEquals("external", ready.files.single().name)
            assertEquals("200 B", ready.availableSpace)
            internal.snapshot = { StorageSnapshot(listOf(FileName("current")), 300) }
            onStorageSelected(true)
            previous.complete(StorageSnapshot(listOf(FileName("stale")), 100))
            yield()
            assertEquals("current", ready.files.single().name)
            assertEquals("300 B", ready.availableSpace)
        }
    }

    @Test
    fun unavailableVolumeClearsOldStateAndAllowsRetry() = checkScreen {
        external.snapshot = { throw StorageUnavailableException() }
        onStorageSelected(false)
        assertEquals(DirectoryState.Unavailable, directory)
        external.snapshot = { StorageSnapshot(emptyList(), 0) }
        onRetryClick()
        assertTrue(ready.files.isEmpty())
        assertEquals("0 B", ready.availableSpace)
    }

    @Test
    fun fullDiskAndFailedDeletionDoNotReportSuccess() = checkScreen {
        internal.write = { throw IOException(ErrnoException("write", OsConstants.ENOSPC)) }
        onSaveLogClick()
        internal.remove = { throw IOException("delete failed") }
        onFileRemoveClick("internal")
        assertEquals(
            listOf(R.string.app_storage_no_space, R.string.app_storage_remove_failed),
            messages
        )
        assertEquals("internal", ready.files.single().name)
    }

    @Test
    fun missingFileClosesViewerAndRefreshesList() = checkScreen {
        internal.read = { throw FileNotFoundException() }
        internal.snapshot = { StorageSnapshot(emptyList(), 200) }
        onFileOpenClick("internal")
        assertFalse(isShowFileContent)
        assertNull(selectedFile)
        assertTrue(ready.files.isEmpty())
        assertEquals(R.string.app_storage_file_missing, messages.single())
    }

    @Test
    fun switchingDoesNotRedirectPendingWritesOrReopenOldFiles() = checkScreen {
        val read = CompletableDeferred<FileNameWithContent>()
        val write = CompletableDeferred<FileName>()
        internal.read = { withContext(NonCancellable) { read.await() } }
        internal.write = { write.await() }
        external.write = { error("Write redirected to external storage") }
        onSaveLogClick()
        onFileOpenClick("internal")
        onStorageSelected(false)
        read.complete(FileNameWithContent("internal", "late"))
        write.complete(FileName("saved"))
        yield()
        assertFalse(isShowFileContent)
        assertNull(selectedFile)
        assertTrue(messages.isEmpty())
        assertEquals("external", ready.files.single().name)
        assertEquals("200 B", ready.availableSpace)
    }

    @Test
    fun realBindingsSaveReadAndRemoveInBothAppDirectories() = runBlocking(Dispatchers.Main) {
        val app =
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val lifecycle = LifecycleRegistry()
        lifecycle.resume()
        try {
            val screen = app.koin.get<ComponentFactory>()
                .createAppStorageComponent(DefaultComponentContext(lifecycle))
            for (useInternal in listOf(true, false)) {
                screen.onStorageSelected(useInternal)
                waitFor { screen.directory != DirectoryState.Loading }
                val before = screen.ready.files.map { it.name }.toSet()
                screen.onSaveLogClick()
                waitFor { screen.ready.files.any { it.name !in before } }
                val saved = screen.ready.files.single { it.name !in before }.name
                try {
                    withContext(Dispatchers.IO) {
                        val root = if (useInternal) app.filesDir else requireNotNull(
                            app.getExternalFilesDir(null)
                        )
                        assertTrue(File(root, "logs/$saved").isFile)
                    }
                    screen.onFileOpenClick(saved)
                    waitFor { screen.selectedFile != null }
                    assertTrue(requireNotNull(screen.selectedFile).content.contains("Init AppStorageComponent"))
                } finally {
                    screen.onContentBack()
                    screen.onFileRemoveClick(saved)
                    waitFor { screen.ready.files.none { it.name == saved } }
                }
                assertEquals(before, screen.ready.files.map { it.name }.toSet())
            }
        } finally {
            lifecycle.destroy()
        }
    }

    private val AppStorageComponent.ready get() = directory as DirectoryState.Ready

    private suspend fun waitFor(condition: () -> Boolean) {
        withTimeout(10000) { while (!condition()) delay(10) }
    }
}
