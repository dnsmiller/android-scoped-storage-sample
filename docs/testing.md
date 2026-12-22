# Build and test the sample

[Back to the sample](../README.md)

Run the commands below from the project root.

## Set up Android Studio

Install JDK 17 or 21, Android SDK Platform **37.1**, Build Tools 36.0.0, and Platform Tools. Configure the SDK path in Android Studio, set `sdk.dir` in `local.properties`, or set `ANDROID_HOME`. The project targets Java 17. The verification runs used JDK 21.

The sample compiles against SDK 37.1, targets API 37, and runs on API 24 and later. If you have 37.0 installed, you can add the new platform alongside it.

```sh
sdkmanager "platforms;android-37.1"
```

## Update dependencies

Edit plugin and library versions in the [Gradle version catalog](../gradle/libs.versions.toml). The [root build](../build.gradle.kts) declares plugin aliases. The [app module](../app/build.gradle.kts) applies the plugins and selects the dependencies for each configuration.

- Update the Compose, Koin, or Coil BOM to change the libraries it manages. The app and Android tests use the same Compose BOM.
- The Kotlin version is shared by the Compose and Serialization compiler plugins and `kotlin-test`. The serialization runtime has its own version.
- Keep Android SDK levels in the app module and the Gradle distribution and checksum in [gradle-wrapper.properties](../gradle/wrapper/gradle-wrapper.properties).

[Dependabot](../.github/dependabot.yml) is configured to check Gradle dependencies and GitHub Actions weekly. Review the affected versions and CI results before merging an update.

## Run the CI checks locally

```sh
./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest detekt
```

## Check Kotlin code with detekt

```sh
./gradlew detekt
```

This checks Kotlin sources under `app/src`, including JVM and Android tests. Open `app/build/reports/detekt/detekt.html` for the results. The [project configuration](../config/detekt/detekt.yml) extends the default rules to accommodate Compose function names and underscores in package names.

The same rules run locally and in CI. Any finding fails the check.

## Install the debug app

Connect one test emulator running API 24 or higher. Run the `:app` module in Android Studio or use these commands from the project root.

```sh
./gradlew :app:installDebug
adb shell am start -n com.example.android_scoped_storage_example/com.sample.scoped_storage.MainActivity
```

## Continuous integration

[Android CI](../.github/workflows/android.yml) runs on pull requests and pushes to `master` or `develop`. You can also start it from the Actions tab. Each run checks out the repository on Ubuntu 24.04, sets up JDK 21 and the Android SDK packages listed above, and uses the checked-in Gradle Wrapper.

