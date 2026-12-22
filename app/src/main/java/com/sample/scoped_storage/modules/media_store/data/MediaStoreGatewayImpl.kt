package com.sample.scoped_storage.modules.media_store.data

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.core.utils.getNullableLongFromColumn
import com.sample.scoped_storage.core.utils.getNullableStringFromColumn
import com.sample.scoped_storage.core.utils.longOrNull
import com.sample.scoped_storage.core.utils.stringOrNull
import com.sample.scoped_storage.core.utils.writeWithRollback
import com.sample.scoped_storage.modules.media_store.domain.DetailedMediaFile
import com.sample.scoped_storage.modules.media_store.domain.MediaFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val JPEG_QUALITY = 100

/**
 * Interaction with media files is performed through the content resolver
 */
class MediaStoreGatewayImpl(
    private val resolver: ContentResolver
) : MediaStoreGateway {

    /**
     * Load all media files according to the selected type
     * @return list of MediaFile models
     */
    override suspend fun loadMediaFiles(
        filter: TypeFilter
    ): List<MediaFile> = withContext(Dispatchers.IO) {
        val projection = arrayOf( // To save resources, we select only the required fields
            FileColumns._ID,
            FileColumns.DISPLAY_NAME,
            FileColumns.MIME_TYPE,
            FileColumns.SIZE,
            FileColumns.DATE_ADDED
        )

        val uriContent = when (filter) {
            TypeFilter.All -> MediaStore.Files.getContentUri("external")
            TypeFilter.Images -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            TypeFilter.Videos -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            TypeFilter.Audio -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val selection = if (filter == TypeFilter.All) {
            "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, " +
                    "${FileColumns.MEDIA_TYPE_VIDEO}, ${FileColumns.MEDIA_TYPE_AUDIO})"
        } else {
            null
        }

        val sortOrder =
            "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.MediaColumns._ID} DESC"

        val result = resolver.query(uriContent, projection, selection, null, sortOrder)
            ?: throw IOException("MediaStore query failed")

        result.use { cursor ->
            val files = ArrayList<MediaFile>(cursor.count)
            val rows = MediaRows(cursor)
            while (cursor.moveToNext()) {
                ensureActive()
                rows.read()?.let(files::add)
            }
            files
        }
    }

    override suspend fun writeImage(fileName: String, bitmap: Bitmap) =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create image")

            writeWithRollback(
                rollback = {
                    if (resolver.delete(
                            uri,
                            null,
                            null
                        ) != 1
                    ) throw IOException("Could not remove incomplete image")
                }
            ) {
                val output =
                    resolver.openOutputStream(uri) ?: throw IOException("Could not open image")
                output.use {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)) {
                        throw IOException("Could not encode JPEG")
                    }
                }
                ensureActive()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val publish =
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    if (resolver.update(uri, publish, null, null) != 1) {
                        throw IOException("Could not publish image")
                    }
                }
            }
        }

    override suspend fun openMediaFile(uri: Uri): DetailedMediaFile? = withContext(Dispatchers.IO) {
        val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            FileColumns.RELATIVE_PATH
        } else {
            FileColumns.DATA
        }
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@withContext null
            val name = cursor.getNullableStringFromColumn(FileColumns.DISPLAY_NAME)
                ?: return@withContext null
            val mimeType = cursor.getNullableStringFromColumn(
                FileColumns.MIME_TYPE
            ) ?: return@withContext null
            DetailedMediaFile(
                uri = uri,
                name = name,
                title = cursor.getNullableStringFromColumn(FileColumns.TITLE),
                path = cursor.getNullableStringFromColumn(pathColumn),
                mimeType = mimeType,
                sizeBytes = cursor.getNullableLongFromColumn(FileColumns.SIZE)?.takeIf { it >= 0 },
                dateAdded = cursor.getNullableLongFromColumn(FileColumns.DATE_ADDED)
                    ?.let(TimeUnit.SECONDS::toMillis),
                dateTaken = cursor.getNullableLongFromColumn(MediaStore.Images.ImageColumns.DATE_TAKEN),
                description = cursor.getNullableStringFromColumn(MediaStore.Images.ImageColumns.DESCRIPTION),
                height = cursor.getNullableStringFromColumn(FileColumns.HEIGHT),
                width = cursor.getNullableStringFromColumn(FileColumns.WIDTH),
                duration = cursor.getNullableLongFromColumn(MediaStore.Video.VideoColumns.DURATION)
                    ?.let(TimeUnit.MILLISECONDS::toSeconds)
            )
        }
    }

    override suspend fun removeMediaFile(uri: Uri, allowConfirmation: Boolean): DeleteResult =
        withContext(Dispatchers.IO) {
            try {
                if (resolver.delete(
                        uri,
                        null,
                        null
                    ) > 0
                ) DeleteResult.Deleted else DeleteResult.NotFound
            } catch (error: SecurityException) {
                if (!allowConfirmation) throw error
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                        // The system performs the deletion itself on approval.
                        val request = MediaStore.createDeleteRequest(resolver, listOf(uri))
                        DeleteResult.NeedsConfirmation(
                            request.intentSender,
                            retryAfterApproval = false
                        )
                    }

                    Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && error is RecoverableSecurityException ->
                        DeleteResult.NeedsConfirmation(
                            error.userAction.actionIntent.intentSender,
                            retryAfterApproval = true
                        )

                    else -> throw error
                }
            }
        }
}

private class MediaRows(private val cursor: Cursor) {
    private val idColumn = cursor.getColumnIndex(FileColumns._ID)
    private val nameColumn = cursor.getColumnIndex(FileColumns.DISPLAY_NAME)
    private val typeColumn = cursor.getColumnIndex(FileColumns.MIME_TYPE)
    private val sizeColumn = cursor.getColumnIndex(FileColumns.SIZE)
    private val dateColumn = cursor.getColumnIndex(FileColumns.DATE_ADDED)

    fun read(): MediaFile? {
        val id = cursor.longOrNull(idColumn)
        val name = cursor.stringOrNull(nameColumn)
        val type = cursor.stringOrNull(typeColumn)?.substringBefore('/').orEmpty()
        val collection = when (type) {
            TypeFilter.Images.mediaType -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            TypeFilter.Videos.mediaType -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            TypeFilter.Audio.mediaType -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            else -> null
        }
        if (id == null || name == null || collection == null) return null
        return MediaFile(
            id = id,
            collection = collection,
            name = name,
            type = type,
            sizeBytes = cursor.longOrNull(sizeColumn)?.takeIf { it >= 0 },
            date = cursor.longOrNull(dateColumn)?.let(TimeUnit.SECONDS::toMillis)
        )
    }
}
