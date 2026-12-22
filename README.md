# Android Scoped Storage Sample

**Does an app need your whole photo library to set a profile picture?** No. Android’s Photo Picker can share just the photo you choose.

This Kotlin and Jetpack Compose sample helps you choose the right Android storage API. Try saving a file in the app’s own folder, opening a document, or browsing a gallery. You’ll see when Android asks for permission and what the app can still do if you say no.

![Media Store, the Scoped Storage home screen in dark mode, and File Picker](docs/images/scoped-storage.png)

## Where should I start?

| What you want to do | Where to try it | Explore the code |
| --- | --- | --- |
| Save a log without asking for permission | **App Storage** → **Save log** | [App-specific files](app/src/main/java/com/sample/scoped_storage/modules/app_storage/data/FileAppStorageGateway.kt) |
| Open one or more documents | **File Picker** → **Documents** | [Document access](app/src/main/java/com/sample/scoped_storage/modules/file_picker/data/FilePickerGatewayImpl.kt) |
| Pick a profile picture | **File Picker** → **Photos and videos** | [Photo Picker](app/src/main/java/com/sample/scoped_storage/modules/file_picker/ui/FilePickerUi.kt) |
| Browse photos, videos, and audio | **Media Store** → **Grant access** | [Media permissions](app/src/main/java/com/sample/scoped_storage/modules/media_store/domain/MediaAccess.kt) |

## Build and run

1. Open the project in Android Studio with JDK 17 or 21.
2. Install **Android SDK Platform 37.1** in SDK Manager and sync Gradle.
3. Select **app** and click **Run** on a device running Android 7.0 or newer.

## Try it with one photo

1. Before granting library access, open **File Picker** → **Choose a photo or video (read only)**. Pick a photo you took with another app and look at its preview.
2. Go back and open **Media Store → Images**. The same photo may be missing here. You gave the app access to one photo, and browsing the library requires a separate permission.
3. Tap **Grant access**. On Android 14 or newer, try allowing just that photo. Then tap **Change selection** to add another and watch the list update.

**Use copies when testing rename or delete.** These actions change the original files.

[Storage and permissions guide](docs/storage.md) · [Build and test guide](docs/testing.md)

## License

Copyright © 2022–2026 Denis Miller. Licensed under the [MIT License](LICENSE).
