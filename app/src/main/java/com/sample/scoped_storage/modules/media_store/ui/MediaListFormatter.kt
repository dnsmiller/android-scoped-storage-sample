package com.sample.scoped_storage.modules.media_store.ui

import com.sample.scoped_storage.core.data.FILE_DATE_PATTERN
import com.sample.scoped_storage.core.ui.formatFileSize
import com.sample.scoped_storage.modules.media_store.domain.MediaFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Each list owns its formatter. SimpleDateFormat is mutable and must not be shared between threads.
internal class MediaListFormatter(
    private val locale: Locale,
    zone: TimeZone,
    private val fileLabel: String,
    private val unknownSize: String
) {
    private val dates = SimpleDateFormat(FILE_DATE_PATTERN, locale).apply { timeZone = zone }

    fun format(file: MediaFile): String = buildString {
        append(file.type).append(' ').append(fileLabel)
        append(" · ").append(file.sizeBytes?.formatFileSize(locale) ?: unknownSize)
        file.date?.let { append(" · ").append(dates.format(Date(it))) }
    }
}
