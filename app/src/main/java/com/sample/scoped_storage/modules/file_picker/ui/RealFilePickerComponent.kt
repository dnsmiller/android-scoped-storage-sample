package com.sample.scoped_storage.modules.file_picker.ui

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnResume
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.data.ComponentToast
import com.sample.scoped_storage.core.data.Logger
import com.sample.scoped_storage.core.ui.widgets.DialogData
import com.sample.scoped_storage.core.ui.widgets.EditTextDialogData
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.core.utils.componentCoroutineScope
import com.sample.scoped_storage.core.utils.storageResult
import com.sample.scoped_storage.modules.file_picker.data.FilePickerGateway
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class RealFilePickerComponent(
    componentContext: ComponentContext,
    private val componentToast: ComponentToast,
    private val logger: Logger,
    private val filePicker: FilePickerGateway
) : ComponentContext by componentContext, FilePickerComponent {

    private val scope = componentCoroutineScope()
    private var source = Picker.Document
    private var selection: Job? = null
    private var mutation: Job? = null

    override var dialogData: DialogData? by mutableStateOf(null)
        private set
    override var filter by mutableStateOf(TypeFilter.All)
        private set
    override var files by mutableStateOf(emptyList<FileViewData>())
        private set
    override var retryPicker: Picker? by mutableStateOf(null)
        private set

    init {
        lifecycle.doOnResume(isOneTime = false) {
            // Revalidate temporary grants without opening another system dialog.
            if (files.isNotEmpty() && canRefreshSelection) {
                loadSelection(files.map { it.uri }, source)
            }
        }
    }

    override fun onChangeFilter(filter: TypeFilter) {
        this.filter = filter
    }

    override fun onPickerLaunchFailed() {
        componentToast.show(R.string.file_picker_launch_failed)
    }

    override fun onDocumentsPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val picker = if (uris.size == 1) {
            Picker.Document
        } else {
            Picker.MultipleDocuments
        }
        loadSelection(uris, picker)
    }

    override fun onVisualMediaPicked(uri: Uri) {
        loadSelection(listOf(uri), Picker.VisualMedia)
    }

    private fun loadSelection(uris: List<Uri>, picker: Picker) {
        selection?.cancel()
        selection = scope.launch {
            mutation?.join()
            val available = uris.mapNotNull { uri ->
                providerCall {
                    when (picker) {
                        Picker.VisualMedia -> filePicker.openPickedMedia(uri)?.toFileViewData()
                        Picker.Document, Picker.MultipleDocuments -> filePicker.openDocument(uri)
                            ?.toFileViewData()
                    }
                }
            }
            source = picker
            files = available
            retryPicker = if (available.size < uris.size) picker else null
        }
    }

    override fun onOpenRenameDialogClick(uri: Uri) {
        val file = editableFile(uri)?.takeIf { it.canRename } ?: return
        var name = file.name.orEmpty()
        dialogData = EditTextDialogData(
            initText = name,
            onTextChanged = { name = it },
            titleRes = R.string.file_picker_file_rename_title,
            onAcceptClick = {
                dialogData = null
                mutation = scope.launch {
                    val renamedUri = providerCall { filePicker.renameDocument(uri, name) }
                    if (renamedUri == null) {
                        componentToast.show(R.string.file_picker_file_rename_error)
                        retryPicker = Picker.Document
                        return@launch
                    }

                    // A successful rename can invalidate the old URI, even if the next query fails.
                    val updated = providerCall {
                        filePicker.openDocument(renamedUri)
                    }?.toFileViewData()
                    files = files.map {
                        if (it.uri == uri) {
                            updated ?: FileViewData(renamedUri, name)
                        } else {
                            it
                        }
                    }
                    retryPicker = if (updated == null) Picker.Document else null
                    componentToast.show(R.string.file_picker_file_renamed)
                }
            },
            onCancelClick = { dialogData = null }
        )
    }

    override fun onOpenRemoveDialogClick(uri: Uri) {
        if (editableFile(uri)?.canDelete != true) return
        dialogData = DialogData(
            titleRes = R.string.file_picker_file_remove_title,
            messageRes = R.string.file_picker_file_remove_message,
            onAcceptClick = {
                dialogData = null
                mutation = scope.launch {
                    if (providerCall { filePicker.removeDocument(uri) } == true) {
                        files = files.filterNot { it.uri == uri }
                        retryPicker = null
                        componentToast.show(R.string.file_picker_file_removed)
                    } else {
                        componentToast.show(R.string.file_picker_file_remove_error)
                        retryPicker = Picker.Document
                    }
                }
            },
            onCancelClick = { dialogData = null }
        )
    }

    private val busy get() = selection?.isActive == true || mutation?.isActive == true

    private val canRefreshSelection get() = !busy && retryPicker == null && dialogData == null

    private fun editableFile(uri: Uri): FileViewData? {
        if (busy) return null
        return files.find { it.uri == uri }
    }

    private suspend fun <T> providerCall(action: suspend () -> T): T? =
        storageResult(action).onFailure { logger.log("File picker: ${it.javaClass.simpleName}") }
            .getOrNull()
}
