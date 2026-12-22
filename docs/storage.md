# Android storage and permissions

[Back to the sample](../README.md)

## Choosing an access method

| Task | API | Permissions | Access lifetime |
|---|---|---|---|
| Save a session log | [App-specific storage](https://developer.android.com/training/data-storage/app-specific) via `filesDir` or `getExternalFilesDir(null)` | None | While the app data exists and the volume is available. Uninstalling the app removes these directories. |
| Choose one or more documents | [Storage Access Framework (SAF)](https://developer.android.com/training/data-storage/shared/documents-files) via `OpenDocument` or `OpenMultipleDocuments` | Android grants access to the selected URIs. The provider determines which write operations are available. | Temporary, until the device restarts at the latest. Access can end sooner if the document is deleted. |
| Read a selected photo or video | [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker) via `PickVisualMedia` | Read access to the selected URI. No library permission required. | Usually until the app stops or the device restarts. SAF rules apply when AndroidX falls back to the system document picker. |
| Save a camera preview or read or delete an item the app created | `TakePicturePreview` and [MediaStore](https://developer.android.com/training/data-storage/shared/media) | API 29+ requires no storage permissions. On API 24–28, writing and deleting require `WRITE_EXTERNAL_STORAGE` and listing requires `READ_EXTERNAL_STORAGE`. | Published files remain in shared storage after uninstall. A fresh installation may need permission to access the previous installation's files. |
| List media created by other apps | `ContentResolver.query` on MediaStore collections | API 24–32 requires `READ_EXTERNAL_STORAGE`. On API 33+, the filter determines which of `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, and `READ_MEDIA_AUDIO` to request. | While the permission is valid and the file exists. The app refreshes the list when you return to the screen. |
| Show only the photos and videos the user allows on API 34+ | [Selected Photos Access](https://developer.android.com/about/versions/14/changes/partial-photo-video-access) | Request `READ_MEDIA_VISUAL_USER_SELECTED` alongside the relevant photo or video permissions. Request audio access separately. | Users can change the selection or revoke access. Check current permissions each time the screen resumes. |
| Delete media created by another app | [MediaStore deletion](https://developer.android.com/training/data-storage/shared/media#remove-item) | API 24–28 requires write access. API 29 may throw `RecoverableSecurityException`. On API 30+, use `createDeleteRequest`. | Approval applies to the specific request. On API 29 the app retries once. On API 30+ the system performs the deletion. |

The sample does not call `takePersistableUriPermission` or save selected URIs for the next launch. Use `ContentResolver` to work with `content://` URIs. The **Path** field on the Media Store details screen is for reference only.

## Try the three examples

Start with a fresh emulator and no storage permissions. Put copies of two images and a text file in Downloads. **Renaming and deleting files changes the originals.** To test the system confirmation dialog for deletion, take photos with another app, such as the system camera.

### 1. Compare app-specific directories

1. Open **App Storage → Internal → Save log**. Tap the new file to read it. Press **Back** once to return to the list and again to return home.
2. Select **External** and save another log. Switch directories to compare the lists. Both directories belong to the app and may reside on the same physical device.
3. Open the ⋮ menu next to a log or long-press its name, then choose **Remove**. If the volume is unavailable, tap **Retry** or switch to **Internal**.

[FileAppStorageGateway](../app/src/main/java/com/sample/scoped_storage/modules/app_storage/data/FileAppStorageGateway.kt) checks available space, saves a snapshot of the current log in `logs/`, and adds a numeric suffix if the name is taken.

### 2. Compare document and photo selection

1. Open **File Picker**, set **Document type → All**, and tap **Choose a document**. Select the test text file to see its metadata. The provider's [DocumentsContract flags](https://developer.android.com/reference/android/provider/DocumentsContract.Document) determine whether **Rename file** and **Delete file** are available.
2. Tap **Choose multiple documents** and select two files. Use **Previous** and **Next** to switch between them. Cancelling a new selection keeps the current list.
3. Tap **Choose a photo or video (read only)** and select a photo. Its details have no rename or delete actions. The document filter does not affect this picker.

[FilePickerUi](../app/src/main/java/com/sample/scoped_storage/modules/file_picker/ui/FilePickerUi.kt) uses three separate contracts. If Photo Picker is unavailable, AndroidX can open the system document picker. The app still treats the selected media URI as read-only. Tap **Choose again** if a file becomes unavailable. Missing file sizes appear as **Unknown**.

### 3. Explore media permissions

1. Open **Media Store → Images**. On API 29+, tap **Save photo preview** before granting access to other apps' photos. Take a picture and confirm it in the external camera app. A JPEG thumbnail appears in the list. This requires a camera app that can return a preview.
2. Tap **Grant access**. On API 34+, allow access to one photo created by another app. Try **Change selection**, then open **Settings**, revoke access, and return. The **Refresh** button in the top bar reloads the list without opening a permission dialog.
3. Compare **Images**, **Video**, **Audio**, and **All**. For example, with only audio permission, **All** shows accessible audio files and the app's own media. Tap a file to see its metadata and press **Back** to return to the list.
4. Open the ⋮ menu for a test photo created by another app or long-press it, then select **Remove**. Cancel the system prompt, check that the photo remains, then repeat and confirm. On API 24–28, deletion may be immediate if the app has write permission.

[MediaAccess](../app/src/main/java/com/sample/scoped_storage/modules/media_store/domain/MediaAccess.kt) calculates access for the current filter. [MediaStoreGatewayImpl](../app/src/main/java/com/sample/scoped_storage/modules/media_store/data/MediaStoreGatewayImpl.kt) publishes JPEGs using `IS_PENDING` on API 29+ and checks operation results. The screen displays metadata, images, and video frames. The sample omits full-resolution capture, playback, and pagination for large libraries.
