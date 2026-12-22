package com.sample.scoped_storage.modules.media_store

import androidx.core.net.toUri
import com.sample.scoped_storage.modules.media_store.domain.MediaFile
import com.sample.scoped_storage.modules.media_store.ui.MediaListFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class MediaListFormatterTest {
    private val images = "content://media/external/images/media".toUri()

    @Test
    fun missingMetadataDoesNotReuseThePreviousRow() {
        val formatter = MediaListFormatter(
            locale = Locale.US,
            zone = TimeZone.getTimeZone("UTC"),
            fileLabel = "file",
            unknownSize = "Unknown"
        )
        val first = MediaFile(
            id = 1,
            collection = images,
            name = "first.jpg",
            type = "image",
            sizeBytes = 0,
            date = 0
        )
        val next = MediaFile(
            id = 2,
            collection = images,
            name = "next.jpg",
            type = "image",
            sizeBytes = null,
            date = null
        )
        assertEquals("image file · 0 B · 01.01.1970 00:00:00", formatter.format(first))
        assertEquals("image file · Unknown", formatter.format(next))
    }

    @Test
    fun separateListsRespectTheirLocaleAndTimeZone() {
        val file = MediaFile(
            id = 1,
            collection = images,
            name = "photo.jpg",
            type = "image",
            sizeBytes = 1536,
            date = 0
        )
        val us = MediaListFormatter(
            locale = Locale.US,
            zone = TimeZone.getTimeZone("UTC"),
            fileLabel = "file",
            unknownSize = "Unknown"
        )
        val german = MediaListFormatter(
            locale = Locale.GERMANY,
            zone = TimeZone.getTimeZone("GMT+01:00"),
            fileLabel = "file",
            unknownSize = "Unknown"
        )
        assertEquals("image file · 1,50 KiB · 01.01.1970 01:00:00", german.format(file))
        assertEquals("image file · 1.50 KiB · 01.01.1970 00:00:00", us.format(file))
    }
}
