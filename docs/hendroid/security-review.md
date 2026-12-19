# Security review

Static review of the Hendroid code base (upstream Hentoid 1.23.10 plus the Hendroid branches up to
`hendroid/reimport-prompt`). It covers the manifest, entry points, WebView, network, file and
archive handling, app lock, the new SQL layer and the dependencies, including the native
libraries actually packaged in the APK.

**Not done:** no dynamic testing, fuzzing or on-device checks. Findings marked *verify* need a
device to confirm.

All findings below come from upstream Hentoid; none were introduced by the Hendroid changes.

## Threat model in one paragraph

The app downloads and parses **untrusted content from adult sites**, which are heavy on ads and
third-party scripts: HTML, JSON, images in many formats, archives and PDFs. Much of that parsing
runs in **native code**: 7-Zip, libavif/dav1d/libaom, libheif/libde265 and libjxl. A memory-safety
bug in a decoder can be triggered by a malicious file, ad or network attacker. The other main
asset is **privacy**: what is in the user's library and what they browse.

## Summary

| # | Severity | Finding | Effort |
|---|---|---|---|
| 1 | High | 7-Zip 16.02 (2016) parses untrusted archives | Medium–high |
| 2 | High | Outdated libavif; cleartext traffic allowed app-wide feeds decoders | Low–medium |
| 3 | Medium | Browser downloads and opens files without confirmation | Low |
| 4 | Medium | JavaScript bridges exposed to every frame, including ad iframes | Medium |
| 5 | Medium | App lock: weak PIN handling, probable bypass, incomplete recents protection | Medium |
| 6 | Medium | E-Hentai API called over `http://` | Trivial |
| 7 | Medium | Supply chain: 18 JitPack artifacts, no dependency verification | Low–medium |
| 8 | Low | FileProvider shares the whole filesystem (`root-path`) | Low |
| 9 | Low | Archive extraction keeps an unfiltered extension from the archive | Trivial |
| 10 | Low | JS built by string interpolation of a link URL | Trivial |
| 11 | Low | "Restricted domain" check uses `contains()` | Trivial |
| 12 | Low | No `dataExtractionRules`: device-to-device transfer still copies app data | Trivial |
| 13 | Low | Import logs and the LRR API key handling leak information | Low |
| 14 | Low | Other dependency updates (iText, Bouncy Castle) | Low |

## Status

The fixes below are on `hendroid/main` (most were made on `hendroid/security-fixes`, one commit
per step of the suggested order, then merged). They were built and unit-tested, but **not
tested on a device**.

| # | Status | What was done |
|---|---|---|
| 1 | Fixed | 7-Zip-JBinding replaced with libarchive 3.8.8 ([archive-backend.md](archive-backend.md)). Only ZIP, 7z, RAR 4 and RAR 5 are enabled, with no compression filters. Tested against real archives with a host build of the binding. |
| 2 | Fixed | avif-coder 2.2.1 from Maven Central (libheif 1.21.2) and libavif 1.3.0 for APNG4Android. jxl-coder 2.6.1 is already the latest release. The app's own HTTP client upgrades `http://` to `https://` (except local hosts and the LRR server) and refuses any cleartext left over; Coil uses that client. The WebView still allows cleartext, which sites need. |
| 3 | Fixed | Asks before downloading and opening a torrent, and before an archive download the user didn't tap for (`hasGesture()`). |
| 4 | Fixed | All bridges are `WebMessageListener`s limited to the site's own HTTPS origins, and subframe messages are ignored. The fetch and XHR hooks wait for the app to acknowledge before sending, as before. |
| 5 | Fixed | PBKDF2 PIN hash (legacy PINs migrated), lockout with increasing delay after 5 failures, every activity checks the lock (so every entry point does), recents protection app-wide. PIN and storage settings are left out of settings export. Encrypting the data at rest is not done. |
| 6 | Fixed | `https://api.e-hentai.org/`. |
| 7 | Fixed | Gradle dependency verification (SHA-256) for every artifact the build uses, and no JitPack at all. AppIntro and SearchPreference are vendored, jpegli-coder is built from source (jpegli, Highway and libjpeg-turbo headers as pinned submodules, in place of prebuilt static libraries), Badge is replaced with a small span, and java-aes-crypto went with the move to androidx.biometric ([supply-chain.md](supply-chain.md)). |
| 8 | Fixed | `root-path` entries removed from `file_paths.xml`. |
| 9 | Fixed | `safeExtension()`: `[a-z0-9]{1,5}`, else `bin`. |
| 10 | Fixed | `JSONObject.quote(url)`. |
| 11 | Fixed | Exact domain or subdomain match. |
| 12 | Fixed | `dataExtractionRules` exclude everything from cloud backup and device transfer. |
| 13 | Fixed | `FLAG_IMMUTABLE` on every API level. Logs go to the app's private storage (`files/logs`, newest 30 kept), are opened and shared through the FileProvider, and About → Share logs sends them all. The LRR API key is encrypted with an Android Keystore key (AES-GCM, `SecretStore`), typed hidden, no longer shown as the setting's summary, and left out of settings export and import. Saving an `http://` LRR address outside the local network shows a warning. Logs that earlier versions wrote to the storage folder are left there. |
| 14 | Fixed | iText 9.8.2 (only kernel, layout, io and the Bouncy Castle adapter; Jackson excluded) and Bouncy Castle 1.87. AGPL-3.0 accepted. The adapter stays, so AES-encrypted PDFs still import (`PdfManagerTest`). |

