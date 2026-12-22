package com.sample.scoped_storage.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FileSizeTest {
    @Test
    fun bytesAreNotRoundedDownToZero() {
        assertEquals("0 B", 0L.formatFileSize())
        assertEquals("1023 B", 1023L.formatFileSize())
    }

    @Test
    fun largeVideosKeepTheirSize() {
        val bytes = 3L * 1024 * 1024 * 1024
        assertEquals(
            String.format(
                locale = Locale.getDefault(),
                format = "%.2f GiB",
                3.0
            ), bytes.formatFileSize()
        )
    }
}
