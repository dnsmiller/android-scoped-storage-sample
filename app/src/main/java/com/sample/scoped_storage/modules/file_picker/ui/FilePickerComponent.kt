package com.sample.scoped_storage.modules.file_picker.ui

import android.net.Uri
import com.sample.scoped_storage.core.ui.widgets.DialogData
import com.sample.scoped_storage.core.utils.TypeFilter

enum class Picker { Document, MultipleDocuments, VisualMedia }

interface FilePickerComponent {
    val dialogData: DialogData?
    val filter: TypeFilter
    val files: List<FileViewData>
    val retryPicker: Picker?

    fun onChangeFilter(filter: TypeFilter)
    fun onPickerLaunchFailed()
    fun onDocumentsPicked(uris: List<Uri>)
    fun onVisualMediaPicked(uri: Uri)
    fun onOpenRenameDialogClick(uri: Uri)
    fun onOpenRemoveDialogClick(uri: Uri)
}
