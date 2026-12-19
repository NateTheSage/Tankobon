# Hendroid roadmap

Where the fork stands against Hendroid's original goals, and what is left before a first
release. Written after the security fixes and the JitPack removal (December 2026).

## The original goals

| Goal | Status |
|---|---|
| No tracking | Done (`hendroid/phase1-remove-tracking`): no Firebase, Crashlytics or analytics; ObjectBox's build statistics are gone with ObjectBox |
| No updating | Done (`hendroid/phase1b-remove-updater`): no update checks, no in-app APK download or install |
| Open-source database | Done (`hendroid/room-migration`): Room, with a one-time re-import of an existing Hentoid library (`hendroid/reimport-prompt`) |
| Modern Android | Done: targetSdk 37, AGP 9, Kotlin 2.3, coroutines (no RxJava), Coil 3 |
| F-Droid | Not yet: see phases 1–3 below |

Also done: androidx.biometric in place of `dev.skomlach:biometric`, 7-Zip 16.02 replaced
by libarchive 3.8.8, the security review's findings 1–12 fixed, dependency checksums for
every artifact, and no JitPack (everything is built from source or comes from Google's
Maven repository or Maven Central).

## Phases still needed

### 1. One main line (done)

`hendroid/main` is `hendroid/security-fixes` with `hendroid/rebrand` and
`hendroid/ai-upscale-source` merged in. `hendroid/fdroid-deps` was not merged: its 7-Zip
module is superseded by libarchive. Its audit was rewritten as
[fdroid-audit.md](fdroid-audit.md). No dependency checksums changed with the merges.

### 2. F-Droid packaging

- **Scanner:** done, see [fdroid-audit.md](fdroid-audit.md). The source scan passes
  with the draft recipe there (5 `scandelete` paths in unused submodule files, and a
  `scanignore` for the Real-CUGAN weights). The APK scan finds nothing.
- **RAR:** the old unRAR caveat no longer applies. libarchive's RAR and RAR5 readers are
  its own BSD-licensed code, not RARLAB's unRAR.
- **Metadata:** done. `fastlane/metadata/android/en-US/` holds the title, summary,
  description and the first changelog; screenshots are still to be taken on a device.
  The draft fdroiddata file is [fdroid/org.nonononoki.hendroid.yml](fdroid/org.nonononoki.hendroid.yml)
  (`fdroid lint` and `rewritemeta` clean); its URLs and `commit` are `REPLACE-ME`.
- **Versioning:** done. versionCode = Hentoid versionCode × 100 + Hendroid revision
  (`97901`, `1.23.10-h1`); see [release.md](release.md).
- **Builds and signing:** release builds are unsigned; F-Droid signs by default. Two
  builds of the same commit in different directories give byte-identical APKs (after
  keeping build paths out of the native libraries). Signing options are in
  [release.md](release.md).
- **Hosting:** still open: a public repository for F-Droid to build from (Codeberg, like
  the original Hendroid, or GitHub).
- **README and licence:** done. New README; the app is AGPL-3.0-or-later as distributed
  (`LICENSE-AGPL-3.0`), Hendroid's code stays Apache-2.0.

### 3. Licence decisions

| Item | Options |
|---|---|
| iText (AGPL-3.0), used only in `PdfManager.kt` | **Decided: keep it, and distribute the app as AGPL-3.0.** Updated to 9.8.2. PdfBox-Android, the Apache-2.0 alternative, hasn't had a release since January 2023 |
| Real-CUGAN model weights (AI upscaler) | Confirm the original model's licence (bilibili) before publishing, or ship the upscaler without weights |

### 4. Remaining security items

- **#13:** import logs, which list titles and paths, are written to the user's storage
  folder, where other apps can read them. The LANraragi API key is stored in plain
  preferences and is sent over `http://` to servers without HTTPS.
- **#14:** done (iText 9.8.2, Bouncy Castle 1.87).

### 5. Database work off the main thread (explicit calls done)

Every explicit DAO call that ran on the main thread now runs in a coroutine on
`Dispatchers.IO`: dialogs, activities, the browser, the reader, the queue and the
library, metadata and settings view models. Queue moves run one at a time, in call order.

`allowMainThreadQueries()` stays on both databases. Entities still load their relations
lazily, as with ObjectBox (`content.imageFiles`, `attributes`, `cover`, `groupItems`,
…), and the UI reads them while binding views. Each first read is a query on the main
thread. Debug builds log each place that queries on the main thread, once
(`MainThreadQueryLogger`, a warning that names the call site).

Left for later:

- On a device, run a debug build through the library, reader, queue and browser and
  collect the `Database query on the main thread` warnings.
- Load the relations the UI needs with the parent (Room `@Relation` / a join), so the
  lazy `ToMany`/`ToOne` can go and `allowMainThreadQueries()` can be removed.
- Rename `ObjectBoxDB` once nothing depends on the old name.

### 6. Device testing

Nothing since the Room migration has run on a device. One pass over:

- [security-review.md](security-review.md)'s "check on a device" list
- migration and re-import from a real Hentoid install
- archive import (ZIP, 7z, RAR, RAR5, encrypted, Shift-JIS names)
- the intro slides, settings search, drawer badges, and JPEGLI in the transform screen
- the AI upscaler
- the rebrand's share and open-with flows

### 7. Housekeeping

- Translate the new strings (`strings_hendroid.xml` and the security dialogs) for the
  9 translated locales, or mark them untranslatable for now.
- `TextDupeDetectorTest` fails because its asset `test_titles.txt` was never in the
  repository. Add a small asset or drop the test.
- **CI:** unit tests, lint, a strict dependency-verification build and `fdroid scanner`
  on each push.
- **Upstream sync:** decide how to follow Hentoid releases. Site parsers change
  often; regular merges of upstream tags are cheaper than rare large ones.

## Open questions for the maintainer

- Real-CUGAN weights: ship them or not?
- Where the public repository lives, and the commit identity to use for it.
- F-Droid signing: F-Droid's own key, or reproducible builds with the developer's key?
