# Device testing

Nothing since the Room migration has run on a device: the open-source database, the
background database work, the rebuilt native libraries (libarchive, jpegli, the AI upscaler),
the security fixes and the rebrand. This is the checklist for the first pass.

The JVM screen tests ([testing.md](testing.md)) already open every screen with a small
library, check the library, queue and reader lists, and cover opening a book, the app lock,
the rebuild prompt, Share logs and the LANraragi key. They can't cover what needs a real
device: sites and the WebView, real rendering and decoders, the system file picker,
biometrics, the AI upscaler and R8 release builds. Those are the core of this pass.

Mark each item ✅ / ❌ / ➖ (not tested) and note the device. For ❌, add what happened and the
logs (see "Collecting logs").

## Builds

| APK | Package | Use it for |
|---|---|---|
| Debug | `io.github.natethesage.tankobon.debug` | Everything. Installs next to the release build, Hentoid and Hendroid. Logs database queries on the main thread. Allows `adb shell run-as`. |
| Release, test-signed | `io.github.natethesage.tankobon` | A shorter second pass: release builds are shrunk by R8, which can break code that only runs on a device (reflection, JSON, WebView bridges). |

The test-signed release uses a throwaway key, so a later build signed with another key
(F-Droid's, or your release key) won't install over it: uninstall it first. Uninstalling
keeps the books, which are in the storage folder.

Test builds from before the switch to 1.0.0 (version `1.23.10-t1`, code 97901) have a
higher version code, so Android refuses to install 1.0.0 over them. Uninstall them once.

```bash
adb install -r tankobon-debug.apk
```

```bash
adb install -r tankobon-release-testsigned.apk
```

To make them (`<build-tools>` is the newest folder in `$ANDROID_HOME/build-tools`; the
keystore is any throwaway key, never the release key):

```bash
./gradlew :app:assembleDebug :app:assembleRelease
```

```bash
<build-tools>/apksigner sign --ks test.jks --out tankobon-release-testsigned.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Devices, as available: an arm64 phone (the AI upscaler is arm64 only), one on Android 8 or 9
(the oldest supported), one on Android 14 or newer. An x86_64 emulator covers everything but the
upscaler.

## Checklist

### First start

- [ ] Intro slides show and can be completed; the theme and storage-folder steps work
- [ ] Picking a new, empty storage folder works
- [ ] About shows "Tankobon v1.0.0-DEBUG (10000), based on Hentoid 1.23.10" (debug) or
  "Tankobon v1.0.0 (10000), based on Hentoid 1.23.10"
- [ ] About: personal-data text says there's no tracking; no changelog button

### Library from an existing folder

- [ ] Pick an existing Hentoid or Hendroid storage folder → the import finds the books, with
      covers, titles, tags and groups
- [ ] The import log opens from the snackbar ("Read log")
- [ ] Library: search, filters, sort, groups (artist, custom), drawer badges
- [ ] Book details, favourites, rating, metadata editing, renaming tags
- [ ] External library (Settings → Storage): add a folder of archives, refresh

### Library rebuild prompt (simulated, debug build)

Installs that still have an ObjectBox database from an earlier build get a prompt to rebuild
the library. To
fake an old database on the debug build, after setting up a storage folder:

```bash
adb shell am force-stop io.github.natethesage.tankobon.debug
```

```bash
adb shell run-as io.github.natethesage.tankobon.debug sh -c 'mkdir -p files/objectbox/objectbox && touch files/objectbox/objectbox/data.mdb && sed -i "/tankobon_legacy_db_checked/d" shared_prefs/io.github.natethesage.tankobon.debug_preferences.xml'
```

- [ ] On the next start the rebuild prompt shows; "Later" dismisses it, and it comes back
- [ ] "Rebuild now" rebuilds the library from the folder; the prompt doesn't come back
- [ ] While the rebuild is pending, the folder's JSON files aren't overwritten (book count and
      metadata are intact after the rebuild)

### Downloading

- [ ] Browse at least five supported sites; open a book page; the download button appears
- [ ] Download a few books: queue, pause, resume, cancel (also from the notification),
      reorder (drag, move to top/bottom, invert), freeze
- [ ] Errors tab: retry, error log (open and share)
- [ ] Sites whose images are only on `http://` (now upgraded to HTTPS): note any that fail
- [ ] A torrent link asks before downloading and opening
- [ ] An archive download you didn't tap for asks first
- [ ] nhentai and Pixiv book marking; Pixiv's custom CSS; Luscious, Manhwa18 and DeviantArt
      pages; Hentai2Read and Mangago downloads
- [ ] Browsing through a proxy, and with DNS over HTTPS (Settings → Browser)
- [ ] Duplicate detection when downloading a book you already have

### Reader

- [ ] Open books (paged, vertical, webtoon); zoom; reading direction; page slider
- [ ] Favourite pages, set cover, delete a page, delete the book
- [ ] Chapters: create, merge, rename, remove
- [ ] Go to the next/previous book; resume reading where you left off
- [ ] Animated images (GIF, APNG, animated WebP), AVIF and JPEG XL images

### Archives and PDF

- [ ] ZIP/CBZ, 7z, RAR/CBR and RAR5 archives in the external library, and the archive import
- [ ] Encrypted archive (asks for nothing / fails cleanly); Shift-JIS file names
- [ ] A large solid RAR or 7z: how long until the first page shows
- [ ] Archives from a cloud provider or SD card (documents that can't seek)
- [ ] PDF import, including a password-protected (AES) PDF
- [ ] Export books as ZIP, CBZ and PDF; split and merge books

### Image transforms

- [ ] Transform screen: resize, re-encode as JPEG (JPEGLI), WebP, PNG; the preview updates
- [ ] AI upscaler (arm64): upscale a few pages; achievement counter; no crash on low memory

### App lock

- [ ] Set a PIN; lock on start and after the delay; unlock
- [ ] Wrong PIN 5 times → waits, longer each time
- [ ] Biometric unlock; fallback to PIN
- [ ] Locked app: opening it from a share, "open with", or the notification still asks for the PIN
- [ ] Recents screen shows no content while locked
- [ ] Settings export doesn't contain the PIN, the storage folders or the LRR key

### Settings and integration

- [ ] Settings search finds entries and opens them
- [ ] Settings export and import (Tools)
- [ ] LANraragi: set the address and the API key; the key is typed hidden and shows as
      "Set (hidden)"; browsing and downloading from LRR work. An `http://` address on the
      internet (not the local network) shows a warning.
- [ ] Share a book, open a file with Tankobon ("open with"), share an image from the reader
- [ ] Notifications: download progress, cancel; import progress

### Logs

- [ ] About → Share logs sends the logs (import logs, error logs, crash logs)
- [ ] No new `*_log.txt` files appear in the storage folder

## Collecting logs

**Main-thread database queries (debug build):** after the pass, About → Share logs includes
`main-thread-queries_log.txt`: every place that queried the database on the main thread, once
each. Send it along; it's the list for the next round of fixes.

With adb:

```bash
adb logcat -v time | grep -E "AndroidRuntime|Database query on the main thread|hentoid"
```

**Crashes:** About → Share logs includes `latest-crash_log.txt` after a crash; or the
`AndroidRuntime` lines from logcat.

## After the pass

Report the ❌ items with logs. Items marked ➖ can wait for the F-Droid build. Then:
screenshots for `fastlane/metadata/android/en-US/images/phoneScreenshots/` (1.png, 2.png, …)
from the release build.
