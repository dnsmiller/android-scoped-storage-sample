package com.sample.scoped_storage.modules.media_store

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.provider.MediaStore.MediaColumns
import android.util.Log
import androidx.core.net.toUri
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.sample.scoped_storage.modules.media_store.data.DeleteResult
import com.sample.scoped_storage.modules.media_store.data.MediaStoreGatewayImpl
import com.sample.scoped_storage.modules.media_store.ui.MediaListFormatter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import java.util.TimeZone
import kotlin.system.measureNanoTime

@SdkSuppress(minSdkVersion = 29)
class MediaStoreGatewayTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val provider = TestProvider()
    private val gateway = MediaStoreGatewayImpl(ContentResolver.wrap(provider))
    private val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

    @Test
    fun missingInsertDoesNotDeleteAnything() {
        provider.insertResult = null
        assertThrows(IOException::class.java) {
            runBlocking { gateway.writeImage("test", bitmap) }
        }
        assertTrue(provider.deleted.isEmpty())
        assertNull(provider.published)
    }

    @Test
    fun failedStreamPreservesOriginalErrorEvenIfCleanupFails() {
        provider.failOpen = true
        provider.failDelete = true
        val failure = assertThrows(FileNotFoundException::class.java) {
            runBlocking { gateway.writeImage("test", bitmap) }
        }
        assertTrue(failure.suppressed.single() is SecurityException)
        assertEquals(listOf(provider.item), provider.deleted)
        assertNull(provider.published)
    }

    @Test
    fun failedStreamRecordsWhenCleanupDeletesNoRows() {
        provider.failOpen = true
        provider.deleteCount = 0
        val failure = assertThrows(FileNotFoundException::class.java) {
            runBlocking { gateway.writeImage("test", bitmap) }
        }
        assertTrue(failure.suppressed.single() is IOException)
        assertEquals(listOf(provider.item), provider.deleted)
    }

    @Test
    fun failedPublicationRollsBackOnlyTheInsertedRow() {
        provider.updateCount = 0
        assertThrows(IOException::class.java) {
            runBlocking { gateway.writeImage("test", bitmap) }
        }
        assertEquals(listOf(provider.item), provider.deleted)
    }

    @Test
    fun successfulWritePublishesJpegOnce() = runBlocking {
        gateway.writeImage("test", bitmap)
        assertEquals("test.jpg", provider.inserted?.getAsString(MediaColumns.DISPLAY_NAME))
        assertEquals("image/jpeg", provider.inserted?.getAsString(MediaColumns.MIME_TYPE))
        assertEquals(1, provider.inserted?.getAsInteger(MediaColumns.IS_PENDING))
        assertEquals(0, provider.published?.getAsInteger(MediaColumns.IS_PENDING))
        assertTrue(provider.deleted.isEmpty())
    }

    @Test
    fun directDeleteRequiresAnAffectedRow() = runBlocking {
        assertEquals(DeleteResult.Deleted, gateway.removeMediaFile(provider.item))
        provider.deleteCount = 0
        assertEquals(DeleteResult.NotFound, gateway.removeMediaFile(provider.item))
    }

    @Test
    fun listRequestsStableOrderAndSkipsUnsupportedTypes() = runBlocking {
        val files = gateway.loadMediaFiles()
        assertEquals("date_added DESC, _id DESC", provider.order)
        assertEquals(listOf("first", "second"), files.map { it.name })
        assertEquals("content://media/external/images/media/3", files.first().uri.toString())
    }

    @Test
    fun largeLibraryKeepsOrderAndFormatsVisibleRows() = runBlocking {
        val count = 5_000
        val profile = InstrumentationRegistry.getArguments().getString("profileLibrary") == "true"
        repeat(if (profile) 7 else 1) { run ->
            val cursor = MatrixCursor(
                arrayOf("_id", "_display_name", "mime_type", "_size", "date_added"),
                count
            )
            for (id in count downTo 1) {
                cursor.newRow().add(id).add("image-$id.jpg").add("image/jpeg")
                    .add(2_000_000L + id).add(1_700_000_000L + id / 10)
            }
            provider.rows = { cursor }
            val before = allocatedBytes()
            val elapsed = measureNanoTime {
                val files = gateway.loadMediaFiles()
                val formatter =
                    MediaListFormatter(Locale.US, TimeZone.getTimeZone("UTC"), "file", "unknown")
                assertEquals(count, files.size)
                assertEquals("image-$count.jpg", files.first().name)
                assertEquals("image-1.jpg", files.last().name)
                files.take(20).forEach { file ->
                    assertEquals(
                        "content://media/external/images/media/${file.id}",
                        file.uri.toString()
                    )
                    assertTrue(
                        formatter.format(file).startsWith("image file · 1.91 MiB · 14.11.2023 ")
                    )
                }
            }
            val allocated = allocatedBytes() - before
            assertTrue(cursor.isClosed)
            if (profile) Log.i("MediaListProfile", "run=$run ns=$elapsed bytes=$allocated")
        }
    }

    private fun allocatedBytes() = Debug.getRuntimeStat("art.gc.bytes-allocated")?.toLong() ?: 0L

    @Test
    fun ownPhotoCanBePublishedReadAndDeletedWithoutLibraryAccess() = runBlocking {
        val store = MediaStoreGatewayImpl(context.contentResolver)
        val name = "sample-test-${System.nanoTime()}"
        store.writeImage(name, bitmap)
        val file = store.loadMediaFiles().single { it.name == "$name.jpg" }
        try {
            assertEquals("image/jpeg", store.openMediaFile(file.uri)?.mimeType)
        } finally {
            assertEquals(DeleteResult.Deleted, store.removeMediaFile(file.uri))
        }
    }

    @Test
    fun videoSizeUsesLongBytesInListAndDetails() = runBlocking {
        val bytes = 3L * 1024 * 1024 * 1024 + 17
        provider.rows = {
            MatrixCursor(
                arrayOf(
                    "_id",
                    "_display_name",
                    "mime_type",
                    "_size",
                    "date_added"
                )
            ).apply {
                addRow(arrayOf<Any?>(42, "large.mp4", "video/mp4", bytes, null))
            }
        }
        val file = gateway.loadMediaFiles().single()
        val details = requireNotNull(gateway.openMediaFile(file.uri))
        assertEquals(bytes, file.sizeBytes)
        assertEquals(bytes, details.sizeBytes)
        assertNull(file.date)
        assertNull(details.dateAdded)
        assertNull(details.duration)
    }

    @Test
    fun missingSizeAndNullSizeAreNotZero() = runBlocking {
        for (columns in listOf(
            arrayOf("_id", "_display_name", "mime_type"),
            arrayOf("_id", "_display_name", "mime_type", "_size")
        )) {
            provider.rows = {
                MatrixCursor(columns).apply {
                    newRow().add(42).add("item.jpg").add("image/jpeg")
                }
            }
            assertNull(gateway.loadMediaFiles().single().sizeBytes)
            assertNull(requireNotNull(gateway.openMediaFile(provider.item)).sizeBytes)
        }
    }

    @Test
    fun vanishedFileReturnsNoDetails() = runBlocking {
        provider.rows = { MatrixCursor(arrayOf("_id")) }
        assertNull(gateway.openMediaFile(provider.item))
    }

    private class TestProvider : ContentProvider() {
        val item = "content://media/external/images/media/42".toUri()
        val deleted = mutableListOf<Uri>()
        var insertResult: Uri? = item
        var inserted: ContentValues? = null
        var published: ContentValues? = null
        var failOpen = false
        var failDelete = false
        var updateCount = 1
        var deleteCount = 1
        var order: String? = null
        var rows: (() -> MatrixCursor)? = null

        override fun onCreate() = true
        override fun getType(uri: Uri) = "image/jpeg"

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            inserted = values
            return insertResult
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (failOpen) throw FileNotFoundException()
            return ParcelFileDescriptor.open(
                File("/dev/null"),
                ParcelFileDescriptor.MODE_WRITE_ONLY
            )
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            where: String?,
            args: Array<out String>?
        ): Int {
            assertEquals(item, uri)
            published = values
            return updateCount
        }

        override fun delete(uri: Uri, where: String?, args: Array<out String>?): Int {
            deleted += uri
            if (failDelete) {
                throw SecurityException()
            }
            return deleteCount
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            where: String?,
            args: Array<out String>?,
            sort: String?
        ): MatrixCursor {
            order = sort
            rows?.let { return it() }
            return MatrixCursor(projection).apply {
                addRow(arrayOf<Any>(3, "first", "image/jpeg", 1024, 10))
                addRow(arrayOf<Any>(2, "unsupported", "text/plain", 1024, 10))
                addRow(arrayOf<Any>(1, "second", "audio/mpeg", 1024, 10))
            }
        }
    }
}
