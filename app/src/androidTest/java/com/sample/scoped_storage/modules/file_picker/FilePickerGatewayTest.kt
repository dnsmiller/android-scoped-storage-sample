package com.sample.scoped_storage.modules.file_picker

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import androidx.core.net.toUri
import androidx.test.filters.SdkSuppress
import com.sample.scoped_storage.modules.file_picker.data.FilePickerGatewayImpl
import com.sample.scoped_storage.modules.file_picker.ui.toFileViewData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@SdkSuppress(minSdkVersion = 29)
class FilePickerGatewayTest {
    private val uri = "content://sample.provider/document/1".toUri()
    private val provider = Provider()
    private val gateway = FilePickerGatewayImpl(ContentResolver.wrap(provider))

    @Test
    fun visualPickerReadsOnlyOpenableColumnsEvenForDocumentUris() = runBlocking {
        val bytes = 3L * 1024 * 1024 * 1024
        provider.row = { columns ->
            assertEquals(listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), columns)
            MatrixCursor(columns.toTypedArray()).apply { addRow(arrayOf<Any>("clip.mp4", bytes)) }
        }
        val picked = requireNotNull(gateway.openPickedMedia(uri))
        assertEquals("video/mp4", picked.mimeType)
        assertEquals("clip.mp4", picked.name)
        assertEquals(bytes, picked.sizeBytes)
        val view = picked.toFileViewData()
        assertFalse(view.canDelete || view.canRename)
    }

    @Test
    fun missingColumnsAndSqlNullAreUnknown() = runBlocking {
        provider.row = {
            MatrixCursor(
                arrayOf(
                    Document.COLUMN_SIZE,
                    Document.COLUMN_FLAGS,
                    Document.COLUMN_LAST_MODIFIED
                )
            ).apply {
                addRow(arrayOfNulls<Any>(3))
            }
        }
        val file = requireNotNull(gateway.openDocument(uri))
        assertNull(file.name)
        assertNull(file.id)
        assertNull(file.flags)
        assertNull(file.sizeBytes)
        assertNull(file.toFileViewData().dateModified)
        assertNull(gateway.openPickedMedia(uri)?.sizeBytes)
        assertFalse(file.canRename || file.canDelete)
        assertNull(gateway.renameDocument(uri, "other"))
        assertFalse(gateway.removeDocument(uri))
    }

    @Test
    fun emptyCursorDoesNotInventAFileOrAllowEditing() = runBlocking {
        provider.row = { MatrixCursor(arrayOf(Document.COLUMN_DISPLAY_NAME)) }
        assertNull(gateway.openDocument(uri))
        assertNull(gateway.openPickedMedia(uri))
        assertNull(gateway.renameDocument(uri, "other"))
        assertFalse(gateway.removeDocument(uri))
    }

    @Test
    fun flagsAreIndependentAndRecheckedBeforeMutation() = runBlocking {
        var flags = Document.FLAG_SUPPORTS_RENAME
        provider.row = {
            MatrixCursor(arrayOf(Document.COLUMN_FLAGS)).apply {
                addRow(arrayOf(flags))
            }
        }
        val renameOnly = requireNotNull(gateway.openDocument(uri)).toFileViewData()
        assertTrue(renameOnly.canRename)
        assertFalse(renameOnly.canDelete)
        flags = Document.FLAG_SUPPORTS_DELETE
        assertNull(gateway.renameDocument(uri, "new"))
        val deleteOnly = requireNotNull(gateway.openDocument(uri)).toFileViewData()
        assertTrue(deleteOnly.canDelete)
        assertFalse(deleteOnly.canRename)
        flags = 0
        assertFalse(gateway.removeDocument(uri))
    }

    private class Provider : ContentProvider() {
        lateinit var row: (List<String>) -> MatrixCursor

        override fun onCreate() = true
        override fun getType(uri: Uri) = "video/mp4"
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            where: String?,
            args: Array<out String>?,
            sort: String?
        ) = row(projection?.toList().orEmpty())

        override fun insert(uri: Uri, values: ContentValues?) = error("Unexpected insert")

        override fun update(
            uri: Uri,
            values: ContentValues?,
            where: String?,
            args: Array<out String>?
        ) = error("Unexpected update")

        override fun delete(uri: Uri, where: String?, args: Array<out String>?) =
            error("Unexpected delete")
    }
}
