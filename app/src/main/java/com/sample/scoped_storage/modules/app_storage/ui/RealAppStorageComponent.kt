package com.sample.scoped_storage.modules.app_storage.ui

import android.system.ErrnoException
import android.system.OsConstants
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arkivanov.decompose.ComponentContext
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.data.ComponentToast
import com.sample.scoped_storage.core.data.Logger
import com.sample.scoped_storage.core.ui.formatFileSize
import com.sample.scoped_storage.core.utils.componentCoroutineScope
import com.sample.scoped_storage.core.utils.storageResult
import com.sample.scoped_storage.modules.app_storage.data.AppStorageGateway
import com.sample.scoped_storage.modules.app_storage.data.InsufficientSpaceException
import com.sample.scoped_storage.modules.app_storage.data.StorageUnavailableException
import com.sample.scoped_storage.modules.app_storage.domain.FileNameWithContent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.FileNotFoundException

class RealAppStorageComponent(
    componentContext: ComponentContext,
    private val componentToast: ComponentToast,
    private val logger: Logger,
    private val internalStorage: AppStorageGateway,
    private val externalStorage: AppStorageGateway
) : ComponentContext by componentContext, AppStorageComponent {

    private val scope = componentCoroutineScope()
    private val storage
        get() = if (isInternalStorage) {
            internalStorage
        } else {
            externalStorage
        }
    private var refreshJob: Job? = null
    private var openJob: Job? = null

    override var isInternalStorage by mutableStateOf(true)
        private set
    override var directory: DirectoryState by mutableStateOf(DirectoryState.Loading)
        private set
    override var isShowFileContent by mutableStateOf(false)
        private set
    override var selectedFile: FileNameWithContent? by mutableStateOf(null)
        private set

    init {
        logger.log("Init AppStorageComponent")
        refreshFiles()
    }

    override fun onStorageSelected(internal: Boolean) {
        if (internal == isInternalStorage) return
        onContentBack()
        isInternalStorage = internal
        directory = DirectoryState.Loading
        refreshFiles()
        logger.log("Selected ${if (internal) "internal" else "external"} storage")
    }

    override fun onRetryClick() {
        directory = DirectoryState.Loading
        refreshFiles()
    }

    private fun refreshFiles() {
        refreshJob?.cancel()
        val target = storage
        refreshJob = scope.launch {
            storageResult { target.load() }.onSuccess { snapshot ->
                directory = DirectoryState.Ready(
                    snapshot.availableBytes.formatFileSize(),
                    snapshot.files
                )
            }.onFailure { error ->
                logger.log("Load logs: ${error.javaClass.simpleName}")
                directory = DirectoryState.Unavailable
            }
        }
    }

    override fun onSaveLogClick() {
        val session = logger.getSession()
        mutate(R.string.app_storage_save_failed) { target ->
            target.writeLog(session)
            R.string.app_storage_save_log_completed
        }
    }

    override fun onFileRemoveClick(fileName: String) {
        mutate(R.string.app_storage_remove_failed) { target ->
            target.removeFile(fileName)
            R.string.app_storage_removed
        }
    }

    // Complete writes on the volume selected at click time, even if the user switches away.
    private fun mutate(failureMessage: Int, action: suspend (AppStorageGateway) -> Int) {
        val target = storage
        scope.launch {
            val message =
                storageResult { action(target) }.getOrElse { errorMessage(it, failureMessage) }
            if (target === storage) {
                componentToast.show(message)
                refreshFiles()
            }
        }
    }

    override fun onFileOpenClick(fileName: String) {
        openJob?.cancel()
        selectedFile = null
        isShowFileContent = true
        val target = storage
        openJob = scope.launch {
            storageResult { target.openFile(fileName) }.onSuccess { file ->
                selectedFile = file
                logger.log("File $fileName opened")
            }.onFailure { error ->
                val message = errorMessage(error, R.string.app_storage_open_failed)
                isShowFileContent = false
                componentToast.show(message)
                refreshFiles()
            }
        }
    }

    override fun onContentBack() {
        openJob?.cancel()
        selectedFile = null
        isShowFileContent = false
    }

    private fun errorMessage(error: Throwable, fallback: Int): Int {
        logger.log("App storage: ${error.javaClass.simpleName}")
        return when {
            error is InsufficientSpaceException || generateSequence(error) { it.cause }
                .any { it is ErrnoException && it.errno == OsConstants.ENOSPC } -> R.string.app_storage_no_space

            error is StorageUnavailableException -> R.string.app_storage_unavailable
            error is FileNotFoundException -> R.string.app_storage_file_missing
            else -> fallback
        }
    }
}
