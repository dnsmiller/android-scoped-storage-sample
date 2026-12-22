package com.sample.scoped_storage.core.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.StringRes

class ComponentToastImpl(private val context: Context) : ComponentToast {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun show(@StringRes resource: Int) {
        mainHandler.post {
            Toast.makeText(context, resource, Toast.LENGTH_SHORT).show()
        }
    }
}
