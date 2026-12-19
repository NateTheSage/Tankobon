# F-Droid audit

What stands between Hendroid and an F-Droid build, checked on `hendroid/main`. That branch
combines tracking and updater removal, Room, androidx.biometric, libarchive, the security
fixes, no JitPack, the rebrand and the AI upscaler built from source.

This replaces the audit on `hendroid/fdroid-deps`, which predates Room and libarchive.

## How it was checked

- fdroidserver 2.4.6's `scan_source` on a fresh clone with submodules fetched
  recursively, as F-Droid's build server does (`git submodule update --init --recursive`)
- fdroidserver's APK scanner on the release APK: **0 problems**. All 221 problems in the
  first audit were ObjectBox classes.
- the release runtime classpath: where each library comes from, and its licence

## Source scan

**Without a recipe:** 53 problems. All of them are in submodule files that the build never
uses:

| Path | What it is | Recipe |
|---|---|---|
| `app/jpegli-coder/.../jpegli/testdata` (44 files) | jpegli's test images, a nested submodule | `scandelete` |
| `app/jpegli-coder/.../jpegli/tools/scripts/test_cost-*.zip` (4) | jpegli CI data | `scandelete` |
| `app/ai-upscale/.../ncnn/examples` (2) | squeezenet example models | `scandelete` |
| `app/ai-upscale/.../libwebp/swig/libwebp.jar` | libwebp's Java binding, unused | `scandelete` |
| `app/ai-upscale/.../libwebp/build.gradle` (JCenter) | libwebp's own Gradle file, unused | `scandelete` |
| `app/ai-upscale/src/main/assets/realsr/models-nose/up2x-no-denoise.bin` | Real-CUGAN model weights: data, not code | `scanignore`, with a note |

**With the recipe below:** 0 problems and 12 warnings. Warnings don't block a build:

- 9 test and demo files of lcms, inside jpegli's nested `third_party`
- the 3 ZIP fixtures in `app/src/test/resources/archives`

Our build reads none of jpegli's nested submodules. `jpegli.cmake` uses jpegli's `lib/` with
our own pinned Highway and libjpeg-turbo, so a non-recursive checkout builds too. F-Droid
fetches them anyway, because ncnn needs its own `glslang` submodule.

The scan also deletes `gradlew`, `gradlew.bat` and `gradle-wrapper.jar`, as F-Droid does on
every build.

## What changed since the first audit

| Item | Then | Now |
|---|---|---|
| ObjectBox (closed-source native core, build statistics to Mixpanel) | Blocker | Gone: Room |
| 7-Zip-JBinding (JitPack prebuilt, then built from source) | Fixed on `fdroid-deps` | Gone: libarchive 3.8.8 (`me.zhanghai.android.libarchive`, Maven Central, Apache-2.0/BSD) |
| RAR support and the unRAR licence restriction | Kept, to be flagged to reviewers | No longer applies: libarchive's RAR and RAR5 readers are its own BSD-licensed code, not RARLAB's unRAR |
| `ai-upscale.aar` (prebuilt) | Fixed on a side branch | Built from source, merged |
| `jpegli-coder` (JitPack, prebuilt static jpegli) | Open | Built from source, with jpegli, Highway and libjpeg-turbo submodules |
| `avif-coder` (JitPack, prebuilt) | Open | `io.github.awxkee:avif-coder-coil` 2.2.1 from Maven Central |
| AppIntro, SearchPreference, Badge (JitPack) | Accepted | Vendored or replaced; no JitPack at all |
| `dev.skomlach:biometric` | Replaced on a side branch | androidx.biometric, merged |

## Libraries that still need a decision

| Library | Issue | Options |
|---|---|---|
| `com.itextpdf:kernel`, `layout`, `io`, `bouncy-castle-adapter` 9.8.2 | **AGPL-3.0**: the distributed app is AGPL-3.0 as a whole | **Decided: accepted.** Say so in the F-Droid metadata (`License: AGPL-3.0-or-later`; iText is "version 3 or any later version") |
| Real-CUGAN model weights | Redistributed under realcugan-ncnn-vulkan's MIT licence; the original model's licence (bilibili) is not confirmed | Confirm, or ship without them |

Prebuilt native code that still comes from Maven Central, all under free licences:

- `org.conscrypt:conscrypt-android` (Apache-2.0)
- `io.github.awxkee:jxl-coder` and `avif-coder` (BSD-3/Apache-2.0)
- `org.aomedia.avif.android:avif` (BSD-2)
- `com.github.penfeizhou.android.animation:*` (Apache-2.0)
- `me.zhanghai.android.libarchive` (Apache-2.0, BSD-2)

F-Droid has generally accepted Maven Central binaries.

## Draft F-Droid build recipe (fragment)

```yaml
Builds:
  - versionName: 1.23.10-h1
    versionCode: 97901
    commit: v1.23.10-h1
    subdir: app
    submodules: true
    gradle:
      - yes
    ndk: 28.2.13676358
    scandelete:
      - app/ai-upscale/src/main/cpp/third_party/ncnn/examples
      - app/ai-upscale/src/main/cpp/third_party/libwebp/swig
      - app/ai-upscale/src/main/cpp/third_party/libwebp/build.gradle
      - app/jpegli-coder/src/main/cpp/third_party/jpegli/testdata
      - app/jpegli-coder/src/main/cpp/third_party/jpegli/tools/scripts
    scanignore:
      - app/ai-upscale/src/main/assets/realsr/models-nose/up2x-no-denoise.bin  # Real-CUGAN model weights (see app/ai-upscale/README.md)
```

- `ndk` and the CMake version (3.31.6) must match the `build.gradle(.kts)` files of
  `app/ai-upscale` and `app/jpegli-coder`.
- The AI upscaler is built for arm64-v8a only, as upstream's AAR was. Everything else
  is built for all four ABIs.
- `compileSdk` is 37.2 (libarchive-android needs it). The build server needs that
  platform installed.
- `versionCode` follows Hentoid's versionCode × 100 + a Hendroid revision (`97901` for
  1.23.10-h1), see [release.md](release.md). It stays above 202, the original Hendroid's
  last versionCode.
- The full draft metadata is in [fdroid/org.nonononoki.hendroid.yml](fdroid/org.nonononoki.hendroid.yml).
