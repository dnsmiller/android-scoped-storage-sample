package com.sample.scoped_storage.core.ui.widgets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.sample.scoped_storage.R

@Composable
fun Dialog(data: DialogData) {
    val edit = data as? EditTextDialogData
    var value by remember(data) {
        mutableStateOf(edit?.initText.orEmpty())
    }

    val colors = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = { data.onCancelClick?.invoke() },
        title = { Text(stringResource(data.titleRes)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                data.messageRes?.let { Text(stringResource(it)) }
                if (edit != null) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = {
                            value = it
                            edit.onTextChanged(it)
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.file_picker_file_name)) }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { data.onCancelClick?.invoke() }) {
                Text(stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { data.onAcceptClick?.invoke() },
                enabled = edit == null || value.isNotBlank(),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (edit == null) colors.error else colors.primary
                )
            ) {
                Text(stringResource(if (edit == null) R.string.delete else R.string.rename))
            }
        }
    )
}
