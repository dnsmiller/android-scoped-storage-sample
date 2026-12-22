package com.sample.scoped_storage.modules.media_store

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import com.sample.scoped_storage.core.utils.TypeFilter
import com.sample.scoped_storage.modules.media_store.domain.MediaAccess.Level
import com.sample.scoped_storage.modules.media_store.domain.mediaAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaAccessTest {
    @Test
    fun legacyReadAndWriteAreIndependent() {
        val access = mediaAccess(28, TypeFilter.All) { it == WRITE_EXTERNAL_STORAGE }
        assertFalse(access.canQuery)
        assertTrue(access.canWrite)
        assertEquals(listOf(READ_EXTERNAL_STORAGE), access.permissions)
        assertFalse(mediaAccess(24, TypeFilter.Images) { false }.canWrite)
    }

    @Test
    fun scopedStorageKeepsOwnMediaAvailableAfterDenial() {
        for (sdk in 29..37) {
            val access = mediaAccess(sdk, TypeFilter.All) { false }
            assertEquals(Level.None, access.level)
            assertTrue(access.canQuery && access.canWrite)
            assertFalse(access.canReselect)
        }
    }

    @Test
    fun readPermissionChangesAtAndroid13AndSelectedAccessAtAndroid14() {
        val visual = listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
        for (sdk in 24..37) {
            val access = mediaAccess(sdk, TypeFilter.All) { it == READ_MEDIA_VISUAL_USER_SELECTED }
            val expected = when {
                sdk < 33 -> listOf(READ_EXTERNAL_STORAGE)
                sdk == 33 -> visual + READ_MEDIA_AUDIO
                else -> visual + READ_MEDIA_AUDIO + READ_MEDIA_VISUAL_USER_SELECTED
            }
            assertEquals("API $sdk", expected, access.permissions)
            assertEquals("API $sdk", sdk >= 34, access.canReselect)
            assertEquals("API $sdk", if (sdk >= 34) Level.Partial else Level.None, access.level)
        }
    }

    @Test
    fun allFilterRequestsOnlyMissingTypesWhenAudioAndImagesAreGranted() {
        val grants = setOf(READ_MEDIA_AUDIO, READ_MEDIA_IMAGES)
        for (sdk in 33..37) {
            val missing = if (sdk == 33) {
                listOf(READ_MEDIA_VIDEO)
            } else {
                listOf(READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
            }
            val access = mediaAccess(sdk, TypeFilter.All, grants::contains)
            assertEquals("API $sdk", missing, access.permissions)
            assertEquals(Level.Partial, access.level)
            assertFalse(access.canReselect)
            val full = mediaAccess(sdk, TypeFilter.All, (grants + READ_MEDIA_VIDEO)::contains)
            assertEquals(Level.Full, full.level)
            assertTrue(full.permissions.isEmpty())
        }
    }

    @Test
    fun previouslyGrantedAudioSurvivesVisualDenial() {
        val grants = setOf(READ_MEDIA_AUDIO)
        val all = mediaAccess(33, TypeFilter.All, grants::contains)
        assertEquals(Level.Partial, all.level)
        assertEquals(listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO), all.permissions)
        assertEquals(Level.Full, mediaAccess(33, TypeFilter.Audio, grants::contains).level)
        assertEquals(Level.None, mediaAccess(33, TypeFilter.Images, grants::contains).level)
    }

    @Test
    fun selectedAccessAllowsReselectionButDoesNotGrantAudio() {
        val grants = setOf(READ_MEDIA_VISUAL_USER_SELECTED)
        val images = mediaAccess(34, TypeFilter.Images, grants::contains)
        assertTrue(images.canReselect)
        assertEquals(Level.Partial, images.level)
        assertEquals(listOf(READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED), images.permissions)
        val audio = mediaAccess(34, TypeFilter.Audio, grants::contains)
        assertFalse(audio.canReselect)
        assertEquals(Level.None, audio.level)
        assertEquals(listOf(READ_MEDIA_AUDIO), audio.permissions)
    }

    @Test
    fun fullVisualAccessDoesNotRequireSelectedGrant() {
        val grants = setOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
        val all = mediaAccess(36, TypeFilter.All, grants::contains)
        assertEquals(listOf(READ_MEDIA_AUDIO), all.permissions)
        assertFalse(all.canReselect)
        val videos = mediaAccess(36, TypeFilter.Videos, grants::contains)
        assertEquals(Level.Full, videos.level)
        assertTrue(videos.permissions.isEmpty())
    }

    @Test
    fun partialVideoAndFullImageAccessAreIndependent() {
        val grants = setOf(READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED)
        assertEquals(Level.Full, mediaAccess(34, TypeFilter.Images, grants::contains).level)
        assertEquals(Level.Partial, mediaAccess(34, TypeFilter.Videos, grants::contains).level)
        assertEquals(Level.None, mediaAccess(33, TypeFilter.Videos, grants::contains).level)
    }
}
