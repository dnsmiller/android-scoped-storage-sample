package com.sample.scoped_storage.modules.app_storage.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.ui.theme.AppTheme
import com.sample.scoped_storage.core.ui.widgets.ControlButton
import com.sample.scoped_storage.core.ui.widgets.EmptyFiles
import com.sample.scoped_storage.core.ui.widgets.FileField
import com.sample.scoped_storage.core.ui.widgets.FileRow
import com.sample.scoped_storage.core.ui.widgets.SectionTitle
import com.sample.scoped_storage.core.ui.widgets.SlideAnimationScreen
import com.sample.scoped_storage.core.ui.widgets.StorageScreen
import com.sample.scoped_storage.core.ui.widgets.verticalScrollbar
import com.sample.scoped_storage.modules.app_storage.domain.FileName
import com.sample.scoped_storage.modules.app_storage.domain.FileNameWithContent

@Composable
fun AppStorageUi(component: AppStorageComponent, modifier: Modifier = Modifier) {
    BackHandler(enabled = component.isShowFileContent, onBack = component::onContentBack)
    val listState = rememberLazyListState()
    StorageScreen(stringResource(R.string.app_storage_title), modifier) { content ->
        Box(content) {
            SlideAnimationScreen(
                firstScreen = { AppStorageContent(component, listState) },
                secondScreen = { LogContent(component.selectedFile) },
                isShowSecondScreen = component.isShowFileContent
            )
        }
    }
}

@Composable
private fun AppStorageContent(component: AppStorageComponent, listState: LazyListState) {
    val state = component.directory
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = 20.dp,
            top = 12.dp,
            end = 20.dp,
            bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScrollbar(listState, 4.dp)
    ) {
        item {
            StorageCard(component, state)
        }

        if (state is DirectoryState.Ready) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(R.string.app_storage_logs)
                    Text(
                        stringResource(R.string.app_storage_save_log_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ControlButton(
                        text = stringResource(R.string.app_storage_save_log_button),
                        onClick = component::onSaveLogClick,
                        icon = R.drawable.ic_add
                    )
                }
            }

            if (state.files.isEmpty()) {
                item { EmptyFiles(R.drawable.ic_document, R.string.app_storage_empty) }
            }

            items(state.files, key = { it.name }) { file ->
                FileRow(
                    name = file.name,
                    removeLabel = R.string.app_storage_file_remove,
                    onOpen = { component.onFileOpenClick(file.name) },
                    onRemove = { component.onFileRemoveClick(file.name) }
                ) {
                    Icon(
                        painterResource(R.drawable.ic_document),
                        null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageCard(component: AppStorageComponent, state: DirectoryState) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.app_storage_type_text),
                style = MaterialTheme.typography.titleMedium
            )
            StorageSelector(component.isInternalStorage, component::onStorageSelected)

            when (state) {
                DirectoryState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                DirectoryState.Unavailable -> {
                    Text(
                        stringResource(R.string.app_storage_unavailable),
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(onClick = component::onRetryClick) {
                        Text(stringResource(R.string.app_storage_retry))
                    }
                }

                is DirectoryState.Ready -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_folder),
                        null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        stringResource(R.string.app_storage_available_space, state.availableSpace),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageSelector(internal: Boolean, onSelect: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(
            R.string.app_storage_type_internal,
            R.string.app_storage_type_external
        ).forEachIndexed { index, label ->
            SegmentedButton(
                selected = internal == (index == 0),
                onClick = { onSelect(index == 0) },
                shape = SegmentedButtonDefaults.itemShape(index, count = 2)
            ) { Text(stringResource(label)) }
        }
    }
}

@Composable
private fun LogContent(file: FileNameWithContent?) {
    if (file == null) {
        Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator() }
        return
    }
    SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FileField(R.string.app_storage_file_name, file.name)

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    text = file.content,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun AppStorageUiPreview() {
    AppTheme {
        AppStorageUi(FakeAppStorageComponent())
    }
}

private class FakeAppStorageComponent : AppStorageComponent {

    override val isInternalStorage = true

    override val directory = DirectoryState.Ready("100 MiB", List(5) { FileName("log $it.txt") })

    override val selectedFile: FileNameWithContent? = null

    override val isShowFileContent = false

    override fun onStorageSelected(internal: Boolean) = Unit

    override fun onRetryClick() = Unit

    override fun onSaveLogClick() = Unit

    override fun onFileOpenClick(fileName: String) = Unit

    override fun onFileRemoveClick(fileName: String) = Unit

    override fun onContentBack() = Unit
}
