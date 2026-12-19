# Dependencies: verification and JitPack

## Checksums

`gradle/verification-metadata.xml` holds the SHA-256 of every artifact and plugin the build
uses. Gradle refuses any artifact whose checksum doesn't match, or that isn't listed. That
protects local builds and F-Droid builds against a tampered repository, mirror or cache.

After adding or updating a dependency, regenerate the file by running the tasks that resolve
everything, then review the diff:

```bash
./gradlew --write-verification-metadata sha256 :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:lintDebug buildEnvironment
```

Review it the way you would review code. A changed checksum for a version that didn't change
means the published file changed, so find out why before accepting it.

Signatures (`verify-signatures`) are off: many Android artifacts aren't signed, and keys add
little over pinned checksums for a project of this size.

## No JitPack

JitPack builds artifacts from GitHub on request, so a moved tag or a compromised build can change
what a version contains. Hendroid doesn't use it: every dependency comes from Google's Maven
repository or Maven Central, both covered by the checksums above. The libraries that were only
published on JitPack are built from source in the repository:

| Was | Now |
|---|---|
| `com.github.AppIntro:AppIntro:6.1.0` | `app/appintro`, vendored source of tag `6.1.0` (Apache-2.0) |
| `com.github.ByteHamster:SearchPreference:2.7.3` | `app/searchpreference`, vendored source of tag `2.7.3` (MIT) |
| `com.github.awxkee:jpegli-coder:1.0.2` | `app/jpegli-coder`: the wrapper's source, plus jpegli, Highway and libjpeg-turbo headers as pinned git submodules, in place of upstream's prebuilt static libraries |
| `com.github.nekocode:Badge:2.1` | `views/BadgeSpan.kt`, a small span drawing the drawer's count and alert badges |
| `com.github.tozny:java-aes-crypto` (through `dev.skomlach:biometric`) | gone, with the move to `androidx.biometric` |

Each module's `README.md` records the exact upstream commit and what, if anything, was changed.
A fresh clone needs the submodules (recursive, for ncnn's `glslang`; jpegli's own nested
submodules come along but aren't used):

```bash
git submodule update --init --recursive
```
