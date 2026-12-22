package com.sample.scoped_storage.modules.media_store.ui

import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnResume
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.data.ComponentToast
import com.sample.scoped_storage.core.data.CurrentTime
import com.sample.scoped_storage.core.data.Logger
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.core.utils.componentCoroutineScope
import com.sample.scoped_storage.core.utils.storageResult
import com.sample.scoped_storage.modules.media_store.data.DeleteResult
import com.sample.scoped_storage.modules.media_store.data.MediaStoreGateway
import com.sample.scoped_storage.modules.media_store.domain.MediaAccess
import com.sample.scoped_storage.modules.media_store.domain.MediaFile
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.FileNotFoundException

class RealMediaStoreComponent(
    componentContext: ComponentContext,
    private val componentToast: ComponentToast,
    private val logger: Logger,
    private val currentTime: CurrentTime,
    private val mediaStore: MediaStoreGateway,
    private val checkAccess: (TypeFilter) -> MediaAccess
) : ComponentContext by componentContext, MediaStoreComponent {

    @Serializable
    private data class SavedState(val filter: TypeFilter, val pending: Operation?)

    @Serializable
    private sealed interface Operation {
        @Serializable
        data object Read : Operation

        @Serializable
        data object CameraPermission : Operation

        @Serializable
        data object Camera : Operation

        @Serializable
        data class DeletePermission(val uri: String) : Operation

        @Serializable
        data class ConfirmDelete(val uri: String, val retry: Boolean) : Operation
    }

    private val scope = componentCoroutineScope()
    private val restored = stateKeeper.consume("media", SavedState.serializer())
    private var pending = restored?.pending
    private var loadJob: Job? = null
    private var openJob: Job? = null
    private var mutation: Job? = null

    override var filter by mutableStateOf(restored?.filter ?: TypeFilter.All)
        private set
    override var access by mutableStateOf(checkAccess(filter))
        private set
    override var launchRequest: MediaLaunch? by mutableStateOf(null)
        private set
    override var isRefreshing by mutableStateOf(false)
        private set

    // Do not compare every row on the main thread when a new snapshot arrives.
    override var mediaFiles by mutableStateOf(emptyList<MediaFile>(), referentialEqualityPolicy())
        private set
    override var selectedMediaFile: DetailedMediaFileViewData? by mutableStateOf(null)
        private set

    init {
        // The Activity Result registry restores launched requests. Never launch them a second time.
        stateKeeper.register("media", SavedState.serializer()) {
            SavedState(filter, pending.takeIf { launchRequest == null })
        }
        lifecycle.doOnResume(isOneTime = false, block = ::onLoadMedia)
    }

    override fun onLoadMedia() {
        loadJob?.cancel()
        openJob?.cancel()
        val requestedFilter = filter
        access = checkAccess(requestedFilter)
        if (!access.canQuery) {
            mediaFiles = emptyList()
            selectedMediaFile = null
            isRefreshing = false
            return
        }
        isRefreshing = true
        loadJob = scope.launch {
            try {
                storageResult { mediaStore.loadMediaFiles(requestedFilter) }.onSuccess { files ->
                    mediaFiles = files
                    selectedMediaFile?.let { selected ->
                        val id = selected.uri.lastPathSegment?.toLongOrNull()
                        if (files.none { it.id == id && it.uri == selected.uri }) selectedMediaFile =
                            null
                    }
                }.onFailure { error ->
                    mediaFiles = emptyList()
                    selectedMediaFile = null
                    report(error, R.string.media_store_load_failed)
                }
            } finally {
                if (isActive) isRefreshing = false
            }
        }
    }

    override fun onChangeFilter(filter: TypeFilter) {
        if (this.filter == filter) return
        this.filter = filter
        mediaFiles = emptyList()
        onLoadMedia()
    }

    override fun onFileClick(uri: Uri) {
        openJob?.cancel()
        openJob = scope.launch {
            storageResult {
                mediaStore.openMediaFile(uri) ?: throw FileNotFoundException()
            }.onSuccess { file ->
                selectedMediaFile = file.toViewData()
            }.onFailure { error ->
                report(error, R.string.media_store_file_open_fail)
            }
        }
    }

    override fun onContentBack() {
        selectedMediaFile = null
    }

    private val busy get() = pending != null || mutation?.isActive == true

    private fun request(operation: Operation, launch: MediaLaunch) {
        pending = operation
        launchRequest = launch
    }

    override fun onRequestAccess() {
        if (busy) return
        val permissions = checkAccess(filter).permissions
        if (permissions.isEmpty()) {
            onLoadMedia()
        } else {
            request(Operation.Read, MediaLaunch.Permissions(permissions))
        }
    }

    override fun onTakePhoto() {
        if (busy) return
        if (checkAccess(filter).canWrite) {
            request(Operation.Camera, MediaLaunch.Camera)
        } else {
            request(
                Operation.CameraPermission,
                MediaLaunch.Permissions(listOf(WRITE_EXTERNAL_STORAGE))
            )
        }
    }

    override fun onFileRemoveClick(uri: Uri) {
        if (busy) return
        if (checkAccess(filter).canWrite) {
            delete(uri)
        } else {
            request(
                Operation.DeletePermission(uri.toString()),
                MediaLaunch.Permissions(listOf(WRITE_EXTERNAL_STORAGE))
            )
        }
    }

    override val launchCallbacks = object : MediaStoreComponent.LaunchCallbacks {
        override fun onLaunchStarted() {
            launchRequest = null
        }

        override fun onLaunchFailed() {
            pending = null
            componentToast.show(R.string.media_store_launch_failed)
        }

        override fun onSettingsLaunchFailed() {
            componentToast.show(R.string.media_store_settings_failed)
        }

        override fun onPermissionsResult() {
            val operation = pending
            if (operation == Operation.Read) {
                pending = null
                onLoadMedia()
                return
            }
            if (operation !is Operation.DeletePermission && operation != Operation.CameraPermission) return
            pending = null
            if (!checkAccess(filter).canWrite) {
                componentToast.show(R.string.media_store_permission_denied_title)
            } else if (operation is Operation.DeletePermission) {
                delete(operation.uri.toUri())
            } else {
                request(Operation.Camera, MediaLaunch.Camera)
            }
        }

        override fun onCameraResult(bitmap: Bitmap?) {
            if (pending != Operation.Camera) return
            pending = null
            if (bitmap == null) return
            mutation = scope.launch {
                storageResult {
                    mediaStore.writeImage("photo " + currentTime.currentTimeString, bitmap)
                }.onSuccess {
                    componentToast.show(R.string.media_store_save_photo_completed)
                    onLoadMedia()
                }.onFailure { error ->
                    report(error, R.string.media_store_save_photo_failed)
                }
            }
        }

        override fun onDeleteResult(approved: Boolean) {
            val operation = pending as? Operation.ConfirmDelete ?: return
            pending = null
            when {
                !approved -> componentToast.show(R.string.media_store_delete_cancelled)
                operation.retry -> delete(operation.uri.toUri(), allowConfirmation = false)
                else -> deleted()
            }
        }
    }

    private fun delete(uri: Uri, allowConfirmation: Boolean = true) {
        mutation = scope.launch {
            storageResult {
                mediaStore.removeMediaFile(
                    uri,
                    allowConfirmation
                )
            }.onSuccess { result ->
                when (result) {
                    DeleteResult.Deleted -> deleted()
                    DeleteResult.NotFound -> {
                        componentToast.show(R.string.media_store_file_missing)
                        onLoadMedia()
                    }

                    is DeleteResult.NeedsConfirmation -> request(
                        Operation.ConfirmDelete(uri.toString(), result.retryAfterApproval),
                        MediaLaunch.ConfirmDelete(result.sender)
                    )
                }
            }.onFailure { error ->
                report(error, R.string.media_store_file_remove_error)
            }
        }
    }

    private fun deleted() {
        componentToast.show(R.string.media_store_file_remove_completed)
        onLoadMedia()
    }

    private fun report(error: Throwable, message: Int) {
        logger.log("MediaStore: ${error.javaClass.simpleName}")
        componentToast.show(
            when (error) {
                is SecurityException -> R.string.media_store_permission_denied_title
                is FileNotFoundException -> R.string.media_store_file_missing
                else -> message
            }
        )
    }
}
