package com.sample.scoped_storage.modules.app_storage.ui

import com.sample.scoped_storage.modules.app_storage.domain.FileName
import com.sample.scoped_storage.modules.app_storage.domain.FileNameWithContent

interface AppStorageComponent {
    val isInternalStorage: Boolean
    val directory: DirectoryState
    val selectedFile: FileNameWithContent?
    val isShowFileContent: Boolean

    fun onStorageSelected(internal: Boolean)
    fun onRetryClick()
    fun onSaveLogClick()
    fun onFileOpenClick(fileName: String)
    fun onFileRemoveClick(fileName: String)
    fun onContentBack()
}

sealed interface DirectoryState {
    data object Loading : DirectoryState
    data object Unavailable : DirectoryState
    data class Ready(val availableSpace: String, val files: List<FileName>) : DirectoryState
}
