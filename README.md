# Tankobon

[![CI](https://github.com/NateTheSage/tankobon/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/NateTheSage/tankobon/actions/workflows/ci.yml)

*Every page, bound and kept.*

Tankobon downloads doujinshi and manga from supported websites, keeps them in a folder
you choose, and reads them offline.

It is a fork of [Hentoid](https://codeberg.org/VioletKnight/Hentoid), currently based on
Hentoid 1.23.10, and carries on the aims of [Hendroid](https://github.com/Nonononoki/Hendroid)
by Nonononoki, whose last release (1.16.9) still uses ObjectBox:

- **No tracking.** No analytics, no crash reporting.
- **No self-updating.** No update checks, no in-app updates; updates come from F-Droid.
- **Free software only.** The database is Room (SQLite) instead of the non-free ObjectBox,
  and every library is built from source or from free-software repositories, so F-Droid
  can build the app.

Tankobon is a separate app: it installs next to Hentoid or Hendroid and doesn't update
either of them. To bring a library over, pick its existing storage folder when Tankobon
asks for one: the books are imported with their metadata, and the groups, queue,
bookmarks and renaming rules come back from the backup files in that folder.

Issues and pull requests: https://github.com/NateTheSage/tankobon.

The supported websites host adult content.

## Building

Requirements: JDK 17 or newer, the Android SDK with platform 37.2, NDK 28.2.13676358 and
CMake 3.31.6.

```bash
git clone --recurse-submodules https://github.com/NateTheSage/tankobon.git
cd tankobon
./gradlew :app:assembleRelease
```

In a clone made without `--recurse-submodules`, run
`git submodule update --init --recursive` first. Dependencies are checked against
`gradle/verification-metadata.xml`; see [docs/tankobon/supply-chain.md](docs/tankobon/supply-chain.md).

Release builds are unsigned; see [docs/tankobon/release.md](docs/tankobon/release.md).

## Documentation

- [Roadmap](docs/tankobon/roadmap.md): what is done and what is left
- [Branding](docs/tankobon/branding.md): name, slogan, icon
- [Room migration](docs/tankobon/room-migration.md)
- [F-Droid audit](docs/tankobon/fdroid-audit.md) and [release notes for maintainers](docs/tankobon/release.md)
- [Security review](docs/tankobon/security-review.md)
- Hentoid's own README: [docs/upstream/README-hentoid.md](docs/upstream/README-hentoid.md)

## Licence

- Tankobon's source code, like Hentoid's, is under the Apache License 2.0
  ([LICENSE](LICENSE)).
- The app includes [iText](https://itextpdf.com/) (PDF import and export), which is under the
  GNU Affero General Public License 3.0 or later. **The app as built and distributed is
  therefore under the AGPL-3.0-or-later** ([LICENSE-AGPL-3.0](LICENSE-AGPL-3.0)): whoever
  distributes it must offer its complete source code under that licence.
- The licences of every included library are listed in the app (About → Licenses).
