<p align="center">
  <img src="docs/tankobon/branding/images/hero.png" alt="Tankobon: every page, bound and kept. A private, offline library for manga and doujinshi." width="100%">
</p>

<p align="center">
  <a href="https://github.com/NateTheSage/tankobon/actions/workflows/ci.yml"><img src="https://github.com/NateTheSage/tankobon/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-470047" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/licence-AGPL--3.0--or--later-743474" alt="Licence: AGPL-3.0-or-later">
</p>

# Tankobon

*Every page, bound and kept.*

A *tankōbon* (単行本) is a collected volume: loose chapters bound into one book. Tankobon
does that for your collection. It downloads manga and doujinshi from the sites you choose,
keeps them as ordinary files in a folder you pick, and reads them offline. There are no
accounts, no tracking and no cloud.

> **Heads-up:** most of the supported websites host adult content. The app's own pictures
> here are made up for the purpose and hold none.

## Features

<table>
  <tr>
    <td width="50%"><img src="docs/tankobon/branding/images/feature-library.png" alt="The library as a grid of covers"></td>
    <td width="50%"><img src="docs/tankobon/branding/images/feature-reader.png" alt="The reader showing a page of panels"></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/tankobon/branding/images/feature-details.png" alt="The library as a detailed list"></td>
    <td width="50%"><img src="docs/tankobon/branding/images/feature-lock.png" alt="The App Lock PIN pad"></td>
  </tr>
</table>

**Collect**

- Browse the supported sites in the built-in browser and download with one tap. Downloads
  go through a queue you can reorder, pause and resume.
- Import what you already have: folders of pictures, archives (ZIP/CBZ, RAR/CBR, 7z/CB7, EPUB) and
  PDFs. Libraries from Hentoid and Hendroid are imported with their metadata.
- Keep a second storage location, or attach an existing collection as an external library.

**Organise**

- Covers, artists, tags, languages and series, grouped automatically or by hand.
- Search, filter and sort; favourites and ratings; a duplicate detector.
- Edit metadata, rename, split and merge books.

**Read**

- Page by page in either direction, or as one long vertical strip.
- Slideshow, bookmarks and favourite pages. The app remembers where you left off.
- Resize and convert pictures, or upscale them with on-device AI.
- Export books as archives or PDFs.

**Keep it yours**

- **No tracking.** No analytics, no crash reports, no usage data, sent anywhere.
- **No self-updating.** Updates come from F-Droid, never from the app itself.
- **Your files.** Books are plain pictures in your own folder. Uninstalling the app leaves
  them where they are.
- **App Lock** with a PIN or your fingerprint, and the option to hide the app's preview
  in Recent Apps.
- **Free software throughout.** The database is Room (SQLite) and every library is built
  from source or comes from a free-software repository, so F-Droid can build the app.

## Install

Tankobon isn't released yet. It's being tested before its first release (1.0.0), which is
headed for [F-Droid](https://f-droid.org). Until then you can [build it](#building) yourself.

Tankobon is a separate app: it installs next to Hentoid or Hendroid and doesn't replace
either.

### Coming from Hentoid or Hendroid

When Tankobon asks for a storage folder, pick the one your old app used. Your books are
imported with their metadata, and the groups, queue, bookmarks and renaming rules come
back from the backup files in that folder. Nothing is moved or deleted.

## Building

Requirements: JDK 17 or newer, and the Android SDK with platform 37.2, NDK 28.2.13676358
and CMake 3.31.6.

```bash
git clone --recurse-submodules https://github.com/NateTheSage/tankobon.git
```

```bash
cd tankobon && ./gradlew :app:assembleRelease
```

In a clone made without `--recurse-submodules`, run `git submodule update --init
--recursive` first. Every dependency is checked against `gradle/verification-metadata.xml`
([supply-chain.md](docs/tankobon/supply-chain.md)). Release builds are unsigned
([release.md](docs/tankobon/release.md)).

Tests: `./gradlew :app:testDebugUnitTest` runs the unit tests and opens every screen of the
app on a simulated device ([testing.md](docs/tankobon/testing.md)). CI runs them, lint,
both builds and F-Droid's own checks on every push.

## Contributing

Issues and pull requests are welcome at
[github.com/NateTheSage/tankobon](https://github.com/NateTheSage/tankobon/issues). Please
report Tankobon problems here, not to the Hentoid or Hendroid developers.

More reading:
- [Roadmap](docs/tankobon/roadmap.md): what's done and what's left
- [Branding](docs/tankobon/branding.md): name, slogan, icon and these pictures
- [Room migration](docs/tankobon/room-migration.md), [security review](docs/tankobon/security-review.md)
  and [F-Droid audit](docs/tankobon/fdroid-audit.md)

## Credits

Tankobon stands on two projects:
- [**Hentoid**](https://codeberg.org/VioletKnight/Hentoid), originally created by Cesar
  Arasaki and developed by its community. Almost all of the app is their work. Tankobon is
  currently based on Hentoid 1.23.10. Hentoid's own README is kept in
  [docs/upstream/README-hentoid.md](docs/upstream/README-hentoid.md).
- [**Hendroid**](https://github.com/Nonononoki/Hendroid) by Nonononoki, the fork that set
  out to remove the tracking and the updater and to ship through F-Droid. Tankobon carries
  on those aims.

## Licence

- Tankobon's source code, like Hentoid's, is under the Apache License 2.0
  ([LICENSE](LICENSE)).
- The app includes [iText](https://itextpdf.com/) for PDF import and export, which is under
  the GNU Affero General Public License 3.0 or later. **The app as built and distributed is
  therefore under the AGPL-3.0-or-later** ([LICENSE-AGPL-3.0](LICENSE-AGPL-3.0)): whoever
  distributes it must offer its complete source code under that licence.
- The licences of every included library are listed in the app (About → Licenses).
