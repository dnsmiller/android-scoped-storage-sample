package com.sample.scoped_storage.modules.file_picker.ui

import android.net.Uri
import com.sample.scoped_storage.core.data.FILE_DATE_PATTERN
import com.sample.scoped_storage.core.ui.formatFileSize
import com.sample.scoped_storage.modules.file_picker.domain.DocumentFile
import com.sample.scoped_storage.modules.file_picker.domain.PickedMedia
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FileViewData(
    val uri: Uri,
    val name: String?,
    val size: String? = null,
    val mimeType: String? = null,
    val dateModified: String? = null,
    val id: String? = null,
    val flags: String? = null,
    val icon: String? = null,
    val summary: String? = null,
    val canRename: Boolean = false,
    val canDelete: Boolean = false
)

fun DocumentFile.toFileViewData() = FileViewData(
    uri = uri,
    name = name,
    size = sizeBytes?.formatFileSize(),
    mimeType = mimeType,
    dateModified = dateModified?.let {
        SimpleDateFormat(
            FILE_DATE_PATTERN,
            Locale.getDefault()
        ).format(Date(it))
    },
    id = id,
    flags = flags?.toString(),
    icon = icon?.takeIf { it != 0 }?.toString(),
    summary = summary,
    canRename = canRename,
    canDelete = canDelete
)

fun PickedMedia.toFileViewData() = FileViewData(
    uri = uri,
    name = name,
    size = sizeBytes?.formatFileSize(),
    mimeType = mimeType
)
