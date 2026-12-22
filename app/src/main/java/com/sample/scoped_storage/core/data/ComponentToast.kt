package com.sample.scoped_storage.core.data

import androidx.annotation.StringRes

fun interface ComponentToast {
    fun show(@StringRes resource: Int)
}
