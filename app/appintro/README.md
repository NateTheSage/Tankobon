# AppIntro (vendored)

Copy of [AppIntro/AppIntro](https://github.com/AppIntro/AppIntro) at tag `6.1.0`
(commit `384e17891f37ba6e2cf37ed407afa3c69ab106b8`), Apache License 2.0 (see `LICENSE`).

Upstream only publishes it through JitPack, which builds artifacts on demand from GitHub. Tankobon
builds it from these sources instead. `src/main` is the library module's `src/main` at that tag,
except that `AndroidManifest.xml` no longer has a `package` attribute (current Android Gradle
plugins require the `namespace` in `build.gradle` instead). Tests were left out. `build.gradle` is
new and uses the app's versions of the AndroidX dependencies.

The compiled library has the same named classes as the JitPack AAR the app used before; only
compiler-generated lambda classes differ, since a newer Kotlin compiler builds it.
