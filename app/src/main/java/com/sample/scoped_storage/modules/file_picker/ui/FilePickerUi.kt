package com.sample.scoped_storage.modules.file_picker.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.ui.launchSystemActivity
import com.sample.scoped_storage.core.ui.theme.AppTheme
import com.sample.scoped_storage.core.ui.widgets.Dialog
import com.sample.scoped_storage.core.ui.widgets.DialogData
import com.sample.scoped_storage.core.ui.widgets.FileField
import com.sample.scoped_storage.core.ui.widgets.ImageViewer
import com.sample.scoped_storage.core.ui.widgets.SectionTitle
import com.sample.scoped_storage.core.ui.widgets.StorageScreen
import com.sample.scoped_storage.core.utils.TypeFilter
import kotlinx.coroutines.launch

@Composable
fun FilePickerUi(
    component: FilePickerComponent,
    modifier: Modifier = Modifier
) {
    StorageScreen(stringResource(R.string.file_picker_title), modifier) { content ->
        FilePickerContent(component, content)
    }
}

@Composable
private fun FilePickerContent(component: FilePickerComponent, modifier: Modifier = Modifier) {
    val document =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) component.onDocumentsPicked(listOf(uri))
        }
    val documents =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            component.onDocumentsPicked(it)
        }
    val media =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) component.onVisualMediaPicked(uri)
        }

    fun launchPicker(picker: Picker) = launchSystemActivity(
        component::onPickerLaunchFailed
    ) {
        when (picker) {
            Picker.Document -> document.launch(arrayOf(component.filter.mime))
            Picker.MultipleDocuments -> documents.launch(arrayOf(component.filter.mime))
            // AndroidX falls back to ACTION_OPEN_DOCUMENT when the photo picker is unavailable.
            Picker.VisualMedia -> media.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        }
    }

    val files = component.files
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionTitle(R.string.picker_documents)
        FilterSelector(component.filter, component::onChangeFilter)
        PickerAction(stringResource(R.string.file_picker_launch_text), R.drawable.ic_document) {
            launchPicker(Picker.Document)
        }
        PickerAction(
            stringResource(R.string.file_picker_launch_multiple_text),
            R.drawable.ic_documents
        ) {
            launchPicker(Picker.MultipleDocuments)
        }
        SectionTitle(R.string.picker_media)
        PickerAction(stringResource(R.string.file_picker_launch_photo_text), R.drawable.ic_media) {
            launchPicker(Picker.VisualMedia)
        }
        component.retryPicker?.let { picker ->
            Text(
                stringResource(R.string.file_picker_unavailable),
                color = MaterialTheme.colorScheme.error
            )
            OutlinedButton(onClick = { launchPicker(picker) }) {
                Text(stringResource(R.string.file_picker_retry))
            }
        }
        if (files.isNotEmpty()) {
            SelectedFiles(files, component)
        }
    }
    component.dialogData?.let { Dialog(it) }
}

@Composable
private fun SelectedFiles(files: List<FileViewData>, component: FilePickerComponent) {
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { files.size })
    SectionTitle(R.string.picker_selection)

    if (files.size > 1) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                enabled = pager.currentPage > 0,
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
            ) { Text(stringResource(R.string.file_picker_previous)) }
            Text(
                stringResource(R.string.picker_page, pager.currentPage + 1, files.size),
                style = MaterialTheme.typography.labelLarge
            )
            TextButton(
                enabled = pager.currentPage < files.lastIndex,
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
            ) { Text(stringResource(R.string.file_picker_next)) }
        }
    }

    HorizontalPager(
        state = pager,
        pageSpacing = 12.dp,
        verticalAlignment = Alignment.Top
    ) { index ->
        val file = files[index]
        DocumentFileItem(
            file,
            onRename = { component.onOpenRenameDialogClick(file.uri) },
            onRemove = { component.onOpenRemoveDialogClick(file.uri) }
        )
    }
}

@Composable
private fun PickerAction(
    text: String,
    @DrawableRes icon: Int, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = colors.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = colors.tertiaryContainer
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.padding(8.dp).size(22.dp)
                )
            }
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron),
                contentDescription = null,
                tint = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FilterSelector(
    filter: TypeFilter,
    onChange: (TypeFilter) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = stringResource(filter.resource),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.filter_title)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            TypeFilter.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(stringResource(type.resource)) },
                    onClick = {
                        onChange(type)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DocumentFileItem(
    file: FileViewData,
    onRename: () -> Unit,
    onRemove: () -> Unit
) {
    Card(shape = MaterialTheme.shapes.large) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            file.mimeType?.let { ImageViewer(file.uri, it) }
            FileField(
                R.string.file_picker_file_name,
                file.name ?: stringResource(R.string.file_metadata_unknown)
            )
            if (file.canRename || file.canDelete) {
                FlowRow {
                    if (file.canRename) {
                        TextButton(onClick = onRename) {
                            Icon(painterResource(R.drawable.ic_edit), null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.file_picker_rename))
                        }
                    }
                    if (file.canDelete) {
                        TextButton(
                            onClick = onRemove,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(painterResource(R.drawable.ic_delete), null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.file_picker_file_remove_title))
                        }
                    }
                }
            }
            FileField(R.string.file_picker_file_id, file.id)
            FileField(R.string.file_picker_file_flags, file.flags)
            FileField(R.string.file_picker_file_mime_type, file.mimeType)
            FileField(
                R.string.file_picker_file_size,
                file.size ?: stringResource(R.string.file_metadata_unknown)
            )
            FileField(R.string.file_picker_file_date_modified, file.dateModified)
            FileField(R.string.file_picker_file_icon, file.icon)
            FileField(R.string.file_picker_file_summary, file.summary)
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun FilePickerPreview() {
    AppTheme {
        FilePickerUi(FakeFilePickerComponent())
    }
}

private class FakeFilePickerComponent : FilePickerComponent {

    override val dialogData: DialogData? = null

    override var filter: TypeFilter = TypeFilter.All

    override var files: List<FileViewData> = listOf()

    override val retryPicker: Picker? = null

    override fun onChangeFilter(filter: TypeFilter) = Unit

    override fun onPickerLaunchFailed() = Unit

    override fun onVisualMediaPicked(uri: Uri) = Unit

    override fun onDocumentsPicked(uris: List<Uri>) = Unit

    override fun onOpenRenameDialogClick(uri: Uri) = Unit

    override fun onOpenRemoveDialogClick(uri: Uri) = Unit
}
