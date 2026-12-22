package com.sample.scoped_storage.core.ui.widgets

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.sample.scoped_storage.core.utils.TypeFilter

@Composable
fun ImageViewer(
    uri: Uri,
    type: String,
    modifier: Modifier = Modifier,
    thumbnail: Boolean = false
) {
    val mediaType = type.substringBefore('/')
    val video = mediaType == TypeFilter.Videos.mediaType
    if (!video && mediaType != TypeFilter.Images.mediaType) return
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(uri)
            .crossfade(true)
            .apply { if (video) decoderFactory(VideoFrameDecoder.Factory()) }
            .build(),
        contentDescription = null,
        contentScale = if (thumbnail) ContentScale.Crop else ContentScale.Fit,
        modifier = modifier
            .then(
                if (thumbnail) {
                    Modifier.size(52.dp)
                } else {
                    Modifier.fillMaxWidth().heightIn(max = 360.dp)
                }
            )
            .clip(
                if (thumbnail) {
                    MaterialTheme.shapes.small
                } else {
                    MaterialTheme.shapes.large
                }
            )
    )
}
