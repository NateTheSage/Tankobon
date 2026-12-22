# Tankobon roadmap

Where the fork stands against Hendroid's original goals, and what is left before a first
release. Written after the security fixes and the JitPack removal (December 2026).

## The original goals

| Goal | Status |
|---|---|
| No tracking | Done (`tankobon/phase1-remove-tracking`): no Firebase, Crashlytics or analytics; ObjectBox's build statistics are gone with ObjectBox |
| No updating | Done (`tankobon/phase1b-remove-updater`): no update checks, no in-app APK download or install |
| Open-source database | Done (`tankobon/room-migration`): Room, with a one-time re-import of an existing Hentoid library (`tankobon/reimport-prompt`) |
| Modern Android | Done: targetSdk 37, AGP 9, Kotlin 2.3, coroutines (no RxJava), Coil 3 |
| F-Droid | Not yet: see phases 1–3 below |

Also done: androidx.biometric in place of `dev.skomlach:biometric`, 7-Zip 16.02 replaced
by libarchive 3.8.8, the security review's findings 1–12 fixed, dependency checksums for
every artifact, and no JitPack (everything is built from source or comes from Google's
Maven repository or Maven Central).

## Phases still needed

### 1. One main line (done)

`tankobon/main` is `tankobon/security-fixes` with `tankobon/rebrand` and
`tankobon/ai-upscale-source` merged in. `tankobon/fdroid-deps` was not merged: its 7-Zip
module is superseded by libarchive. Its audit was rewritten as
[fdroid-audit.md](fdroid-audit.md). No dependency checksums changed with the merges.

### 2. F-Droid packaging

- **Scanner:** done, see [fdroid-audit.md](fdroid-audit.md). The source scan passes
  with the draft recipe there (5 `scandelete` paths in unused submodule files, and a
  `scanignore` for the Real-CUGAN weights). The APK scan finds nothing.
- **RAR:** the old unRAR caveat no longer applies. libarchive's RAR and RAR5 readers are
  its own BSD-licensed code, not RARLAB's unRAR.
- **Metadata:** done. `fastlane/metadata/android/en-US/` holds the title, summary,
  description, the first changelog, five screenshots and the feature graphic
  (`StoreScreenshotTest` and `branding/glory.py`, see [branding.md](branding.md#pictures)). `fdroid build` builds the recipe.
  The draft fdroiddata file is [fdroid/io.github.natethesage.tankobon.yml](fdroid/io.github.natethesage.tankobon.yml)
  (`fdroid lint` and `rewritemeta` clean); its `commit` is filled in when a release is tagged.
- **Versioning:** done. Tankobon's own MAJOR.MINOR.PATCH, starting at `1.0.0`
  (versionCode `10000`); the Hentoid base is kept apart. See [release.md](release.md).
- **Builds and signing:** release builds are unsigned; F-Droid signs by default. Two
  builds of the same commit in different directories give byte-identical APKs (after
  keeping build paths out of the native libraries). Signing options are in
  [release.md](release.md).
- **Hosting:** https://github.com/NateTheSage/tankobon (a GitHub fork of the original Hendroid; the
  Tankobon line is the `main` branch).
- **README and licence:** done. New README; the app is AGPL-3.0-or-later as distributed
  (`LICENSE-AGPL-3.0`), Tankobon's code stays Apache-2.0.

### 3. Licence decisions

| Item | Options |
|---|---|
| iText (AGPL-3.0), used only in `PdfManager.kt` | **Decided: keep it, and distribute the app as AGPL-3.0.** Updated to 9.8.2. PdfBox-Android, the Apache-2.0 alternative, hasn't had a release since January 2023 |
| Real-CUGAN model weights (AI upscaler) | Confirm the original model's licence (bilibili) before publishing, or ship the upscaler without weights |

### 4. Security items (done)

All 14 findings of [security-review.md](security-review.md) are fixed. Encrypting the library
at rest is left out on purpose (see there). What remains is its "check on a device" list.

### 5. Database work off the main thread (explicit calls done)

Every explicit DAO call that ran on the main thread now runs in a coroutine on
`Dispatchers.IO`: dialogs, activities, the browser, the reader, the queue and the
library, metadata and settings view models. Queue moves run one at a time, in call order.

`allowMainThreadQueries()` stays on both databases. Entities still load their relations
lazily, as with ObjectBox (`content.imageFiles`, `attributes`, `cover`, `groupItems`,
…), and the UI reads them while binding views. Each first read is a query on the main
thread. Debug builds log each place that queries on the main thread, once
(`MainThreadQueryLogger`, a warning that names the call site).

The screen tests ([testing.md](testing.md)) fail on any main-thread query. They found the
library, queue, error and reader lists loading relations while drawing; those are now loaded
with the list, off the main thread (`Content.loadListRelations()`, `QueryLiveData`'s
`prepare` step, `mapByPage` for paged lists).

Left for later:

- On a device, run a debug build through the library, reader, queue and browser and
  collect the `Database query on the main thread` warnings.
- Load the relations the UI needs with the parent (Room `@Relation` / a join), so the
  lazy `ToMany`/`ToOne` can go and `allowMainThreadQueries()` can be removed.
- Rename `ObjectBoxDB` once nothing depends on the old name.

### 6. Device testing

Nothing since the Room migration has run on a device. The checklist, the builds to use and
how to collect logs are in [device-testing.md](device-testing.md).

### 7. Housekeeping

- Translate the new strings (`strings_tankobon.xml` and the security dialogs) for the
  9 translated locales, or mark them untranslatable for now.
- `TextDupeDetectorTest` needs `test_titles.txt`, which was never published; it skips
  without it. A small public title list would let it run.
- **CI:** done. `.github/workflows/ci.yml` runs on each push to `main` and each pull
  request: unit tests (archive tests included), lint, debug and release builds with
  dependency verification, then F-Droid's metadata lint, source scan and APK scan
  (`.github/scripts/fdroid_check.py`, which takes the scan recipe from the metadata file).
- **Upstream sync:** decide how to follow Hentoid releases. Site parsers change
  often; regular merges of upstream tags are cheaper than rare large ones.

### 8. Rebrand as Tankobon (done)

The fork was first rebranded as Hendroid, with the original Hendroid's package ID so its
F-Droid users would get it as an update. Hendroid isn't maintained, so the fork became a
separate app, Tankobon: new name, icon and store text ([branding.md](branding.md)), and a
library comes over through the folder import. Package ID: `io.github.natethesage.tankobon`.

## Open questions for the maintainer


- Real-CUGAN weights: ship them or not?
- F-Droid signing: F-Droid's own key, or reproducible builds with the developer's key?
