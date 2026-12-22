package com.sample.scoped_storage.core

import com.sample.scoped_storage.core.data.ComponentToast
import com.sample.scoped_storage.core.data.ComponentToastImpl
import com.sample.scoped_storage.core.data.CurrentTime
import com.sample.scoped_storage.core.data.CurrentTimeImpl
import com.sample.scoped_storage.core.data.Logger
import com.sample.scoped_storage.core.data.LoggerImpl
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val coreModule = module {
    single<ComponentToast> { ComponentToastImpl(androidContext()) }
    single<Logger> { LoggerImpl(get()) }
    single<CurrentTime> { CurrentTimeImpl() }
}
