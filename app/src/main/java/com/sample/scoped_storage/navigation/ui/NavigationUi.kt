package com.sample.scoped_storage.navigation.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.ui.theme.AppTheme

private const val MAX_FONT_SCALE_FOR_DECORATIONS = 1.35f
private const val ILLUSTRATION_WEIGHT = 0.78f

@Composable
fun NavigationUi(
    component: NavigationComponent,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 620.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_title),
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                if (LocalDensity.current.fontScale <= MAX_FONT_SCALE_FOR_DECORATIONS) {
                    Image(
                        painter = painterResource(R.drawable.storage_illustration),
                        contentDescription = null,
                        modifier = Modifier.weight(ILLUSTRATION_WEIGHT).heightIn(max = 156.dp)
                    )
                }
            }
            Destination(
                R.string.app_storage_title, R.string.home_storage, R.drawable.ic_folder,
                colors.primaryContainer, colors.onPrimaryContainer, component::onAppStorageClick
            )
            Destination(
                R.string.media_store_title, R.string.home_media, R.drawable.ic_media,
                colors.secondaryContainer, colors.onSecondaryContainer, component::onMediaStoreClick
            )
            Destination(
                R.string.file_picker_title, R.string.home_picker, R.drawable.ic_document,
                colors.tertiaryContainer, colors.onTertiaryContainer, component::onFilePickerClick
            )
        }
    }
}

@Composable
private fun Destination(
    @StringRes title: Int,
    @StringRes description: Int,
    @DrawableRes icon: Int,
    background: Color,
    foreground: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = background, contentColor = foreground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 116.dp)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (LocalDensity.current.fontScale <= MAX_FONT_SCALE_FOR_DECORATIONS) {
                Surface(
                    shape = CircleShape,
                    color = foreground.copy(alpha = 0.10f)
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.padding(13.dp).size(26.dp),
                        tint = foreground
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(description),
                    style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading)
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_forward),
                contentDescription = null
            )
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun NavigationUiPreview() {
    AppTheme {
        NavigationUi(FakeNavigationComponent())
    }
}

internal class FakeNavigationComponent : NavigationComponent {

    override fun onAppStorageClick() = Unit

    override fun onMediaStoreClick() = Unit

    override fun onFilePickerClick() = Unit
}
