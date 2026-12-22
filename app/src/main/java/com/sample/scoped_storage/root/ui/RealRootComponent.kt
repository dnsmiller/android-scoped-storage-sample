package com.sample.scoped_storage.root.ui

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.value.Value
import com.sample.scoped_storage.core.data.Logger
import com.sample.scoped_storage.core.utils.ComponentFactory
import com.sample.scoped_storage.modules.app_storage.createAppStorageComponent
import com.sample.scoped_storage.modules.file_picker.createFilePickerComponent
import com.sample.scoped_storage.modules.media_store.createMediaStoreComponent
import com.sample.scoped_storage.navigation.createNavigationComponent
import com.sample.scoped_storage.navigation.ui.NavigationComponent
import com.sample.scoped_storage.navigation.ui.NavigationModule
import kotlinx.serialization.Serializable

class RealRootComponent(
    componentContext: ComponentContext,
    private val componentFactory: ComponentFactory,
    private val logger: Logger
) : ComponentContext by componentContext, RootComponent {

    private val navigation = StackNavigation<ChildConfig>()

    override val childStack: Value<ChildStack<*, RootComponent.Child>> = childStack(
        source = navigation,
        serializer = ChildConfig.serializer(),
        initialConfiguration = ChildConfig.Navigation,
        handleBackButton = true,
        childFactory = ::createChild
    )

    private fun createChild(
        config: ChildConfig,
        componentContext: ComponentContext
    ): RootComponent.Child {
        logger.log("RootComponent navigate to ${config::class.simpleName}")
        return when (config) {
            is ChildConfig.Navigation -> RootComponent.Child.Navigation(
                componentFactory.createNavigationComponent(componentContext, ::onNavigationOutput)
            )

            is ChildConfig.AppStorage -> RootComponent.Child.AppStorage(
                componentFactory.createAppStorageComponent(componentContext)
            )

            is ChildConfig.MediaStore -> RootComponent.Child.MediaStore(
                componentFactory.createMediaStoreComponent(componentContext)
            )

            is ChildConfig.FilePicker -> RootComponent.Child.FilePicker(
                componentFactory.createFilePickerComponent(componentContext)
            )
        }
    }

    private fun onNavigationOutput(output: NavigationComponent.Output) {
        when (output) {
            is NavigationComponent.Output.ModuleRequested -> {
                when (output.type) {
                    NavigationModule.AppStorage -> {
                        navigation.pushNew(ChildConfig.AppStorage)
                    }

                    NavigationModule.MediaStore -> {
                        navigation.pushNew(ChildConfig.MediaStore)
                    }

                    NavigationModule.FilePicker -> {
                        navigation.pushNew(ChildConfig.FilePicker)
                    }
                }
            }
        }
    }

    @Serializable
    private sealed interface ChildConfig {
        @Serializable
        object Navigation : ChildConfig

        @Serializable
        object AppStorage : ChildConfig

        @Serializable
        object MediaStore : ChildConfig

        @Serializable
        object FilePicker : ChildConfig
    }
}
