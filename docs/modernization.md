# Modernization history

[Back to the sample](../README.md) · [Build and test guide](testing.md) · [Compatibility results](#compatibility-results)

The migration kept the three storage examples in one app module. It updated the Android toolchain, moved the UI to Compose Material 3, and added regression tests for permissions, provider failures, and system dialogs.

## Final local verification

The last local run used compile SDK 37.1, target SDK 37, and minimum SDK 24. Earlier sections of the migration used different SDK and library versions.

| Check | Result |
| --- | --- |
| JVM tests | 21 passed |
| Android tests on API 24 | 38 passed with legacy read and write permissions granted |
| Android tests on API 37 | 55 passed without media permissions |
| Process restoration on API 37 | The Audio filter survived process death during camera and permission requests. The permission dialog survived rotation. Cancelling deletion preserved the image and approving a second request removed it. |
| Android Lint | 0 errors and 0 warnings |
| detekt | 0 findings across app and test sources, with no baseline |

The final cleanup resolved 68 detekt findings. The [storage helpers](../app/src/main/java/com/sample/scoped_storage/core/utils/StorageOperations.kt) handle expected provider failures and preserve cancellation. [Regression tests](../app/src/test/java/com/sample/scoped_storage/core/utils/StorageOperationsTest.kt) cover late results and rollback failures.

The [system activity launcher](../app/src/main/java/com/sample/scoped_storage/core/ui/SystemActivity.kt) handles missing activities and blocked launches. Picker failures leave the selection intact. Settings failures leave pending operations intact. The [dialog recovery checks](testing.md#restore-permission-and-deletion-dialogs) run outside the app so they can verify process death and restoration.

The [Android CI workflow](../.github/workflows/android.yml) checks a clean checkout on GitHub. Its first run with these changes remains unconfirmed.

### Dependency management

The [settings](../settings.gradle.kts), [root build](../build.gradle.kts), and [app build](../app/build.gradle.kts) use Kotlin DSL. The [version catalog](../gradle/libs.versions.toml) centralizes plugin and library versions. The migration preserved the resolved dependencies for debug, release, JVM tests, Android tests, and detekt at both target SDKs. Kotlin DSL changed three transitive dependencies on Gradle's build classpath. See the [update guide](testing.md#update-dependencies) and [target SDK comparison](testing.md#compare-target-sdks-on-android-17).

### MediaStore list performance

The app keeps one list of metadata. Each row stores a numeric ID and shares its collection URI with other rows. Compose builds the item URI and formats the date and size when it needs the row. The [list formatter](../app/src/main/java/com/sample/scoped_storage/modules/media_store/ui/MediaListFormatter.kt) follows the current locale and time zone.

The [5,000-row test](testing.md#profile-a-large-media-list) ran on an ARM64 API 37 emulator in debug mode. Each figure is the median of five runs after two warm-ups. The measurements cover reading the cursor and preparing metadata for the first 20 items. They exclude rendering and thumbnail decoding.

| In-memory provider | Time | Managed bytes allocated per run |
| --- | ---: | ---: |
| Original list with eager formatting | 442.3 ms | 31.05 MiB |
| Format on demand | 35.1 ms | 2.25 MiB |
| Format and build item URIs on demand | 24.7 ms | 0.70 MiB |

A separate run with 5,000 temporary metadata entries in the system MediaStore took 76.3 ms and allocated 1.00 MiB in the app process. The test removed all 5,000 entries. The sample keeps one query for this workload. Memory use still grows with the number of accessible files, so larger libraries warrant a separate measurement before introducing paging.

## Baseline audit

The audit on December 21, 2026 covered a single Gradle module, `:app`. Each of its three sections (App Storage, Media Store, and File Picker) has a Decompose component, a Compose UI, and a data access layer. The migration retained this structure, Koin, and `minSdk 24`. Supporting older Android versions makes it possible to compare storage models.

| Component | Commit `60c7d0b` from December 29, 2022 | Working tree at the time of the audit |
|---|---|---|
| Gradle / Android Gradle Plugin | 7.6 / 7.3.1 | 9.4.1 / 9.2.0 |
| Kotlin | Android plugin 1.7.20 | Built-in AGP support, Compose and Serialization plugins 2.4.10 |
| Java source / target | 8 | 17 |
| min / compile / target SDK | 24 / 33 / 33 | 24 / 36 / 36 |
| Compose | 1.4.0-alpha03, Accompanist Pager | BOM 2026.06.01, Foundation Pager |
| Decompose / Koin / Coil | 0.5.0 / 3.2.1 / 2.2.2 | 3.5.0 / 4.2.2 / 3.5.0 |

The working tree already included `PickVisualMedia`, `READ_MEDIA_VISUAL_USER_SELECTED`, a separate audio permission, `createDeleteRequest` for API 30+, and navigation stack serialization. These changes were local. Each flow still needed verification.

### Baseline checks

The Gradle tasks ran on JDK 21 against the working tree. The historical commit was not built separately.

| Check | Result |
|---|---|
| `:app:assembleDebug`, `:app:assembleRelease` | Both passed. The release APK was unsigned. |
| `:app:testDebugUnitTest` | The single template addition test passed. |
| `:app:assembleDebugAndroidTest` | The APK built. The only test checked the package name and had not run on a device. |
| `:app:lintDebug` | 0 errors and 35 warnings after rerunning without reusing task outputs. |

Of the 35 warnings, 25 concerned mixing Material 2 and Material 3. The screens used Material 2. Running `dependencyInsight` on `debugRuntimeClasspath` traced Material 3 to `ui-tooling`. The other 10 warnings concerned SDK, Gradle, and library versions. The UI migration was planned separately.

## Implementation sequence

The following sections record the original goals and verification steps. Version numbers and test counts describe the project at each milestone.

### 1. Establish a reproducible build · P0

- [x] Include the source files, tests, [launcher icon](../app/src/main/res/drawable/ic_launcher_foreground.xml), [backup rules](../app/src/main/res/xml/backup_rules.xml), and [data extraction rules](../app/src/main/res/xml/data_extraction_rules.xml) referenced by the adaptive icons and [manifest](../app/src/main/AndroidManifest.xml).
- [x] Ignore Kotlin caches and local signing files. Document the JDK, Android SDK, and Wrapper commands in the [testing guide](testing.md). Pin the Gradle distribution checksum and configure [Android CI](../.github/workflows/android.yml) for clean checkouts.
- [x] Add Compose [navigation tests](../app/src/androidTest/java/com/sample/scoped_storage/StorageNavigationTest.kt) for all three sections and back navigation. Keep the package name check as an installation smoke test.
- [x] Add `kotlinx-coroutines-test` for JVM file operations and component lifecycle tests. Remove the template arithmetic test.

**Acceptance criteria** — A clean checkout with the Android SDK installed passes the commands below, and the navigation test runs on an emulator.

```sh
./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest detekt
./gradlew :app:connectedDebugAndroidTest
```

### 2. Handle media permissions and returns from system dialogs · P0

- [x] [MediaAccess](../app/src/main/java/com/sample/scoped_storage/modules/media_store/domain/MediaAccess.kt) calculates access from the SDK level, active filter, and current grants. **All** keeps permitted media types visible even when the user denies access to other types.
- [x] The [Media Store screen](../app/src/main/java/com/sample/scoped_storage/modules/media_store/ui/MediaStoreUi.kt) separates refreshing the list, requesting access, and changing the selection. It refreshes on return from settings. On API 29+, the app can access its own media without library read permission. See the [Android guidance on partial access](https://developer.android.com/about/versions/14/changes/partial-photo-video-access).
- [x] Compose launches the system contracts. The [screen component](../app/src/main/java/com/sample/scoped_storage/modules/media_store/ui/RealMediaStoreComponent.kt) uses StateKeeper to retain the filter, pending result type, and URI to delete. The migration removed ActivityProvider and mutable callbacks from MainActivity.

**Verification** — Run the [JVM permission matrix tests](../app/src/test/java/com/sample/scoped_storage/modules/media_store/MediaAccessTest.kt) and [Android component restoration tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/media_store/MediaStoreComponentTest.kt). Manually check audio-only access on API 33. On API 34+, select two photos and change access in settings. Rotate during a request and verify that the app handles the result exactly once.

### 3. Check the result of every MediaStore operation · P0

- [x] [MediaStoreGatewayImpl](../app/src/main/java/com/sample/scoped_storage/modules/media_store/data/MediaStoreGatewayImpl.kt) checks URI creation, JPEG writing, and publication via `IS_PENDING` on API 29+. If cleanup of an incomplete entry fails, the app retains both the original error and the cleanup error. The button label makes clear that the app saves a preview.
- [x] Direct deletion checks the affected row count. After approval on API 29, the app retries once on the IO dispatcher. On API 30+, it refreshes the list after a successful `createDeleteRequest`. It distinguishes cancellation, a missing file, denied access, and operation failure. See the [MediaStore deletion contracts](https://developer.android.com/training/data-storage/shared/media#remove-item).
- [x] The list uses `DATE_ADDED DESC, _ID DESC` ordering. **All** includes images, videos, and audio with valid URIs. Changing the filter cancels the previous load. UI updates run on the main thread.

**Verification** — The [MediaStore Android tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/media_store/MediaStoreGatewayTest.kt) cover writing, reading, and deleting an app-owned file, provider failures, rollback, and ordering. For a file created by another app, test both cancellation and approval.

### 4. Distinguish documents, Photo Picker results, and MediaStore URIs · P0

- [x] [FilePickerGatewayImpl](../app/src/main/java/com/sample/scoped_storage/modules/file_picker/data/FilePickerGatewayImpl.kt) returns the URI from `renameDocument` and the result of `deleteDocument`. The [component](../app/src/main/java/com/sample/scoped_storage/modules/file_picker/ui/RealFilePickerComponent.kt) replaces the renamed document at its original position and reloads metadata even if the URI stays the same. See [DocumentsContract](https://developer.android.com/reference/android/provider/DocumentsContract).
- [x] Separate provider flags control renaming and deletion. Cancelling a selection preserves the list. If one document becomes unavailable, the others remain accessible and the app offers a retry.
- [x] [FilePickerUi](../app/src/main/java/com/sample/scoped_storage/modules/file_picker/ui/FilePickerUi.kt) launches `PickVisualMedia` with a fallback to the system document picker. Both paths treat the selected media as read-only and use `OpenableColumns` and `ContentResolver.getType()`. See [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker).
- [x] Document, selected media, and [MediaStore](../app/src/main/java/com/sample/scoped_storage/modules/media_store/data/MediaStoreGatewayImpl.kt) queries handle empty cursors, missing columns, and SQL NULL. File size is stored in bytes as `Long?`. The [UI formats the value](../app/src/main/java/com/sample/scoped_storage/core/ui/FileSize.kt).

**Verification** — The [component tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/file_picker/FilePickerComponentTest.kt) cover rename outcomes, deletion refusal, and revoked access. The [provider tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/file_picker/FilePickerGatewayTest.kt) and [MediaStore tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/media_store/MediaStoreGatewayTest.kt) check query projections, flags, empty cursors, unknown sizes, and videos larger than 2 GiB.

### 5. Handle App Storage failures · P1

- [x] [FileAppStorageGateway](../app/src/main/java/com/sample/scoped_storage/modules/app_storage/data/FileAppStorageGateway.kt) performs file operations and space checks on the IO dispatcher. The [dependency injection setup](../app/src/main/java/com/sample/scoped_storage/modules/app_storage/DI.kt) provides separate gateways for `filesDir` and `getExternalFilesDir(null)`. Each operation resolves its directory again. If it is unavailable, the screen offers a retry or a change of location.
- [x] New logs go in `logs/`. A numeric suffix prevents name collisions. Legacy logs with names such as `log 21.12.2026 10:00:00.txt` remain accessible in their original directory. The screen excludes unrelated files from listing, opening, and deletion.
- [x] The [component](../app/src/main/java/com/sample/scoped_storage/modules/app_storage/ui/RealAppStorageComponent.kt) loads the file list and available space together, cancels outdated requests, and applies changes to the storage location selected at the time of the tap. A read failure closes the viewer. The app confirms writes and deletions only after they succeed.

**Verification** — The [JVM tests](../app/src/test/java/com/sample/scoped_storage/modules/app_storage/FileAppStorageGatewayTest.kt) cover concurrent saves, unavailable volumes, insufficient space, and isolation of logs from other files. The [Android tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/app_storage/AppStorageComponentTest.kt) cover both app directories, rapid switching, late responses, and recovery from errors.

### 6. Update the SDK and prepare the sample for teaching · P1

- [x] Raised `compileSdk` and `targetSdk` to 37 in separate changes, keeping `minSdk 24`. Ran the debug build, JVM tests, and Lint after each change.
- [x] Updated the [Gradle Wrapper](../gradle/wrapper/gradle-wrapper.properties) to 9.6.1, AGP to 9.5.3, AndroidX Core to 1.20.0, Activity to 1.13.1, Serialization to 1.13.0, and Coil to 3.6.0. The app and Android tests shared Compose BOM 2026.09.00. Gradle reported that Compose BOM 2026.12.00 and Coil 3.7.0 required `compileSdk 37.1`, so the project kept the versions verified with the installed SDK 37.0.
- [x] Added an access table and three exercises, now in the [storage guide](storage.md). Updated action labels, selection semantics, scrolling, and button wrapping. The [Compose tests](../app/src/androidTest/java/com/sample/scoped_storage/StorageNavigationTest.kt) check the three File Picker actions, navigation buttons, and returning from log and photo details.
- [x] Compare the original target 36 APK with the target 37 APK on Android 17. Repeat with the same code at both targets to isolate the target SDK change.
- [x] Run the remaining emulator scenarios and check TalkBack speech output. See [compatibility results](#compatibility-results).

When reviewing [changes for apps targeting API 37](https://developer.android.com/about/versions/17/behavior-changes-17), check that the app launches system confirmation through `IntentSender` while the Activity is visible. Test window resizing as well. For [changes affecting all apps](https://developer.android.com/about/versions/17/behavior-changes-all), review memory limits with a large library and the guidance on URI grants. The current `TakePicturePreview` contract does not pass an output URI to the camera.

**Acceptance criteria** — Builds and tests pass with the new target. Each section has a reproducible example and documented limitations. The Material 3 migration, splitting the project into Gradle modules, and changing dependency injection were outside this stage.

## Acceptance matrix

| API | Required scenario |
|---|---|
| 24 and 28 | Check the minimum supported version, both app directories, and granting and denying legacy shared storage permissions. |
| 29 | Publish an app-owned item via `IS_PENDING`. Request approval and retry an operation after `RecoverableSecurityException`. |
| 30 and 32 | Confirm and cancel system deletion of a file created by another app. Read with `READ_EXTERNAL_STORAGE`. |
| 33 | Test different combinations of photo, video, and audio permissions, including the **All** filter. |
| 34 and 35 | Test partial access, reselection, revocation in settings, and returning to the screen. |
| 36 and 37 | Exercise all three sections, rotation during a system dialog, process restoration, and back navigation. |

Run JVM tests, Lint, and a build for each change. Start emulator checks on API 29 and 34. Before completing the migration, run the full matrix with test data. Use files created by a second test app to exercise access to media owned by other apps. Record the device API, target SDK, and initial permissions for each run.

### Stage 6 results

The build used JDK 21, `compileSdk 37.0`, `targetSdk 37`, and `minSdk 24`. The debug, release, and debugAndroidTest builds succeeded. All 14 JVM tests passed. Debug Lint reported 0 errors and 29 warnings without global suppression. Of these, 25 concerned Material 2 and the transitive Material 3 dependency from `ui-tooling`. The other four concerned Gradle, Compose BOM, and Coil versions.

The first run used separate ARM64 emulators with no media library permissions granted to the app. API 25 and 28 each passed 24 Android tests. API 29, 30, 33, 34, and 35 each passed 39. The difference comes from `@SdkSuppress` on provider and app-owned photo tests. API 28 and 34 used a 200% font scale. Additional checks on API 34 covered text wrapping and system insets in File Picker and Media Store, including Media Store after rotation.

System dialog checks used temporary emulators, two JPEGs created by a separate test app, and copies of the sample icons in Pictures. The table records observed system behavior. Component tests with simulated responses are tracked separately.

| API | System scenarios with target 37 |
|---|---|
| 28 | Denied access to shared files, repeated the request, and granted access. |
| 29 | Granted read access, cancelled deletion of another app's photo, repeated the request, approved it, and checked the list. |
| 30 | Granted read access, tested cancellation and approval of the system deletion request, and checked the remaining file. |
| 33 | Granted image access only. **All** showed both photos and a partial access warning. **Audio** offered a separate access request. |
| 34 | Granted partial access, reopened the picker, and revoked `READ_MEDIA_VISUAL_USER_SELECTED` via ADB with settings open. On return, the other app's photos disappeared and **Grant access** became available again. |
| 35 | Selected one photo and added a second via **Change selection**. After revoking permission via ADB with settings open and returning to the app, both photos disappeared. |

After adjusting spacing and strengthening the test photo cleanup check, all 39 tests passed again on both API 29 and 34. On API 29, stale MediaStore rows sometimes appeared after a quick emulator shutdown. A separate check using a normal reboot found identical MediaStore entries and files in Pictures before creating the test photo, after deleting it, and after rebooting.

System images for API 24, 32, 36, and 37 were unavailable during stage 6. API 25 provided an additional Android 7 check. The [compatibility run](#compatibility-results) later covered the missing versions.

### UI update after stage 6

The screens and dialogs now use Compose Material 3. The [app theme](../app/src/main/java/com/sample/scoped_storage/core/ui/theme/Theme.kt) follows the system light or dark setting. The [UI tests](../app/src/androidTest/java/com/sample/scoped_storage/StorageNavigationTest.kt) also check directory selection and filter retention when the list refreshes.

The debug, release, and debugAndroidTest builds passed, along with 14 JVM tests and 26 Android tests on API 25. On API 34, all 41 tests passed in both runs, one with the light theme at 200% font scale and one with the dark theme at 100%. Debug Lint reported 0 errors and 4 dependency version warnings.

### Test modernization · P1

All 17 JVM tests passed. The file tests use `runTest` with real temporary directories. The [lifecycle tests](../app/src/test/java/com/sample/scoped_storage/core/utils/ComponentCoroutineScopeTest.kt) use a test dispatcher and virtual time to verify cancellation. The permission matrix covers SDK inputs from 24 through 37.

All 32 applicable Android tests passed on API 28 and all 47 passed on API 34. The Media Store tests restore serialized state before simulating camera, permission, and deletion callbacks. They check cancellation, duplicate results, and the original URI for a pending deletion.

The [process restoration test](testing.md#test-recovery-after-process-death) passed twice on an API 34 Google APIs emulator. Android killed the background app while the camera was open. Cancelling the camera restored the selected filter in a new process. Dismissing the audio permission dialog allowed a second camera launch. Process death during permission and deletion dialogs was covered by simulated component callbacks only.

### Compatibility results

The four additional ARM64 Google APIs phone emulators started without storage or media grants. The table records target 37 results. Earlier runs above cover the other rows in the [acceptance matrix](#acceptance-matrix).

| API | Android | Instrumentation | System behavior |
|---|---|---|---|
| 24 | 7.0 | 32/32 | Both app directories worked. After denying the storage request, granting the next request enabled read and write access. |
| 32 | 12L | 47/47 | With read access, the sample listed two photos from a separate test app. Cancelling deletion kept both. Approval removed only the selected photo from MediaStore and the list. |
| 36 | 16 | 47/47 | All three sections and back navigation passed. The camera return and rotation checks passed. |
| 37 | 17 | 47/47 | The same navigation, camera return, and rotation checks passed at both targets. |

**Android 17 comparison** — The original target 36 APK passed its 36 tests. To separate the SDK change from the UI and test changes, the current sources were also tested with compile SDK 37 and each target. Both passed the same 47 tests. The [host test](testing.md#compare-target-sdks-on-android-17) verified a new process ID and the restored Audio filter after cancelling the camera. The system permission dialog stayed open through landscape and portrait rotation. After dismissal the camera opened again.

**Accessibility** — On the API 35 emulator, TalkBack 15.0 displayed its speech output for **Back**, **Refresh**, the selected and unselected filters, the directory selector, and the filename. It announced **Show file actions** on the menu button and included the same action in the double-tap-and-hold hint on the file row. The [navigation tests](../app/src/androidTest/java/com/sample/scoped_storage/StorageNavigationTest.kt) now check both the long-click label and the separate menu button for logs and photos. This check used TalkBack's text output with emulator audio disabled.

### Technical cleanup

- Removed empty Koin modules, duplicate file models in App Storage, and unused toast options. The picker and media library now share the filter order and MIME types in [TypeFilter](../app/src/main/java/com/sample/scoped_storage/core/utils/TypeFilter.kt).
- Checked Kotlin declarations, resource references, and direct dependencies. All 121 resource names have references. The Compose previews use the tooling dependencies, and the video thumbnails use Coil's video decoder.
- Updated the [Gradle Wrapper](../gradle/wrapper/gradle-wrapper.properties) to 9.9.4 and checked the distribution and Wrapper JAR hashes against the [published checksums](https://gradle.org/release-checksums/). Updated Compose BOM to 2026.12.00 and Coil to 3.7.0 with compile SDK 37.1 in the app and CI. Migrated the file row to the current Material 3 `ListItem` overload.
- Debug Lint reported zero errors and zero warnings without additional suppressions. The previous four warnings covered Gradle, Coil, and two references to the same Compose BOM.

After the cleanup, all 17 JVM tests passed. The target 37 app passed 32 Android tests on API 24 with legacy read and write permissions already granted and 47 on API 37 without media permissions. The API 37 host test also passed process restoration, rotation during the permission dialog, and opening the camera again. The other API results above come from the earlier compatibility runs.
