package com.sample.scoped_storage.core.utils

import androidx.annotation.StringRes
import com.sample.scoped_storage.R

enum class TypeFilter(val mediaType: String, @StringRes val resource: Int) {
    All("*", R.string.filter_all),
    Images("image", R.string.filter_images),
    Audio("audio", R.string.filter_audio),
    Videos("video", R.string.filter_videos);

    val mime = "$mediaType/*"
}