The workflow builds the debug, unsigned release, and instrumentation test APKs, runs the JVM tests, and checks debug Lint and detekt. Run the [device tests](#test-on-an-emulator) separately. The workflow does not sign releases or publish APKs.

When upgrading the Wrapper, update `distributionSha256Sum` in [gradle-wrapper.properties](../gradle/wrapper/gradle-wrapper.properties) using the [official Gradle checksums](https://gradle.org/release-checksums/) for the matching binary-only ZIP.

## Run the JVM tests

```sh
./gradlew :app:testDebugUnitTest
```

The tests cover file operations in temporary directories, file sizes, coroutine cancellation, and media permission rules for API 24–37. The [storage operation tests](../app/src/test/java/com/sample/scoped_storage/core/utils/StorageOperationsTest.kt) check that cancelled operations cannot publish results and that a failed rollback preserves the original error. The permission tests pass SDK levels and grants directly to the access policy.

## Test on an emulator

```sh
./gradlew :app:connectedDebugAndroidTest
```

The [navigation tests](../app/src/androidTest/java/com/sample/scoped_storage/StorageNavigationTest.kt) open each section and check action labels, directory selection, filter retention after a refresh, and back navigation from file details. For an accessibility check, set the font scale to 200% and rotate the screen. Verify that scrolling brings each action into view and that system bars leave it accessible. With TalkBack, check the **Back** label, the selected filter, and the **Show file actions** long-press action.

The [Media Store component tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/media_store/MediaStoreComponentTest.kt) serialize pending requests through a `Bundle` and `Parcel`. They simulate permission, camera, and deletion results to check that an operation runs at most once. See the [acceptance matrix](modernization.md#acceptance-matrix) for device coverage.

The [File Picker tests](../app/src/androidTest/java/com/sample/scoped_storage/modules/file_picker/FilePickerComponentTest.kt) and Media Store tests simulate missing handlers and blocked launches. They verify that failed launches preserve the selection and retry action, leave unrelated permission requests intact, and release a failed deletion request.

### Profile a large media list

The [large library test](../app/src/androidTest/java/com/sample/scoped_storage/modules/media_store/MediaStoreGatewayTest.kt) supplies 5,000 rows through an in-memory provider on API 29+. It checks order, URI construction, row text, and cursor closure. It does not modify the device library.

With both debug APKs installed, run the test in profiling mode. Replace the serial with your emulator's serial.

```sh
adb -s emulator-5554 shell am instrument -w -e profileLibrary true \
  -e class 'com.sample.scoped_storage.modules.media_store.MediaStoreGatewayTest#largeLibraryKeepsOrderAndFormatsVisibleRows' \
  com.example.android_scoped_storage_example.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 logcat -d -s MediaListProfile:I | tail -7
```

Use runs 2–6 after the two warm-ups. Compare the median elapsed nanoseconds and the median change in ART's process-wide allocated byte counter. This counter includes temporary objects. Peak memory and time to draw the screen require separate measurements. See the [recorded results](modernization.md#mediastore-list-performance).

### Test recovery after process death

Use a disposable, unlocked Google APIs phone emulator (tested on API 34, 36, and 37) with the debug app installed, default font size, and the stock camera (`com.android.camera2`) ready to take a picture. Leave audio access ungranted and the permission prompt available. Run this test separately from the instrumentation suite. It needs Python 3 and `adb` on your PATH.

```sh
adb devices
python3 scripts/test_process_restoration.py emulator-5554
```

Replace `emulator-5554` with the emulator serial. The [host test](../scripts/test_process_restoration.py) starts a fresh app task, selects **Audio**, and opens the camera. It uses `am kill` while the app is in the background and waits for its process to exit. Cancelling the camera must restore Media Store in a new process with **Audio** selected. The test then opens and dismisses the system permission dialog and launches the camera again. It cancels both captures without saving a photo.

Add `--rotate` to check that the permission dialog stays open in landscape and after returning to portrait. Start in portrait with automatic rotation enabled or locked at 0. The test restores the rotation mode after the check.

#### Restore permission and deletion dialogs

On an English-language API 37 Google APIs emulator, add `--permission-death` to send the task to the background with the audio permission dialog open. The script kills the sample process, returns to the same task, verifies a new process ID, and dismisses the restored dialog. The selected filter must survive and the next camera request must work.

The optional `--delete` scenario requires image access. Run the following on a disposable emulator that starts without media permissions. Replace the serial with your emulator's serial.

```sh
adb -s emulator-5554 shell pm grant com.example.android_scoped_storage_example android.permission.READ_MEDIA_IMAGES
python3 scripts/test_process_restoration.py emulator-5554 --rotate --permission-death --delete
adb -s emulator-5554 shell pm revoke com.example.android_scoped_storage_example android.permission.READ_MEDIA_IMAGES
```

The script inserts a uniquely named copy of the launcher icon through ADB. It checks the filename in the system prompt before choosing a response. It kills the sample process during each confirmation. Denying the first request must preserve the URI. Approving the second must remove the image from MediaStore and the list. If the test fails, cleanup targets only the temporary image.

### Compare target SDKs on Android 17

Connect only the disposable API 37 emulator. Replace the example serial below. Pass `-PcompareTarget36=true` on the command line to test target 36. Leave this property out of `gradle.properties` so normal builds keep target 37. Both runs use the same sources and compile SDK. Run the default target last.

```sh
./gradlew -PcompareTarget36=true :app:connectedDebugAndroidTest
./gradlew -PcompareTarget36=true :app:installDebug
python3 scripts/test_process_restoration.py emulator-5554 --rotate

./gradlew :app:connectedDebugAndroidTest
./gradlew :app:installDebug
python3 scripts/test_process_restoration.py emulator-5554 --rotate
```

The [compatibility results](modernization.md#compatibility-results) also include the original target 36 APK, which predates the current UI and test suite.
