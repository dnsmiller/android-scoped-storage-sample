package com.sample.scoped_storage.modules.media_store

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.arkivanov.decompose.ComponentContext
import com.sample.scoped_storage.core.utils.ComponentFactory
import com.sample.scoped_storage.modules.media_store.data.MediaStoreGateway
import com.sample.scoped_storage.modules.media_store.data.MediaStoreGatewayImpl
import com.sample.scoped_storage.modules.media_store.domain.mediaAccess
import com.sample.scoped_storage.modules.media_store.ui.MediaStoreComponent
import com.sample.scoped_storage.modules.media_store.ui.RealMediaStoreComponent
import org.koin.android.ext.koin.androidContext
import org.koin.core.component.get
import org.koin.dsl.module

val mediaStoreModule = module {
    single<MediaStoreGateway> { MediaStoreGatewayImpl(androidContext().contentResolver) }
}

fun ComponentFactory.createMediaStoreComponent(componentContext: ComponentContext): MediaStoreComponent {
    val context = get<Context>()
    return RealMediaStoreComponent(componentContext, get(), get(), get(), get()) { filter ->
        mediaAccess(Build.VERSION.SDK_INT, filter) {
            context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
