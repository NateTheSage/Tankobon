# Releasing Hendroid

Notes for whoever publishes Hendroid. The F-Droid side is drafted in
[fdroid/org.nonononoki.hendroid.yml](fdroid/org.nonononoki.hendroid.yml); the store text is in
`fastlane/metadata/android/en-US/`.

## Version numbers

`app/build.gradle`:

| | Rule | First release |
|---|---|---|
| `versionCode` | versionCode of the Hentoid release this is based on × 100 + Hendroid revision (1–99) | `97901` (Hentoid 1.23.10 = 979, revision 1) |
| `versionName` | Hentoid version + `-h` + revision | `1.23.10-h1` |
| Git tag | `v` + versionName | `v1.23.10-h1` |

- A new Hendroid release on the same Hentoid base: revision + 1 (`97902`, `1.23.10-h2`).
- Rebased on a newer Hentoid: its versionCode × 100 + 1 (e.g. 985 → `98501`).
- The code always grows and stays above 202, the original Hendroid's last versionCode.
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
5. F-Droid's update check picks up the tag. The first submission is a merge request to
   [fdroiddata](https://gitlab.com/fdroid/fdroiddata) with the draft metadata file, after
   filling in the `REPLACE-ME` URLs and the `commit`.

## Signing

`app/build.gradle` has no release signing configuration, so `assembleRelease` produces an
unsigned APK (`app-release-unsigned.apk`). Keys stay out of the repository.

- **Through F-Droid (default):** F-Droid builds from source and signs with its own key.
  Nothing to do. Users who installed the original Hendroid from F-Droid's main repository
  have F-Droid's signature already, so they get the update in place.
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

Not checked yet: a build on F-Droid's build server (different user, JDK build and
locale). Do one with `fdroid build` before relying on reproducible builds with the
developer's signature.
