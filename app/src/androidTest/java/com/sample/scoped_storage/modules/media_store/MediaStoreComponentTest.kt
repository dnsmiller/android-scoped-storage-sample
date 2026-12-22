package com.sample.scoped_storage.modules.media_store

import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.arkivanov.essenty.statekeeper.getSerializableContainer
import com.arkivanov.essenty.statekeeper.putSerializableContainer
import com.sample.scoped_storage.R
import com.sample.scoped_storage.core.data.ComponentToast
import com.sample.scoped_storage.core.data.CurrentTimeImpl
import com.sample.scoped_storage.core.data.LoggerImpl
import com.sample.scoped_storage.core.ui.launchSystemActivity
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.modules.media_store.data.DeleteResult
import com.sample.scoped_storage.modules.media_store.data.MediaStoreGateway
import com.sample.scoped_storage.modules.media_store.domain.DetailedMediaFile
import com.sample.scoped_storage.modules.media_store.domain.MediaAccess.Level
import com.sample.scoped_storage.modules.media_store.domain.MediaFile
import com.sample.scoped_storage.modules.media_store.domain.mediaAccess
import com.sample.scoped_storage.modules.media_store.ui.MediaLaunch
import com.sample.scoped_storage.modules.media_store.ui.RealMediaStoreComponent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MediaStoreComponentTest {
    private val uri = "content://media/external/images/media/42".toUri()
    private val calls = mutableListOf<Pair<Uri, Boolean>>()
    private val messages = mutableListOf<Int>()
    private var retry = false
    private var sdk = 34
    private val grants = mutableSetOf<String>()
    private val writes = mutableListOf<Bitmap>()
    private var keeper = StateKeeperDispatcher()
    private var lifecycle = LifecycleRegistry()

    private var load: suspend (TypeFilter) -> List<MediaFile> = { emptyList() }
    private var details: DetailedMediaFile? = null

    private val gateway = object : MediaStoreGateway {
        override suspend fun loadMediaFiles(filter: TypeFilter) = load(filter)
        override suspend fun openMediaFile(uri: Uri) = details?.takeIf { it.uri == uri }
        override suspend fun writeImage(fileName: String, bitmap: Bitmap) {
            writes += bitmap
        }

        override suspend fun removeMediaFile(uri: Uri, allowConfirmation: Boolean): DeleteResult {
            calls += uri to allowConfirmation
            if (sdk < 29 || !allowConfirmation) return DeleteResult.Deleted
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val sender =
                PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
            return DeleteResult.NeedsConfirmation(sender.intentSender, retry)
        }
    }

    private fun component(): RealMediaStoreComponent {
        val time = CurrentTimeImpl()
        val toast = ComponentToast { messages += it }
        return RealMediaStoreComponent(
            DefaultComponentContext(lifecycle = lifecycle, stateKeeper = keeper),
            toast, LoggerImpl(time), time, gateway
        ) { filter -> mediaAccess(sdk, filter, grants::contains) }.also { lifecycle.resume() }
    }

    @After
    fun tearDown() = runBlocking(Dispatchers.Main) {
        lifecycle.destroy()
    }

    private fun recreate(): RealMediaStoreComponent {
        // Force Android to serialize the saved state instead of reusing objects in memory.
        val parcel = Parcel.obtain()
        try {
            val bundle = Bundle().apply { putSerializableContainer("state", keeper.save()) }
            parcel.writeBundle(bundle)
            lifecycle.destroy()
            parcel.setDataPosition(0)
            val restored = requireNotNull(parcel.readBundle(javaClass.classLoader))
            keeper =
                StateKeeperDispatcher(requireNotNull(restored.getSerializableContainer("state")))
        } finally {
            parcel.recycle()
        }
        lifecycle = LifecycleRegistry()
        return component()
    }

    private suspend fun RealMediaStoreComponent.awaitRefresh() {
        withTimeout(5000) { while (isRefreshing) delay(5) }
    }

    private fun confirmAfterRecreation(approved: Boolean) {
        val original = component()
        original.onFileRemoveClick(uri)
        assertTrue(original.launchRequest is MediaLaunch.ConfirmDelete)
        original.launchCallbacks.onLaunchStarted()
        val restored = recreate()
        assertNull(restored.launchRequest)
        restored.launchCallbacks.onDeleteResult(approved)
        restored.launchCallbacks.onDeleteResult(approved)
    }

    @Test
    fun android10RetriesOnlyOnceWithTheOriginalUri() = runBlocking(Dispatchers.Main) {
        sdk = 29
        retry = true
        confirmAfterRecreation(true)
        assertEquals(listOf(uri to true, uri to false), calls)
        assertEquals(listOf(R.string.media_store_file_remove_completed), messages)
    }

    @Test
    fun systemDeletionIsNotRepeated() = runBlocking(Dispatchers.Main) {
        confirmAfterRecreation(true)
        assertEquals(listOf(uri to true), calls)
        assertEquals(listOf(R.string.media_store_file_remove_completed), messages)
    }

    @Test
    fun cancellationDoesNotRetryOrReportSuccess() = runBlocking(Dispatchers.Main) {
        sdk = 29
        retry = true
        confirmAfterRecreation(false)
        assertEquals(listOf(uri to true), calls)
        assertEquals(listOf(R.string.media_store_delete_cancelled), messages)
    }

    @Test
    fun deniedReadDoesNotRelaunchOrBlockCamera() = runBlocking(Dispatchers.Main) {
        val original = component()
        original.onChangeFilter(TypeFilter.Images)
        original.onLoadMedia()
        assertNull(original.launchRequest)
        original.onRequestAccess()
        assertTrue(original.launchRequest is MediaLaunch.Permissions)
        original.launchCallbacks.onLaunchStarted()
        val restored = recreate()
        assertEquals(TypeFilter.Images, restored.filter)
        restored.launchCallbacks.onPermissionsResult()
        assertNull(restored.launchRequest)
        restored.onTakePhoto()
        assertEquals(MediaLaunch.Camera, restored.launchRequest)
    }

    @Test
    fun legacyWritePermissionIsRequestedBeforeCameraAndRestoredOnce() =
        runBlocking(Dispatchers.Main) {
            sdk = 28
            val original = component()
            assertFalse(original.isRefreshing)
            original.onTakePhoto()
            assertEquals(
                MediaLaunch.Permissions(listOf(WRITE_EXTERNAL_STORAGE)),
                original.launchRequest
            )
            original.launchCallbacks.onLaunchStarted()
            val restored = recreate()
            grants += WRITE_EXTERNAL_STORAGE
            restored.launchCallbacks.onPermissionsResult()
            assertEquals(MediaLaunch.Camera, restored.launchRequest)
            restored.launchCallbacks.onLaunchStarted()
            restored.launchCallbacks.onPermissionsResult()
            assertNull(restored.launchRequest)
        }

    @Test
    fun restoredCameraConsumesOneResultAndBlocksOtherRequestsUntilReturn() =
        runBlocking(Dispatchers.Main) {
            val original = component()
            original.onTakePhoto()
            assertEquals(MediaLaunch.Camera, original.launchRequest)
            original.launchCallbacks.onLaunchStarted()
            val restored = recreate()
            restored.onRequestAccess()
            restored.onFileRemoveClick(uri)
            assertNull(restored.launchRequest)
            assertTrue(calls.isEmpty())

            val image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            restored.launchCallbacks.onCameraResult(image)
            restored.launchCallbacks.onCameraResult(image)
            assertEquals(listOf(image), writes)
            assertEquals(listOf(R.string.media_store_save_photo_completed), messages)
            restored.onTakePhoto()
            assertEquals(MediaLaunch.Camera, restored.launchRequest)
        }

    @Test
    fun cancelledCameraAndFailedLaunchReleaseTheNextRequest() = runBlocking(Dispatchers.Main) {
        val original = component()
        original.onTakePhoto()
        original.launchCallbacks.onLaunchStarted()
        val restored = recreate()
        restored.launchCallbacks.onCameraResult(null)
        restored.onTakePhoto()
        assertEquals(MediaLaunch.Camera, restored.launchRequest)
        restored.launchCallbacks.onLaunchStarted()
        restored.launchCallbacks.onLaunchFailed()
        restored.onRequestAccess()
        assertTrue(restored.launchRequest is MediaLaunch.Permissions)
        assertTrue(writes.isEmpty())
        assertEquals(listOf(R.string.media_store_launch_failed), messages)
    }

    @Test
    fun settingsFailurePreservesPendingResultAndAllowsLaterRequests() =
        runBlocking(Dispatchers.Main) {
            val screen = component()
            val callbacks = screen.launchCallbacks
            screen.onChangeFilter(TypeFilter.Audio)
            screen.onRequestAccess()
            callbacks.onLaunchStarted()
            launchSystemActivity(callbacks::onSettingsLaunchFailed) { throw ActivityNotFoundException() }
            launchSystemActivity(callbacks::onSettingsLaunchFailed) { throw SecurityException() }
            assertEquals(List(2) { R.string.media_store_settings_failed }, messages)
            assertEquals(TypeFilter.Audio, screen.filter)
            screen.onTakePhoto()
            assertNull(screen.launchRequest)
            callbacks.onPermissionsResult()
            screen.onTakePhoto()
            assertEquals(MediaLaunch.Camera, screen.launchRequest)
        }

    @Test
    fun failedDeleteLaunchReleasesRequestAndIgnoresLateApproval() = runBlocking(Dispatchers.Main) {
        val screen = component()
        screen.onFileRemoveClick(uri)
        assertTrue(screen.launchRequest is MediaLaunch.ConfirmDelete)
        screen.launchCallbacks.onLaunchStarted()
        launchSystemActivity(screen.launchCallbacks::onLaunchFailed) { throw SecurityException() }
        screen.launchCallbacks.onDeleteResult(true)
        assertEquals(listOf(uri to true), calls)
        assertEquals(listOf(R.string.media_store_launch_failed), messages)
        screen.onRequestAccess()
        assertTrue(screen.launchRequest is MediaLaunch.Permissions)
    }

    @Test
    fun unlaunchedRequestIsDiscardedWhenSavingState() = runBlocking(Dispatchers.Main) {
        val original = component()
        original.onTakePhoto()
        val restored = recreate()
        assertNull(restored.launchRequest)
        restored.onRequestAccess()
        assertTrue(restored.launchRequest is MediaLaunch.Permissions)
    }

    @Test
    fun restoredLegacyDeleteUsesOriginalUriOnceAfterWriteGrant() = runBlocking(Dispatchers.Main) {
        sdk = 28
        val original = component()
        original.onFileRemoveClick(uri)
        assertEquals(
            MediaLaunch.Permissions(listOf(WRITE_EXTERNAL_STORAGE)),
            original.launchRequest
        )
        original.launchCallbacks.onLaunchStarted()
        val restored = recreate()
        assertNull(restored.launchRequest)
        assertTrue(calls.isEmpty())
        grants += WRITE_EXTERNAL_STORAGE
        restored.launchCallbacks.onPermissionsResult()
        restored.launchCallbacks.onPermissionsResult()
        assertEquals(listOf(uri to true), calls)
        assertEquals(listOf(R.string.media_store_file_remove_completed), messages)
    }

    @Test
    fun deniedLegacyDeleteCannotRunAfterALaterGrant() = runBlocking(Dispatchers.Main) {
        sdk = 28
        val original = component()
        original.onFileRemoveClick(uri)
        original.launchCallbacks.onLaunchStarted()
        val restored = recreate()
        restored.launchCallbacks.onPermissionsResult()
        grants += WRITE_EXTERNAL_STORAGE
        restored.launchCallbacks.onPermissionsResult()
        assertTrue(calls.isEmpty())
        assertEquals(listOf(R.string.media_store_permission_denied_title), messages)
        restored.onTakePhoto()
        assertEquals(MediaLaunch.Camera, restored.launchRequest)
    }

    @Test
    fun reselectionAfterRecreationUsesCurrentGrantsAndKeepsFilter() =
        runBlocking(Dispatchers.Main) {
            grants += READ_MEDIA_VISUAL_USER_SELECTED
            val original = component()
            original.onChangeFilter(TypeFilter.Images)
            assertTrue(original.access.canReselect)
            original.onRequestAccess()
            assertEquals(
                MediaLaunch.Permissions(listOf(READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED)),
                original.launchRequest
            )
            original.launchCallbacks.onLaunchStarted()
            val restored = recreate()
            assertNull(restored.launchRequest)
            grants += READ_MEDIA_IMAGES
            restored.launchCallbacks.onPermissionsResult()
            assertEquals(TypeFilter.Images, restored.filter)
            assertEquals(Level.Full, restored.access.level)
            restored.onRequestAccess()
            assertNull(restored.launchRequest)
            restored.onChangeFilter(TypeFilter.Audio)
            assertEquals(Level.None, restored.access.level)
        }

    @Test
    fun changingFilterCancelsOldQueryAndFailureEndsRefresh() = runBlocking(Dispatchers.Main) {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        load = { filter ->
            if (filter == TypeFilter.All) {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
            throw IOException()
        }
        val screen = component()

        withTimeout(5000) {
            started.await()
            screen.onChangeFilter(TypeFilter.Images)
            cancelled.await()
            while (screen.isRefreshing) delay(5)
        }
        assertEquals(listOf(R.string.media_store_load_failed), messages)
        assertNull(screen.launchRequest)
    }

    @Test
    fun refreshKeepsTheSelectedUriButRejectsTheSameIdInAnotherCollection() =
        runBlocking(Dispatchers.Main) {
            val images = "content://media/external/images/media".toUri()
            val audio = "content://media/external/audio/media".toUri()
            val file = MediaFile(42, images, "image.jpg", "image", 1, 0)
            details = DetailedMediaFile(
                uri = uri,
                name = file.name,
                title = null,
                path = null,
                mimeType = "image/jpeg",
                sizeBytes = file.sizeBytes,
                dateAdded = file.date,
                dateTaken = null,
                description = null,
                height = null,
                width = null,
                duration = null
            )
            load = { listOf(file) }
            val screen = component()
            screen.awaitRefresh()
            screen.onFileClick(uri)
            screen.onLoadMedia()
            screen.awaitRefresh()
            assertEquals(uri, screen.selectedMediaFile?.uri)

            load = { listOf(MediaFile(42, audio, "song.mp3", "audio", null, null)) }
            screen.onLoadMedia()
            screen.awaitRefresh()
            assertNull(screen.selectedMediaFile)
            assertEquals(
                "content://media/external/audio/media/42",
                screen.mediaFiles.single().uri.toString()
            )
        }

    @Test
    fun resumeAfterRevocationDropsUnavailableMediaWithoutPrompt() = runBlocking(Dispatchers.Main) {
        grants += READ_MEDIA_IMAGES
        val images = "content://media/external/images/media".toUri()
        load = { listOf(MediaFile(42, images, "granted.jpg", "image", 1, 0)) }
        val screen = component()
        screen.awaitRefresh()
        assertEquals(uri, screen.mediaFiles.single().uri)
        lifecycle.pause()
        grants.clear()
        load = { emptyList() }
        lifecycle.resume()
        screen.awaitRefresh()
        assertTrue(screen.mediaFiles.isEmpty())
        assertTrue(screen.access.permissions.isNotEmpty())
        assertNull(screen.launchRequest)
    }
}
