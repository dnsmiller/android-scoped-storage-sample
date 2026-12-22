package com.sample.scoped_storage.modules.media_store.data

import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.modules.media_store.domain.DetailedMediaFile
import com.sample.scoped_storage.modules.media_store.domain.MediaFile

interface MediaStoreGateway {

    suspend fun loadMediaFiles(filter: TypeFilter = TypeFilter.All): List<MediaFile>

    suspend fun writeImage(fileName: String, bitmap: Bitmap)

    suspend fun openMediaFile(uri: Uri): DetailedMediaFile?

    suspend fun removeMediaFile(uri: Uri, allowConfirmation: Boolean = true): DeleteResult
}

sealed interface DeleteResult {
    data object Deleted : DeleteResult
    data object NotFound : DeleteResult
    data class NeedsConfirmation(
        val sender: IntentSender,
        val retryAfterApproval: Boolean
    ) : DeleteResult
}
