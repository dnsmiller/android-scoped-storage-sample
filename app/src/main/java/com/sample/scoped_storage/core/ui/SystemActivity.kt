package com.sample.scoped_storage.core.ui

import android.content.ActivityNotFoundException

internal inline fun launchSystemActivity(onFailure: () -> Unit, launch: () -> Unit) {
    try {
        launch()
    } catch (_: ActivityNotFoundException) {
        onFailure()
    } catch (_: SecurityException) {
        onFailure()
    }
}
