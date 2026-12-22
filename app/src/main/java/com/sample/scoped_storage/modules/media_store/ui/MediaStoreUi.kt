package com.sample.scoped_storage.modules.media_store.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.ui.launchSystemActivity
import com.sample.scoped_storage.core.ui.theme.AppTheme
import com.sample.scoped_storage.core.ui.widgets.ControlButton
import com.sample.scoped_storage.core.ui.widgets.EmptyFiles
import com.sample.scoped_storage.core.ui.widgets.FileField
import com.sample.scoped_storage.core.ui.widgets.FileRow
import com.sample.scoped_storage.core.ui.widgets.ImageViewer
import com.sample.scoped_storage.core.ui.widgets.SectionTitle
import com.sample.scoped_storage.core.ui.widgets.SelectableButton
import com.sample.scoped_storage.core.ui.widgets.SlideAnimationScreen
import com.sample.scoped_storage.core.ui.widgets.StorageScreen
import com.sample.scoped_storage.core.ui.widgets.verticalScrollbar
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.modules.media_store.domain.MediaAccess
import com.sample.scoped_storage.modules.media_store.domain.MediaFile
import com.sample.scoped_storage.modules.media_store.domain.mediaAccess
import java.util.TimeZone

@Composable
fun MediaStoreUi(
    component: MediaStoreComponent,
    modifier: Modifier = Modifier
) {
    MediaLaunchers(component)
    BackHandler(enabled = component.selectedMediaFile != null) {
        component.onContentBack()
    }

    StorageScreen(
        title = stringResource(R.string.media_store_title),
        modifier = modifier,
        actions = {
            if (component.selectedMediaFile == null) {
                IconButton(onClick = component::onLoadMedia) {
                    Icon(
                        painterResource(R.drawable.ic_refresh),
                        stringResource(R.string.media_store_refresh)
                    )
                }
            }
        }
    ) { content -> MediaStoreContent(component, content) }
}

@Composable
private fun MediaLaunchers(component: MediaStoreComponent) {
    val callbacks = component.launchCallbacks
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            callbacks.onPermissionsResult()
        }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) {
        callbacks.onCameraResult(it)
    }
    val delete =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            if (it.data?.hasExtra(ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION) == true) {
                callbacks.onLaunchFailed()
            } else {
                callbacks.onDeleteResult(it.resultCode == Activity.RESULT_OK)
            }
        }

    val request = component.launchRequest ?: return
    LaunchedEffect(request) {
        callbacks.onLaunchStarted()
        launchSystemActivity(callbacks::onLaunchFailed) {
            when (request) {
                is MediaLaunch.Permissions -> permissions.launch(request.names.toTypedArray())
                MediaLaunch.Camera -> camera.launch()
                is MediaLaunch.ConfirmDelete -> delete.launch(
                    IntentSenderRequest.Builder(request.sender).build()
                )
            }
        }
    }
}

@Composable
private fun MediaStoreContent(
    component: MediaStoreComponent,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberLazyListState()
    Box(modifier = modifier) {
        SlideAnimationScreen(
            firstScreen = { MediaStoreListContent(component, scrollState) },
            secondScreen = { component.selectedMediaFile?.let { FileContent(file = it) } },
            isShowSecondScreen = component.selectedMediaFile != null
        )
    }
}

