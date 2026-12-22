package com.sample.scoped_storage.root.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.slide
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.sample.scoped_storage.core.ui.theme.AppTheme
import com.sample.scoped_storage.modules.app_storage.ui.AppStorageUi
import com.sample.scoped_storage.modules.file_picker.ui.FilePickerUi
import com.sample.scoped_storage.modules.media_store.ui.MediaStoreUi
import com.sample.scoped_storage.navigation.ui.FakeNavigationComponent
import com.sample.scoped_storage.navigation.ui.NavigationUi

@OptIn(ExperimentalDecomposeApi::class)
@Composable
fun RootUi(
    component: RootComponent,
    modifier: Modifier = Modifier
) {
    AppTheme {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = modifier.fillMaxSize()
        ) {
            Children(
                stack = component.childStack,
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                animation = stackAnimation<Any, RootComponent.Child>(slide())
            ) { child ->
                when (val instance = child.instance) {
                    is RootComponent.Child.Navigation -> NavigationUi(component = instance.component)
                    is RootComponent.Child.AppStorage -> AppStorageUi(component = instance.component)
                    is RootComponent.Child.MediaStore -> MediaStoreUi(component = instance.component)
                    is RootComponent.Child.FilePicker -> FilePickerUi(component = instance.component)
                }
            }
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun RootUiPreview() {
    AppTheme {
        RootUi(FakeRootComponent())
    }
}

private class FakeRootComponent : RootComponent {

    override val childStack = MutableValue(
        ChildStack(
            configuration = "<fake>",
            instance = RootComponent.Child.Navigation(FakeNavigationComponent())
        )
    )
}
