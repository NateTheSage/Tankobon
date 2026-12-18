# Archive backend: libarchive instead of 7-Zip-JBinding

Upstream Hentoid opens 7z and RAR archives, and extracts from ZIP archives, through
`com.github.omicronapps:7-Zip-JBinding-4Android:Release-16.02-2.03`. Its native code is
7-Zip **16.02** (2016). 7-Zip has since fixed memory-corruption bugs in the RAR, RAR5 and
PPMd code it ships, and every archive the app opens comes from the internet (security
review, finding #1). The binding is also built from JitPack, with no pinned checksum.

Hendroid uses **libarchive** instead:
[`me.zhanghai.android.libarchive:library:1.1.7`](https://github.com/zhanghai/libarchive-android),
from Maven Central. The binding is Apache-2.0, libarchive itself is BSD-2-Clause, and Material
Files uses the same binding. It bundles libarchive 3.8.8 (2025) with liblzma and libzstd.

## What changed

Everything is in `app/src/main/java/me/devsaki/hentoid/util/file/ArchiveHelper.kt`. Its public
functions keep their signatures, so no caller changed:

| Function | Before | Now |
|---|---|---|
| `getArchiveEntries` | ZIP: the app's `ZipReader`; others: 7-Zip | ZIP: `ZipReader` (unchanged); others: libarchive |
| `isArchiveEncrypted` | 7-Zip archive/entry property | libarchive: any entry flagged encrypted, or an "encrypted" open/header error (7z with encrypted headers) |
| `extractArchiveEntries*` | 7-Zip, by entry index | libarchive, one pass over the entries |

- **Only the four formats the app opens are enabled:** ZIP (seekable reader), 7z, RAR 4 and
  RAR 5. They are chosen from the header signature the app already checks. No compression
  filter (gzip, bzip2, xz…) is enabled, so less native code can be reached from a file.
- **Reading** goes through a `FileChannel` on the `ParcelFileDescriptor`. It uses real seeks,
  where the old stream reopened the file to seek backwards.
- **Entry names.** libarchive gives a UTF-8 name when the archive declares one, otherwise the
  raw bytes. A ZIP is listed by `ZipReader`, which reads undeclared names as ISO-8859-1, so
  requested entries are matched against each decoding: declared UTF-8, raw bytes as UTF-8, and
  raw bytes as ISO-8859-1. The match ignores case, as before.
- **Folders** are skipped, as before; only regular files are written.
- **Duplicate targets:** one archive entry can be requested under several target names. Its data
  can only be read once per pass, so the archive is reopened and wound forward to the entry.
- **Early stop:** selective extraction stops reading once every requested entry is out.
- **`onComplete`** is now called after every pass that finishes, including one where a
  requested entry was missing. Before, it was only called when all requested entries had been
  found. The reader's `onExtractionComplete` and the blocking variant both handle that.
- **Interruption** throws an `InterruptedIOException`, an `IOException`, as before.

`compileSdk` is now **37.2** in `app` and `app/customssiv`, because libarchive-android 1.1.7
declares that minimum in its AAR metadata. This changes only the API surface the code compiles
against. `targetSdk` and `minSdk` are unchanged.

Removed: the 7-Zip-JBinding dependency, `.proguard/proguard-7zip.pro`, its entry in
`aboutlibraries.json` and the LGPL licence text that came with it. Added: the libarchive-android
entry. The AAR ships its own keep rule.

## Not supported, same as before

- Extracting encrypted archives. 7-Zip-JBinding could not do it without a password callback the
  app never supplied. libarchive could take a passphrase, but the app has no UI for one.
- Multi-volume archives.

## Tests

`app/src/test/java/me/devsaki/hentoid/util/file/ArchiveHelperTest.kt` runs the real helper
functions under Robolectric against small archives in `app/src/test/resources/archives/`:

- `plain.zip`, `plain.7z`: listing, selective extraction (case-insensitive, renamed), extract-all
  to a flat folder, one entry under two names
- `sjis.zip`: an undeclared Shift_JIS name listed by `ZipReader` and then extracted by
  libarchive
- `rar4.rar`, `rar5.rar`: listing and extraction. These two come from libarchive's own test
  suite (BSD-2-Clause).
- `encrypted.zip` (ZipCrypto), `encrypted_header.7z`, `rar5_encrypted.rar` (from libarchive's
  test suite): detected as encrypted
- interruption: stops, writes nothing

libarchive is native code, and the Android `.so` files can't load on the JVM that runs unit
tests. The tests are **skipped** unless a host build of `libarchive-jni` is supplied:

```bash
JAVA_HOME=/path/to/jdk docs/hendroid/build-host-libarchive.sh /tmp/libarchive-host
```

```bash
./gradlew :app:testDebugUnitTest --tests '*ArchiveHelperTest*' -Phendroid.libarchiveHostDir=/tmp/libarchive-host/hostlib
```

The script builds the same libarchive commit, with the same patch, that libarchive-android
1.1.7 uses, and compiles the binding's JNI glue against it. All 8 tests pass that way.

## Still to check on a device

- Large CBR/CB7 files from real sources. Solid 7z and solid RAR are read sequentially, as
  libarchive must. Check reader start-up time on big solid archives.
- SAF document providers whose descriptors aren't seekable (rare; local storage is seekable).
  The ZIP and 7z readers need seeks.
