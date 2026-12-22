package com.sample.scoped_storage.modules.file_picker.domain

import android.net.Uri

// The visual picker grants read access even when it falls back to a document provider.
data class PickedMedia(
    val uri: Uri,
    val name: String?,
    val mimeType: String?,
    val sizeBytes: Long?
)
