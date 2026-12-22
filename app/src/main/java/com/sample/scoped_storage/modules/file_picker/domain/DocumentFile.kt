package com.sample.scoped_storage.modules.file_picker.domain

import android.net.Uri
import android.provider.DocumentsContract.Document

data class DocumentFile(
    val uri: Uri,
    val name: String?,
    val id: String?,
    val flags: Int?,
    val mimeType: String?,
    val sizeBytes: Long?,
    val dateModified: Long?,
    val icon: Int?,
    val summary: String?
) {
    val canRename get() = flags.hasFlag(Document.FLAG_SUPPORTS_RENAME)
    val canDelete get() = flags.hasFlag(Document.FLAG_SUPPORTS_DELETE)
}

internal fun Int?.hasFlag(flag: Int): Boolean = this != null && this and flag == flag
