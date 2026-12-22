package com.sample.scoped_storage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.arkivanov.decompose.defaultComponentContext
import com.sample.scoped_storage.core.koin
import com.sample.scoped_storage.core.utils.ComponentFactory
import com.sample.scoped_storage.root.createRootComponent
import com.sample.scoped_storage.root.ui.RootUi

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val componentFactory = application.koin.get<ComponentFactory>()
        val rootComponent = componentFactory
            .createRootComponent(defaultComponentContext())

        setContent {
            RootUi(rootComponent)
        }
    }
}
