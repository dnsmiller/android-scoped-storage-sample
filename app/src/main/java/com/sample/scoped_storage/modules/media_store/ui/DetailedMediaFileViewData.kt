package com.sample.scoped_storage.modules.media_store.ui

import android.net.Uri
import com.sample.scoped_storage.core.data.FILE_DATE_PATTERN
import com.sample.scoped_storage.core.ui.formatFileSize
import com.sample.scoped_storage.modules.media_store.domain.DetailedMediaFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DetailedMediaFileViewData(
    val uri: Uri,
    val name: String,
    val title: String,
    val path: String,
    val mimeType: String,
    val size: String?,
    val dateAdded: String?,
    val dateTaken: String?,
    val description: String,
    val resolution: String?,
    val duration: String?
)

fun DetailedMediaFile.toViewData(): DetailedMediaFileViewData {
    val dateFormatter = SimpleDateFormat(FILE_DATE_PATTERN, Locale.getDefault())

    return DetailedMediaFileViewData(
        uri = uri,
        name = name,
        title = title ?: "",
        path = path ?: "unknown",
        mimeType = mimeType ?: "unknown",
        size = sizeBytes?.formatFileSize(),
        dateAdded = dateAdded?.let { dateFormatter.format(Date(it)) },
        dateTaken = dateTaken?.let { dateFormatter.format(Date(it)) },
        description = description ?: "empty",
        resolution = if (height != null && width != null) {
            "$height x $width"
        } else {
            null
        },
        duration = if (duration != null) {
            duration.toString() + "s"
        } else {
            null
        }
    )
}
