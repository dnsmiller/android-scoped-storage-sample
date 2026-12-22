package com.sample.scoped_storage.modules.file_picker.data

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import com.sample.scoped_storage.core.utils.getNullableLongFromColumn
import com.sample.scoped_storage.core.utils.getNullableStringFromColumn
import com.sample.scoped_storage.modules.file_picker.domain.DocumentFile
import com.sample.scoped_storage.modules.file_picker.domain.PickedMedia
import com.sample.scoped_storage.modules.file_picker.domain.hasFlag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FilePickerGatewayImpl(private val resolver: ContentResolver) : FilePickerGateway {

    override suspend fun openDocument(uri: Uri): DocumentFile? = withContext(Dispatchers.IO) {
        // Use the provider's default projection. Optional document fields vary by provider.
        queryFirst(uri, null) {
            DocumentFile(
                uri = uri,
                name = getNullableStringFromColumn(Document.COLUMN_DISPLAY_NAME),
                id = getNullableStringFromColumn(Document.COLUMN_DOCUMENT_ID),
                flags = getNullableLongFromColumn(Document.COLUMN_FLAGS)?.toInt(),
                mimeType = getNullableStringFromColumn(Document.COLUMN_MIME_TYPE)
                    ?: resolver.getType(uri),
                sizeBytes = getNullableLongFromColumn(Document.COLUMN_SIZE)?.takeIf { it >= 0 },
                dateModified = getNullableLongFromColumn(Document.COLUMN_LAST_MODIFIED),
                icon = getNullableLongFromColumn(Document.COLUMN_ICON)?.toInt(),
                summary = getNullableStringFromColumn(Document.COLUMN_SUMMARY)
            )
        }
    }

    override suspend fun openPickedMedia(uri: Uri): PickedMedia? = withContext(Dispatchers.IO) {
        queryFirst(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)) {
            PickedMedia(
                uri = uri,
                name = getNullableStringFromColumn(OpenableColumns.DISPLAY_NAME),
                mimeType = resolver.getType(uri),
                sizeBytes = getNullableLongFromColumn(OpenableColumns.SIZE)?.takeIf { it >= 0 }
            )
        }
    }

    override suspend fun renameDocument(uri: Uri, documentName: String): Uri? =
        withContext(Dispatchers.IO) {
            if (!supports(uri, Document.FLAG_SUPPORTS_RENAME)) {
                return@withContext null
            }
            DocumentsContract.renameDocument(resolver, uri, documentName)
        }

    override suspend fun removeDocument(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        supports(uri, Document.FLAG_SUPPORTS_DELETE) && DocumentsContract.deleteDocument(
            resolver,
            uri
        )
    }

    private fun supports(uri: Uri, flag: Int): Boolean =
        queryFirst(uri, arrayOf(Document.COLUMN_FLAGS)) {
            getNullableLongFromColumn(Document.COLUMN_FLAGS)?.toInt()
        }.hasFlag(flag)

    private inline fun <T> queryFirst(
        uri: Uri,
        projection: Array<String>?,
        read: Cursor.() -> T
    ): T? =
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.read() else null
        }
}
