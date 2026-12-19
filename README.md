# Hendroid

Hendroid downloads doujinshi and manga from supported websites, keeps them in a folder
you choose, and reads them offline.

It is a fork of [Hentoid](https://codeberg.org/VioletKnight/Hentoid), currently based on
Hentoid 1.23.10, and continues the original Hendroid by Nonononoki. The aims are the same:

- **No tracking.** No analytics, no crash reporting.
- **No self-updating.** No update checks, no in-app updates; updates come from F-Droid.
- **Free software only.** The database is Room (SQLite) instead of the non-free ObjectBox,
  and every library is built from source or from free-software repositories, so F-Droid
  can build the app.

Hendroid's application ID is `org.nonononoki.hendroid`, the same as the original
Hendroid, so its users get it as an update. On the first start, the app offers to rebuild
the library from the storage folder (the old ObjectBox database can't be read anymore).

The supported websites host adult content.

## Building

Requirements: JDK 17 or newer, the Android SDK with platform 37.2, NDK 28.2.13676358 and
CMake 3.31.6.

```bash
git clone --recurse-submodules <repository URL>
cd hendroid
./gradlew :app:assembleRelease
```

In a clone made without `--recurse-submodules`, run
`git submodule update --init --recursive` first. Dependencies are checked against
`gradle/verification-metadata.xml`; see [docs/hendroid/supply-chain.md](docs/hendroid/supply-chain.md).

Release builds are unsigned; see [docs/hendroid/release.md](docs/hendroid/release.md).

## Documentation

- [Roadmap](docs/hendroid/roadmap.md): what is done and what is left
- [Room migration](docs/hendroid/room-migration.md)
- [F-Droid audit](docs/hendroid/fdroid-audit.md) and [release notes for maintainers](docs/hendroid/release.md)
- [Security review](docs/hendroid/security-review.md)
- Hentoid's own README: [docs/upstream/README-hentoid.md](docs/upstream/README-hentoid.md)

## Licence

- Hendroid's source code, like Hentoid's, is under the Apache License 2.0
  ([LICENSE](LICENSE)).
- The app includes [iText](https://itextpdf.com/) (PDF import and export), which is under the
  GNU Affero General Public License 3.0 or later. **The app as built and distributed is
  therefore under the AGPL-3.0-or-later** ([LICENSE-AGPL-3.0](LICENSE-AGPL-3.0)): whoever
  distributes it must offer its complete source code under that licence.
- The licences of every included library are listed in the app (About → Licenses).
