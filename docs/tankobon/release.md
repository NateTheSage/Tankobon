# Releasing Tankobon

Notes for whoever publishes Tankobon. The F-Droid side is drafted in
[fdroid/io.github.natethesage.tankobon.yml](fdroid/io.github.natethesage.tankobon.yml); the store text is in
`fastlane/metadata/android/en-US/`.

## Version numbers

`app/build.gradle`:

| | Rule | First release |
|---|---|---|
| `versionCode` | versionCode of the Hentoid release this is based on × 100 + Tankobon revision (1–99) | `97901` (Hentoid 1.23.10 = 979, revision 1) |
| `versionName` | Hentoid version + `-t` + revision | `1.23.10-t1` |
| Git tag | `v` + versionName | `v1.23.10-t1` |

- A new Tankobon release on the same Hentoid base: revision + 1 (`97902`, `1.23.10-t2`).
- Rebased on a newer Hentoid: its versionCode × 100 + 1 (e.g. 985 → `98501`).
- The code always grows.
- `Settings.upstreamVersionCode()` divides by 100 again, so Hentoid's version-based
  settings migrations (`Settings.performHousekeeping`) see Hentoid's numbers. Codes stored by
  earlier builds are below 10000 and are used as they are.
- Keep both values literal numbers and strings: F-Droid's update check (`UpdateCheckMode:
  Tags`, `AutoUpdateMode: Version`) reads them from `app/build.gradle` at the tag.

## Release steps

1. Update `versionCode` and `versionName` in `app/build.gradle`.
2. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (at most 500
   characters).
3. Build and test: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease`.
4. Commit and tag `v<versionName>`; push the tag.
5. F-Droid's update check picks up the tag and builds it. Only the first release needs a
   submission (below).

## First F-Droid submission

Done before the first release:

- **`fdroid build` builds the recipe.** fdroidserver 2.4.6 cloned the repository with its
  submodules, applied the recipe's `scandelete` / `scanignore`, and built
  `io.github.natethesage.tankobon_97901.apk` from `main` (`78b81a588`). Gradle 9.7.1 is on
  the list of versions F-Droid's build server accepts.
- **CI runs F-Droid's checks** on each push (metadata lint, source scan, APK scan); see
  [testing.md](testing.md).
- **Store text and screenshots** are in `fastlane/metadata/android/en-US/` (below).

Steps:

1. Test a release build on a device ([device-testing.md](device-testing.md)).
2. Tag the release (`v1.23.10-t1`) and push the tag.
3. In the metadata file, replace `commit: REPLACE-ME` with the tag's commit (`git rev-parse
   v1.23.10-t1`).
4. Fork [fdroiddata](https://gitlab.com/fdroid/fdroiddata) on GitLab, add the file as
   `metadata/io.github.natethesage.tankobon.yml`, and open a merge request with F-Droid's
   "App inclusion" template. It asks you to confirm the inclusion criteria, that the
   upstream authors were told, and that `fdroid build` works.
5. Answer the reviewers. Expect questions on the anti-features and the AI upscaler's model
   weights (`scanignore`d: data, not code).

Inclusion: F-Droid listed Hendroid, Tankobon's predecessor, from 2019 (rfp issue 1128,
fdroiddata merge request 5970). Its explicit screenshots drew complaints on F-Droid's forum.
Keep the listing's pictures clean. The inclusion policy lets reviewers weigh adult content
and copyright, so acceptance isn't guaranteed.

## Store screenshots

`fastlane/metadata/android/en-US/images/phoneScreenshots/` comes from `StoreScreenshotTest`.
It renders the app with a made-up library, whose titles, artists, covers and pages are drawn
by the test, so the pictures hold nothing explicit and nobody else's work:

```bash
./gradlew :app:testDebugUnitTest --tests '*StoreScreenshotTest*' -Ptankobon.storeScreenshots=true --rerun
```

The pictures go to `app/build/store-screenshots`. Look at them, then copy them over.

## Signing

`app/build.gradle` has no release signing configuration, so `assembleRelease` produces an
unsigned APK (`app-release-unsigned.apk`). Keys stay out of the repository.

- **Through F-Droid (default):** F-Droid builds from source and signs with its own key.
  Nothing to do.
- **Reproducible builds with the developer's key (optional):** sign the release APK
  yourself (`apksigner sign --ks <keystore> app-release-unsigned.apk`), publish it, and add
  `binary:` and `AllowedAPKSigningKeys:` to the F-Droid metadata. F-Droid then ships your
  signed APK only if its own build matches it byte for byte. Users can switch between
  F-Droid's and your own downloads. Users on F-Droid's signature can't move to this
  without reinstalling, so decide before the first F-Droid release.
- **Direct downloads (e.g. release pages):** sign with your own key. Android refuses to
  update an app signed with a different key, so an APK signed with your key won't
  install over F-Droid's build, and the other way round.

Keep the keystore and its passwords outside the repository and back them up: a lost key
means users have to uninstall to update.

## Reproducibility

Checked by building the release APK twice from the same commit, in two different
directories, and comparing the APKs. See "Result" below.

### Result

Two release builds of the same commit (`assembleRelease`, same JDK, SDK and NDK), one
in the working tree and one in a fresh recursive clone elsewhere, give the same APK, byte
for byte. Native libraries built from this repository use `-ffile-prefix-map` so the
checkout, build and NDK paths don't end up in them; the AI upscaler is compiled without
debug info (`-g0`), because clang writes OpenMP source paths whenever debug info is on.

`fdroid build` builds the recipe (see "First F-Droid submission"). Not checked yet: that its
APK matches a developer build byte for byte. F-Droid's server uses a different user, JDK
build and locale, and these can change the output. Compare before relying on reproducible
builds with the developer's signature.
