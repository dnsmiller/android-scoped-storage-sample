package com.sample.scoped_storage.modules.media_store.domain

import android.content.ContentUris
import android.net.Uri

data class MediaFile(
    val id: Long,
    private val collection: Uri,
    val name: String,
    val type: String,
    val sizeBytes: Long?,
    val date: Long?
) {
    // Rows share the collection URI. Build the item URI only when the row is needed.
    val uri: Uri get() = ContentUris.withAppendedId(collection, id)
}
