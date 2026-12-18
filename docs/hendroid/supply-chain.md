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

## JitPack

JitPack builds artifacts from GitHub on request, so a moved tag or a compromised build can
change what a version contains. In `build.gradle.kts`, JitPack is an `exclusiveContent`
repository: it can only serve the modules listed there, and those modules can only come from
it. Everything else comes from Google's Maven repository or Maven Central.

| Module | Why it's still on JitPack | Way out |
|---|---|---|
| `com.github.AppIntro:AppIntro` | Not on Maven Central | Vendor it, or write the few intro screens directly |
| `com.github.ByteHamster:SearchPreference` | Not on Maven Central | Vendor it, or move to Maven Central if upstream publishes there |
| `com.github.awxkee:jpegli-coder` | Not on Maven Central | Open question: keep it, vendor it, or use the platform JPEG encoder |
| `com.github.nekocode:Badge` | Not on Maven Central | Vendor it, or replace it with a Material badge |
| `com.github.tozny:java-aes-crypto` | Through `dev.skomlach:biometric` | Gone once the `hendroid/biometric-androidx` branch is in |

Until then, the checksums above pin exactly what JitPack served when the file was generated.
