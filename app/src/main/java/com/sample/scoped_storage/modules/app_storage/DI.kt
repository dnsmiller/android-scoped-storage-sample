package com.sample.scoped_storage.modules.app_storage

import com.arkivanov.decompose.ComponentContext
import com.sample.scoped_storage.core.utils.ComponentFactory
import com.sample.scoped_storage.modules.app_storage.data.AppStorageGateway
import com.sample.scoped_storage.modules.app_storage.data.FileAppStorageGateway
import com.sample.scoped_storage.modules.app_storage.ui.AppStorageComponent
import com.sample.scoped_storage.modules.app_storage.ui.RealAppStorageComponent
import org.koin.android.ext.koin.androidContext
import org.koin.core.component.get
import org.koin.core.qualifier.named
import org.koin.dsl.module

private val internalStorage = named("internalStorage")
private val externalStorage = named("externalStorage")

val appStorageModule = module {
    single<AppStorageGateway>(internalStorage) {
        val context = androidContext()
        FileAppStorageGateway(context) { context.filesDir }
    }
    single<AppStorageGateway>(externalStorage) {
        val context = androidContext()
        // Resolve on each operation because a removable volume can disappear and return.
        FileAppStorageGateway(context) { context.getExternalFilesDir(null) }
    }
}

fun ComponentFactory.createAppStorageComponent(
    componentContext: ComponentContext
): AppStorageComponent {
    return RealAppStorageComponent(
        componentContext,
        get(),
        get(),
        get(internalStorage),
        get(externalStorage)
    )
}
