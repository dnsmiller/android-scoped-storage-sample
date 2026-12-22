package com.sample.scoped_storage.modules.file_picker

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.data.ComponentToast
import com.sample.scoped_storage.core.data.CurrentTimeImpl
import com.sample.scoped_storage.core.data.LoggerImpl
import com.sample.scoped_storage.core.ui.launchSystemActivity
import com.sample.scoped_storage.core.ui.widgets.EditTextDialogData
import com.sample.scoped_storage.modules.file_picker.data.FilePickerGateway
import com.sample.scoped_storage.modules.file_picker.domain.DocumentFile
import com.sample.scoped_storage.modules.file_picker.domain.PickedMedia
import com.sample.scoped_storage.modules.file_picker.ui.Picker
import com.sample.scoped_storage.modules.file_picker.ui.RealFilePickerComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException

class FilePickerComponentTest {
    private val registry = LifecycleRegistry()
    private val first = "content://sample.provider/document/first".toUri()
    private val second = "content://sample.provider/document/second".toUri()
    private val last = "content://sample.provider/document/last".toUri()
    private val renamed = "content://sample.provider/document/renamed".toUri()
    private val original = listOf(first, second, last)
    private val messages = mutableListOf<Int>()
    private var renameResult: Uri? = renamed
    private var deleteResult = true
    private var renamedFile: Uri? = null
    private var unavailable: Uri? = null
    private var lostDuringRename = false

    private val gateway = object : FilePickerGateway {
        override suspend fun openDocument(uri: Uri): DocumentFile {
            if (uri == unavailable) throw SecurityException()
            val flags = Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
            val name = if (uri == renamedFile) {
                "provider-name.txt"
            } else {
                uri.lastPathSegment
            }
            return DocumentFile(uri, name, null, flags, "text/plain", 7, null, null, null)
        }

        override suspend fun openPickedMedia(uri: Uri): PickedMedia {
            if (uri == unavailable) {
                throw FileNotFoundException()
            }
            return PickedMedia(uri, "photo", "image/jpeg", null)
        }

        override suspend fun renameDocument(uri: Uri, documentName: String): Uri? {
            assertEquals(second, uri)
            assertEquals("requested.txt", documentName)
            if (lostDuringRename) throw FileNotFoundException()
            renamedFile = renameResult
            return renameResult
        }

        override suspend fun removeDocument(uri: Uri) = deleteResult
    }

    private fun checkPicker(test: RealFilePickerComponent.() -> Unit) =
        runBlocking(Dispatchers.Main) {
            val toast = ComponentToast { messages += it }
            val component = RealFilePickerComponent(
                DefaultComponentContext(registry), toast, LoggerImpl(CurrentTimeImpl()), gateway
            )
            registry.resume()
            try {
                component.test()
            } finally {
                registry.destroy()
            }
        }

    private fun RealFilePickerComponent.rename() {
        onDocumentsPicked(original)
        onOpenRenameDialogClick(second)
        val dialog = dialogData as EditTextDialogData
        dialog.onTextChanged("requested.txt")
        requireNotNull(dialog.onAcceptClick).invoke()
    }

    @Test
    fun renameReplacesOnlyOneUriAndReloadsMetadata() = checkPicker {
        rename()
        assertEquals(listOf(first, renamed, last), files.map { it.uri })
        assertEquals("provider-name.txt", files[1].name)
        assertEquals(listOf(R.string.file_picker_file_renamed), messages)
    }

    @Test
    fun renameCanKeepTheOriginalUri() = checkPicker {
        renameResult = second
        rename()
        assertEquals(original, files.map { it.uri })
        assertEquals("provider-name.txt", files[1].name)
    }

    @Test
    fun nullOrMissingDocumentDoesNotMeanRenameSucceeded() = checkPicker {
        renameResult = null
        rename()
        lostDuringRename = true
        rename()
        assertEquals(original, files.map { it.uri })
        assertEquals(List(2) { R.string.file_picker_file_rename_error }, messages)
        assertEquals(Picker.Document, retryPicker)
    }

    @Test
    fun inaccessibleRenamedFileDoesNotRevertToTheOldUri() = checkPicker {
        unavailable = renamed
        rename()
        assertEquals(listOf(first, renamed, last), files.map { it.uri })
        assertFalse(files[1].canDelete)
        assertEquals(Picker.Document, retryPicker)
    }

    @Test
    fun removeOnlyAfterProviderSuccess() = checkPicker {
        onDocumentsPicked(original)
        deleteResult = false
        onOpenRemoveDialogClick(second)
        requireNotNull(dialogData?.onAcceptClick).invoke()
        assertEquals(original, files.map { it.uri })
        assertEquals(R.string.file_picker_file_remove_error, messages.single())
        deleteResult = true
        onOpenRemoveDialogClick(second)
        requireNotNull(dialogData?.onAcceptClick).invoke()
        assertEquals(listOf(first, last), files.map { it.uri })
        assertNull(retryPicker)
    }

    @Test
    fun cancelledSelectionPreservesFilesAndRevokedUriDoesNotBreakOtherReads() = checkPicker {
        onDocumentsPicked(original)
        onDocumentsPicked(emptyList())
        assertEquals(original, files.map { it.uri })
        unavailable = second
        onDocumentsPicked(original)
        assertEquals(listOf(first, last), files.map { it.uri })
        assertEquals(Picker.MultipleDocuments, retryPicker)
    }

    @Test
    fun resumeRechecksTheVisualGrantWithoutSwitchingToDocumentMode() = checkPicker {
        onVisualMediaPicked(first)
        registry.pause()
        unavailable = first
        registry.resume()
        assertTrue(files.isEmpty())
        assertEquals(Picker.VisualMedia, retryPicker)
        unavailable = null
        onVisualMediaPicked(first)
        assertNull(retryPicker)
        assertFalse(files.single().canDelete)
    }

    @Test
    fun failedPickerLaunchKeepsSelectionAndRetryUntilTheNextSuccess() = checkPicker {
        unavailable = second
        onDocumentsPicked(original)
        launchSystemActivity(::onPickerLaunchFailed) { throw ActivityNotFoundException() }
        launchSystemActivity(::onPickerLaunchFailed) { throw SecurityException() }
        assertEquals(List(2) { R.string.file_picker_launch_failed }, messages)
        assertEquals(listOf(first, last), files.map { it.uri })
        assertEquals(Picker.MultipleDocuments, retryPicker)

        unavailable = null
        launchSystemActivity(::onPickerLaunchFailed) { onDocumentsPicked(original) }
        assertEquals(original, files.map { it.uri })
        assertNull(retryPicker)
        assertEquals(2, messages.size)
    }

    @Test
    fun visualFallbackDoesNotExposeDocumentActions() = checkPicker {
        onVisualMediaPicked(first)
        assertEquals("photo", files.single().name)
        onOpenRemoveDialogClick(first)
        assertNull(dialogData)
        onOpenRenameDialogClick(first)
        assertNull(dialogData)
        unavailable = first
        onVisualMediaPicked(first)
        assertEquals(Picker.VisualMedia, retryPicker)
    }
}
