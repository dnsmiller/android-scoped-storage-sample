package com.sample.scoped_storage

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso.pressBack
import androidx.test.filters.SdkSuppress
import com.sample.scoped_storage.core.data.SessionLogs
import com.sample.scoped_storage.modules.app_storage.data.FileAppStorageGateway
import com.sample.scoped_storage.modules.media_store.data.DeleteResult
import com.sample.scoped_storage.modules.media_store.data.MediaStoreGatewayImpl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class StorageNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun storageSelectorExposesCurrentLocation() {
        clickSection(R.string.app_storage_title)
        val internal = compose.onNodeWithText(text(R.string.app_storage_type_internal))
        val external = compose.onNodeWithText(text(R.string.app_storage_type_external))
        internal.assertIsSelected()
        external.performClick().assertIsSelected()
        internal.assertIsNotSelected()
        internal.performClick().assertIsSelected()
    }

    @Test
    fun mediaFiltersAndRefreshKeepSelection() {
        clickSection(R.string.media_store_title)
        val audio = compose.onNodeWithText(text(R.string.filter_audio))
        audio.performClick().assertIsSelected()
        compose.onNodeWithContentDescription(text(R.string.media_store_refresh)).performClick()
        audio.assertIsSelected()
        compose.onNodeWithText(text(R.string.filter_all)).assertIsNotSelected()
    }

    @Test
    fun pickerActionsHaveDistinctAccessibleNames() {
        clickSection(R.string.file_picker_title)
        listOf(
            R.string.file_picker_launch_text,
            R.string.file_picker_launch_multiple_text,
            R.string.file_picker_launch_photo_text
        ).forEach { label ->
            compose.onNodeWithText(text(label)).performScrollTo().assertIsDisplayed()
                .assertHasClickAction()
        }
        toolbarBack()
        compose.onNodeWithText(text(R.string.app_storage_title)).assertExists()
    }

    @Test
    fun toolbarBackClosesLogBeforeLeavingStorage() {
        val context = compose.activity.applicationContext
        val storage = FileAppStorageGateway(context) { context.filesDir }
        val log = runBlocking {
            storage.writeLog(
                SessionLogs("01.01.2026 12:00:00", "Navigation test")
            )
        }
        try {
            clickSection(R.string.app_storage_title)
            openFile(log.name)
            waitForText("Navigation test")
            toolbarBack()
            waitForText(text(R.string.app_storage_save_log_button))
            pressBack()
            compose.onNodeWithText(text(R.string.media_store_title)).assertExists()
        } finally {
            runBlocking { storage.removeFile(log.name) }
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun systemBackClosesMediaBeforeLeavingLibrary() {
        val store = MediaStoreGatewayImpl(compose.activity.contentResolver)
        val name = "navigation-${System.nanoTime()}"
        val photo = runBlocking {
            store.writeImage(
                name,
                Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            )
            store.loadMediaFiles().single { it.name == "$name.jpg" }
        }
        try {
            clickSection(R.string.media_store_title)
            compose.onNodeWithText(text(R.string.filter_all)).assertIsSelected()
            openFile(photo.name)
            waitForText(text(R.string.media_store_file_content_preview))
            pressBack()
            waitForText(photo.name)
            toolbarBack()
            compose.onNodeWithText(text(R.string.file_picker_title)).assertExists()
        } finally {
            runBlocking {
                assertEquals(DeleteResult.Deleted, store.removeMediaFile(photo.uri))
                assertNull(store.openMediaFile(photo.uri))
            }
        }
    }

    private fun text(id: Int) = compose.activity.getString(id)

    private fun clickSection(id: Int) {
        compose.onNodeWithText(text(id)).performScrollTo().performClick()
    }

    private fun toolbarBack() {
        compose.onNodeWithContentDescription(text(R.string.back)).assertIsDisplayed().performClick()
    }

    private fun openFile(name: String) {
        // The list is populated on Dispatchers.IO and may be below the fold at large font sizes.
        val loading = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodes(loading).fetchSemanticsNodes().isEmpty()
        }
        val file = hasText(name)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(file)
        val actions = text(R.string.file_actions)
        compose.onNode(file).assert(SemanticsMatcher("Long press announces '$actions'") {
            it.config.getOrNull(SemanticsActions.OnLongClick)?.label == actions
        })
        compose.onNode(hasAnyAncestor(file) and hasContentDescription(actions))
            .assertHasClickAction()
        compose.onNode(file).assertIsDisplayed().performClick()
    }

    private fun waitForText(value: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
