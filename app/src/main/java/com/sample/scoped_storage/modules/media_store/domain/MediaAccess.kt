package com.sample.scoped_storage.modules.media_store.domain

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.annotation.SuppressLint
import android.os.Build.VERSION_CODES
import com.sample.scoped_storage.core.utils.TypeFilter

data class MediaAccess(
    val level: Level,
    val permissions: List<String>,
    val canReselect: Boolean,
    val canQuery: Boolean,
    val canWrite: Boolean
) {
    enum class Level { Full, Partial, None }
}

// Always evaluate the current grants. A permission result only covers the last request.
@SuppressLint("InlinedApi") // SDK checks use an explicit parameter so they can be exercised in JVM tests.
fun mediaAccess(sdk: Int, filter: TypeFilter, granted: (String) -> Boolean): MediaAccess {
    if (sdk < VERSION_CODES.TIRAMISU) return legacyMediaAccess(sdk, granted)

    val required = when (filter) {
        TypeFilter.Images -> listOf(READ_MEDIA_IMAGES)
        TypeFilter.Videos -> listOf(READ_MEDIA_VIDEO)
        TypeFilter.Audio -> listOf(READ_MEDIA_AUDIO)
        TypeFilter.All -> listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_AUDIO)
    }

    val missing = required.filterNot(granted)
    val visual = sdk >= VERSION_CODES.UPSIDE_DOWN_CAKE &&
            missing.any { it == READ_MEDIA_IMAGES || it == READ_MEDIA_VIDEO }

    val selected = visual && granted(READ_MEDIA_VISUAL_USER_SELECTED)

    return MediaAccess(
        level = when {
            missing.isEmpty() -> MediaAccess.Level.Full
            selected || missing.size < required.size -> MediaAccess.Level.Partial
            else -> MediaAccess.Level.None
        },
        permissions = if (visual) missing + READ_MEDIA_VISUAL_USER_SELECTED else missing,
        canReselect = selected,
        canQuery = true,
        canWrite = true
    )
}

private fun legacyMediaAccess(sdk: Int, granted: (String) -> Boolean): MediaAccess {
    val read = granted(READ_EXTERNAL_STORAGE)
    val scoped = sdk >= VERSION_CODES.Q
    return MediaAccess(
        level = if (read) MediaAccess.Level.Full else MediaAccess.Level.None,
        permissions = if (read) emptyList() else listOf(READ_EXTERNAL_STORAGE),
        canReselect = false,
        canQuery = scoped || read, // App-owned media remains available on Android 10+.
        canWrite = scoped || granted(WRITE_EXTERNAL_STORAGE)
    )
}
