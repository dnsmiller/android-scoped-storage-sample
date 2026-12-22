package com.sample.scoped_storage.modules.media_store.ui

import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.modules.media_store.domain.MediaAccess
import com.sample.scoped_storage.modules.media_store.domain.MediaFile

interface MediaStoreComponent {
    val access: MediaAccess
    val launchRequest: MediaLaunch?
    val launchCallbacks: LaunchCallbacks
    val isRefreshing: Boolean
    val filter: TypeFilter
    val mediaFiles: List<MediaFile>
    val selectedMediaFile: DetailedMediaFileViewData?

    fun onLoadMedia()
    fun onRequestAccess()
    fun onTakePhoto()
    fun onChangeFilter(filter: TypeFilter)
    fun onFileClick(uri: Uri)
    fun onFileRemoveClick(uri: Uri)
    fun onContentBack()

    interface LaunchCallbacks {
        fun onLaunchStarted()
        fun onLaunchFailed()
        fun onSettingsLaunchFailed()
        fun onPermissionsResult()
        fun onCameraResult(bitmap: Bitmap?)
        fun onDeleteResult(approved: Boolean)
    }
}

sealed interface MediaLaunch {
    data class Permissions(val names: List<String>) : MediaLaunch
    data object Camera : MediaLaunch
    data class ConfirmDelete(val sender: IntentSender) : MediaLaunch
}