Not done, by choice: encrypting the library at rest (#5). The books themselves are plain files
in the folder the user picked, so encrypting only the database would protect little.

To check on a device first:
- **HTTPS upgrade:** sites whose image CDN only serves `http://` will now fail to load or download.
  Add those hosts to an exception list if any turn up.
- **App lock:** a locked app redirects to the PIN screen from `BaseActivity.onCreate`, after the
  subclass's `onCreate` has started. Check screens that do heavy work there.
- **Archives:** large solid RAR/7z files (start-up time), and documents from providers that can't
  seek.
- **Logs and LRR key:** open and share an import log from the completion snackbar, share logs
  from About, and set, edit and use an LRR API key (also after updating from a build that stored
  it in plain).
- **Bridges:** nhentai and Pixiv book marking, Pixiv's custom CSS, Luscious, Manhwa18 and
  DeviantArt pages, browsing through a proxy or DNS over HTTPS, and Hentai2Read and Mangago
  downloads (the background parser).

## Findings

### 1. 7-Zip 16.02 parses untrusted archives (High)

`com.github.omicronapps:7-Zip-JBinding-4Android:Release-16.02-2.03` bundles 7-Zip **16.02**. The
`lib7-Zip-JBinding.so` in the APK reports `16.02` and contains the RAR, RAR5 and PPMd handlers.
7-Zip has fixed memory-corruption bugs in exactly those parts since then, for example
CVE-2018-5996 and CVE-2018-10115 (RAR, code execution) and CVE-2023-31102 (PPMd).

Archives reach it from three places:
- user imports
- downloads from sites
- the in-app browser, which **automatically queues** a navigation to an archive URL as a download (see #3)

The binding is unmaintained.

**Fix:** build 7-Zip-JBinding ourselves against current 7-Zip (25.x); we already build native code
for the AI upscaler. Alternatively, move to a maintained libarchive binding. Either way, enable
only the formats the app needs (zip/cbz, rar/cbr, 7z/cb7).

### 2. Outdated image decoders, and decoder input over cleartext (High)

From the packaged `.so` files:

| Library | Version in APK | Note |
|---|---|---|
| libavif (avif-coder 2.1.4) | **1.1.1** | Integer overflows fixed in 1.3.0 (CVE-2025-48174, CVE-2025-48175) |
| libaom | 3.10.0 | Not the latest; update along with libavif |
| dav1d | 1.5.1 | Current |
| libheif / libde265 | 1.20.1 / 1.0.16 | Fairly recent; libde265 has a long CVE history, so keep it updated |
| libjxl (jxl-coder 2.6.1) | n/a | Version not exposed; update with jxl-coder |

APNG4Android also ships its own AVIF path.

`android:usesCleartextTraffic="true"` is set for the whole app. Any image a site serves over
`http://` can be swapped by a network attacker and fed to these decoders.

**Fix:** update avif-coder and jxl-coder; this is also one of the open F-Droid questions about
JitPack. Add a `network_security_config` that denies cleartext by default. The LANraragi server
(usually `http://` on the local network) is the real need for cleartext, and a network security
config can only allow cleartext per domain. Options: allow cleartext only for the configured LRR
host, or call LRR through a client that allows it explicitly.

### 3. Drive-by downloads in the in-app browser (Medium)

`CustomWebViewClient.shouldOverrideUrlLoadingInternal`:
- any navigation to a URL ending in `.torrent` downloads the file and **opens it in another app
  without asking**
- a main-frame navigation to a URL that looks like an archive or PDF is queued as a download
  without asking, and the file then goes through 7-Zip or iText (see #1)

A redirect from an ad is enough to trigger either.

**Fix:** ask before acting, and only on navigations the user started (`request.hasGesture()`).

### 4. JavaScript bridges available to every frame (Medium)

`addJavascriptInterface` exposes objects to **every frame on every origin** loaded in the WebView,
including third-party ad iframes:
- `nhJsInterface.isMarkable(id)` and `pixivJsInterface.isMarkable(id)` answer whether a gallery ID
  is downloaded, merged or queued. Any script can enumerate IDs and learn the user's library.
- `fetchHandler`, `fetchResponseHandler` and `xhrHandler` accept arbitrary URLs and bodies from
  any frame and feed the app's parsers.
- `WysiwygBackgroundWebView` exposes `ha()` and `onLoaded()`.

**Fix:** move to `WebViewCompat.addWebMessageListener` with `allowedOriginRules` set to the site's
own origins (androidx.webkit 1.17 is already a dependency). At minimum, drop calls whose page
origin isn't the expected site.

### 5. App lock (Medium)

The app lock works as a privacy screen, not as protection for the data. Books are stored
unencrypted in shared storage, where any app with storage access can read them. Within that scope:
- **PIN storage:** the 4-digit PIN is stored in plain text in SharedPreferences (`pref_app_lock`)
  and compared with `==`.
- **No rate limiting:** unlimited attempts with no delay, so all 10,000 PINs can be tried by hand
  or with automation.
- **Probable bypass** (*verify*): the exported `TextIntentActivity` (`PROCESS_TEXT`, numeric text)
  calls `launchBrowserFor()`, which, unlike `viewContentGalleryPage(..., wrapPin = true)`, isn't
  wrapped by `UnlockActivity`. `BaseActivity` only checks the lock in `onRestart()`, so a fresh
  activity opened this way while locked shows no PIN prompt.
- **Lock off by default:** "lock on app restore" defaults to `false`.
- **Recents:** `FLAG_SECURE` is only set in the reader, duplicate detector and transform screens.
  The library, with its cover thumbnails, appears in the recents screen and in screenshots.

**Fix:**
- Store a salted hash of the PIN (PBKDF2 or Argon2) and compare in constant time.
- Add an increasing delay after failed attempts.
- Wrap every exported entry point with `UnlockActivity`, and check the lock in `onStart` / `onResume`.
- Apply `FLAG_SECURE` (or `setRecentsScreenshotEnabled(false)`) app-wide when the user hides the
  app from recents.
- Longer term: an option to encrypt the database and the app's private files.

### 6. E-Hentai API over cleartext (Medium, privacy)

`EHentaiServer.EHENTAI_URL = "http://e-hentai.org/"`. Gallery metadata requests carry the IDs of
galleries the user looks at or downloads, readable by anyone on the network path.

**Fix:** `https://api.e-hentai.org/` or `https://e-hentai.org/`. A one-line change; test it once.

### 7. Supply chain (Medium)

- 18 artifacts come from **JitPack**, which builds from GitHub on request. Tags can be moved and
  nothing is pinned: 7-Zip-JBinding, avif-coder, jpegli-coder, APNG4Android, AppIntro, the skydoves
  libraries, SearchPreference, and others.
- On this branch, `dev.skomlach:biometric` still pulls `com.github.tozny:java-aes-crypto` from
  JitPack. The `hendroid/biometric-androidx` branch removes both.
- There is no `gradle/verification-metadata.xml`.

**Fix:** turn on Gradle dependency verification (checksums), which F-Droid builds also benefit
from. Replace or vendor JitPack libraries over time; native ones (7-Zip, avif, jpegli) first,
since they are the riskiest.

### 8. FileProvider shares too much (Low)

`res/xml/file_paths.xml` declares `<root-path path=".">`, `/storage/` and the whole external
storage. The provider isn't exported, so a URI only leaks if the app grants one. Still, any bug
that grants a URI for an attacker-chosen path would expose the whole filesystem, the app's
private database included.

**Fix:** keep only the folders the two `getUriForFile` call sites use, typically the cache folder.

### 9. Archive extraction keeps an unfiltered extension (Low)

`ContentHelper` extracts pages to `"${id}.${getExtension(entryPath)}"`. `getExtension()` returns
everything after the last dot of a path that comes from the archive, `/` and `..` included.
Exploiting it would need an existing folder with the right name, so it's unlikely, but the fix is
easy.

**Fix:** keep only `[a-z0-9]{1,5}` and fall back to the MIME type's extension. Also reject entry
names containing `..` in the selective-extraction path.

### 10. JS built by string interpolation (Low)

`BaseBrowserActivity.browserFetch()` runs `fetch("$url")` in the **main frame**, where `url` is a
long-pressed link that may come from an ad iframe. URL normalisation probably prevents breaking
out of the quotes, but nothing guarantees it.

**Fix:** `JSONObject.quote(url)`.

### 11. Restricted-domain check (Low)

`isOutsideRestrictedDomains` uses `host.contains(s)`, so `nhentai.net.evil.example` counts as
in-domain.

**Fix:** match `host == s || host.endsWith(".$s")`.

### 12. Device-to-device transfer (Low)

`allowBackup="false"` without `dataExtractionRules`. For apps targeting Android 12+, that turns
off cloud backup, but device-to-device transfer still copies app data: database, PIN, cookies.

**Fix:** add `android:dataExtractionRules` that exclude everything, or at least the database and
the shared preferences.

### 13. Information leaks (Low)

- Import logs (`writeLog`) go to the user's storage folder, where other apps can read them. They
  list titles and paths.
- The LANraragi API key is stored in plain text in preferences and sent over `http://` when the
  server isn't HTTPS. Say so in the LRR settings.
- `PendingIntent`s are mutable on API 26–30. They're explicit intents, so the risk is minor; use
  `FLAG_IMMUTABLE` on every API level.

### 14. Other dependencies (Low)

- iText **8.0.5** and Bouncy Castle **1.78** parse imported PDFs. Update to iText 9.x and the
  latest Bouncy Castle.
- The Bouncy Castle adapter is only needed for encrypted or signed PDFs; drop it if encrypted
  PDFs don't have to be supported.
- OkHttp 5.5, jsoup 1.22, Conscrypt 2.7 and commons-text 1.15 are current.

## Already better than upstream (Hendroid branches)

- No Firebase Analytics or Crashlytics, and no self-updater: no APK downloads or installs, and no
  `REQUEST_INSTALL_PACKAGES`.
- No closed-source ObjectBox native library.
- New SQL layer: user values are always bound parameters. Only numeric IDs and fixed column names
  are inlined; checked by grep and covered by tests.
- Release builds: `debuggable false`, R8 on, WebView debugging only in debug builds.

## Suggested order

1. **Quick fixes, one branch:** #6, #9, #10, #11, #12, the `FLAG_IMMUTABLE` part of #13, and
   confirming in #3 (2–3 hours).
2. **App lock:** #5 (PIN hashing, backoff, entry-point wrapping, `FLAG_SECURE`).
3. **Decoders:** update avif-coder and jxl-coder (#2), plus the cleartext policy.
4. **7-Zip:** rebuild against 25.x or replace (#1). The largest item, and the highest risk.
5. **JS bridges:** origin-restricted message listeners (#4).
6. **Supply chain:** dependency verification, then reduce JitPack use (#7).