@Composable
private fun MediaStoreListContent(component: MediaStoreComponent, scrollState: LazyListState) {
    val files = component.mediaFiles
    val locale = LocalLocale.current.platformLocale
    val zone = TimeZone.getDefault()
    val label = stringResource(R.string.media_store_file)
    val unknown = stringResource(R.string.file_metadata_unknown)
    val formatter = remember(locale, zone, label, unknown) {
        MediaListFormatter(locale, zone, label, unknown)
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 8.dp,
                end = 16.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScrollbar(scrollState, 4.dp),
            state = scrollState
        ) {
            item {
                MediaFilters(component)
            }
            if (component.access.level != MediaAccess.Level.Full) {
                item { AccessOptions(component) }
            }
            item {
                ControlButton(
                    text = stringResource(R.string.media_store_take_photo),
                    onClick = component::onTakePhoto,
                    icon = R.drawable.ic_camera
                )
            }
            if (!component.isRefreshing && files.isEmpty() && component.access.canQuery) {
                item { EmptyFiles(R.drawable.ic_media, R.string.media_empty) }
            }
            items(files, key = { it.id }) { file ->
                val uri = remember(file) { file.uri }
                FileRow(
                    name = file.name,
                    supportingText = remember(file, formatter) { formatter.format(file) },
                    removeLabel = R.string.media_store_file_remove,
                    onOpen = { component.onFileClick(uri) },
                    onRemove = { component.onFileRemoveClick(uri) }
                ) {
                    if (file.type == TypeFilter.Audio.mediaType) {
                        Icon(
                            painterResource(R.drawable.ic_audio), null,
                            modifier = Modifier.padding(12.dp).size(28.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        ImageViewer(uri, file.type, thumbnail = true)
                    }
                }
            }
        }
        if (component.isRefreshing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MediaFilters(component: MediaStoreComponent) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TypeFilter.entries.forEach { type ->
            SelectableButton(
                text = stringResource(type.resource),
                isSelected = component.filter == type,
                onClick = { component.onChangeFilter(type) }
            )
        }
    }
}

@Composable
private fun AccessOptions(component: MediaStoreComponent) {
    val access = component.access
    val context = LocalContext.current
    val message = when {
        access.canReselect -> R.string.media_store_selected_access
        access.level == MediaAccess.Level.Partial -> R.string.media_store_partial_access
        access.canQuery -> R.string.media_store_own_access
        else -> R.string.media_store_permission_denied_title
    }
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_lock), null)
                Text(
                    stringResource(R.string.media_access_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = component::onRequestAccess,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    val label = if (access.canReselect) {
                        R.string.media_store_reselect
                    } else {
                        R.string.media_store_grant
                    }
                    Text(stringResource(label))
                }
                TextButton(
                    onClick = {
                        val uri = "package:${context.packageName}".toUri()
                        launchSystemActivity(component.launchCallbacks::onSettingsLaunchFailed) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    uri
                                )
                            )
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(stringResource(R.string.media_store_settings))
                }
            }
        }
    }
}

@Composable
private fun FileContent(file: DetailedMediaFileViewData) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionTitle(R.string.media_store_file_content_preview)
        if (file.mimeType.startsWith("audio/")) {
            Icon(
                painterResource(
                    id = R.drawable.ic_audio
                ),
                contentDescription = null,
                modifier = Modifier
                    .size(64.dp)
                    .align(CenterHorizontally),
                tint = MaterialTheme.colorScheme.secondary
            )
        } else {
            ImageViewer(file.uri, file.mimeType)
        }
        Card(shape = MaterialTheme.shapes.large) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                FileField(R.string.media_store_file_name, file.name)
                FileField(R.string.media_store_file_title, file.title)
                FileField(R.string.media_store_file_path, file.path)
                FileField(R.string.media_store_file_mime_type, file.mimeType)
                FileField(
                    R.string.media_store_file_size,
                    file.size ?: stringResource(R.string.file_metadata_unknown)
                )
                FileField(R.string.media_store_file_date_added, file.dateAdded)
                FileField(R.string.media_store_file_date_taken, file.dateTaken)
                FileField(R.string.media_store_file_description, file.description)
                FileField(R.string.media_store_file_resolution, file.resolution)
                FileField(R.string.media_store_file_duration, file.duration)
            }
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun MediaStoreUiPreview() {
    AppTheme {
        MediaStoreContent(
            FakeMediaStoreComponent()
        )
    }
}

private class FakeMediaStoreComponent : MediaStoreComponent {

    override val access = mediaAccess(34, TypeFilter.All) { false }
    override val launchRequest: MediaLaunch? = null
    override val isRefreshing = false
    override val filter = TypeFilter.All
    override val mediaFiles = emptyList<MediaFile>()
    override val selectedMediaFile: DetailedMediaFileViewData? = null

    override fun onLoadMedia() = Unit
    override fun onRequestAccess() = Unit
    override fun onTakePhoto() = Unit
    override fun onChangeFilter(filter: TypeFilter) = Unit
    override fun onFileClick(uri: Uri) = Unit
    override fun onFileRemoveClick(uri: Uri) = Unit
    override fun onContentBack() = Unit

    override val launchCallbacks = object : MediaStoreComponent.LaunchCallbacks {
        override fun onLaunchStarted() = Unit
        override fun onLaunchFailed() = Unit
        override fun onSettingsLaunchFailed() = Unit
        override fun onPermissionsResult() = Unit
        override fun onCameraResult(bitmap: Bitmap?) = Unit
        override fun onDeleteResult(approved: Boolean) = Unit
    }
}
