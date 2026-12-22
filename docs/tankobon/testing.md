# Tests

```bash
./gradlew :app:testDebugUnitTest
```

Everything runs on the JVM; no device or emulator is needed. Robolectric's Android images are
ordinary Gradle dependencies (`robolectricImage_*` in `app/build.gradle`), checked against
`gradle/verification-metadata.xml` like every other one, and Robolectric runs offline from
them. A test that needs another Android version needs its image added there.

`ArchiveHelperTest` also needs a host build of libarchive-jni:
`-Ptankobon.libarchiveHostDir=<dir>` (see [archive-backend.md](archive-backend.md)); without
it, that test is skipped.

Known failure: `TextDupeDetectorTest.displayDistances` (a test asset upstream never
committed).

## Screen tests (`app/src/test/java/me/devsaki/hentoid/ui/`)

They start the app's real activities with Robolectric against an in-memory database filled by
`TestLibrary`: four downloaded books whose pages are real (1×1) JPEG files, one with chapters,
two queued books, a custom group.

- `ScreensSmokeTest`: every screen opens, shows its data (the library, queue and reader lists
  are checked), survives a configuration change, and closes. Runs on Android 9 (the default
  in `robolectric.properties`); `ScreensSmokeTestNewestSdk` runs the same on Android 16.
- `FlowsTest`: opening a book from the library, the app lock sending every screen through the
  PIN screen, the rebuild prompt for libraries from the ObjectBox version, About → Share logs,
  the App Lock settings screen, and the LANraragi key never being shown.
- `ScreenshotTest`: off by default. With `-Ptankobon.screenshots=true` it draws chosen screens
  on a large phone (448×997 dp, Android 16) to PNG files in `app/build/screenshots`, to check
  a layout without a device. Robolectric draws no status or navigation bar, so check
  edge-to-edge spacing on a device.

Every screen test fails if:

- **the database is queried on the main thread.** The failure lists each call site and its
  SQL (from `MainThreadQueryLogger`). Usually it's a lazy relation (`content.imageFiles`,
  `attributes`, `chaptersList`, `image.linkedChapter`, …) read while drawing: load it where
  the data is loaded, off the main thread (`Content.loadListRelations()`, the `prepare`
  step of `QueryLiveData`, `mapByPage` for paged lists). A test can list sites it tolerates
  in `toleratedMainThreadSites`.
- **a thread dies with an uncaught exception.** The app's own handler would restart the app
  and exit the process, which hides the failure in a JVM test, so the tests replace it.

Robolectric runs with Conscrypt off (`robolectric.conscryptMode`), on the JDK's own crypto:
Conscrypt's native library doesn't load on every machine, and no test needs it.

Background work is enqueued but never run (WorkManager gets an executor that drops jobs), and
nothing leaves the machine: the test library's image URLs point at a closed local port.

What they don't cover: the WebView and real sites, real rendering, native image decoders
other than through Robolectric, the system file picker, biometrics, R8 release builds. Those
stay in [device-testing.md](device-testing.md).

## CI

`.github/workflows/ci.yml` runs the unit tests (with a host build of libarchive, so
`ArchiveHelperTest` runs instead of skipping), lint and both builds on each push to `main`
and each pull request, then F-Droid's checks:

```bash
python3 .github/scripts/fdroid_check.py lint
python3 .github/scripts/fdroid_check.py apk app/build/outputs/apk/release/app-release-unsigned.apk
python3 .github/scripts/fdroid_check.py source <fresh checkout with submodules>
```

They need `pip install fdroidserver==2.4.6`. The source scan applies the metadata's
`scandelete`, which deletes files: run it on a throwaway checkout. Test reports, lint
reports and the APKs are kept as run artifacts for 14 days.
