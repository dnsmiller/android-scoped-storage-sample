package com.sample.scoped_storage.core.ui.widgets

open class DialogData(
    val titleRes: Int,
    val messageRes: Int? = null,
    val onAcceptClick: (() -> Unit)? = null,
    val onCancelClick: (() -> Unit)? = null
)

class EditTextDialogData(
    val initText: String,
    val onTextChanged: (String) -> Unit,
    titleRes: Int,
    onAcceptClick: (() -> Unit)? = null,
    onCancelClick: (() -> Unit)? = null
) : DialogData(titleRes, null, onAcceptClick, onCancelClick)
