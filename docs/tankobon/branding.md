# Branding

**Name:** Tankobon, from *tankōbon* (単行本), a collected volume: loose chapters bound into
one book, which is what the app does with a collection. It's also a name that doesn't say
what the app holds, on a home screen or in the app switcher.

**Slogan:** *Every page, bound and kept.*

**Store summary** (`fastlane/metadata/android/en-US/short_description.txt`, 80 characters at
most): "Every page, bound and kept: a private, offline manga and doujinshi library".

## Icon

Four book spines whose backs form a heart, in the style of the original Hendroid icon:
flat white on Hendroid's purple, with a long diagonal shadow. Each spine has thin double
rules near its top and bottom.

| | Colour |
|---|---|
| Background | `#470047` (`@color/app_launcher_background`, Hendroid's purple) |
| Long shadow | `#2B002B` |
| Spines | `#FFFFFF` |
| Rules on the spines | `#743474` (the accent of Hendroid's heart) |

The drawing is [branding/heart.py](branding/heart.py) (a 24 × 24 grid: heart size, tilt,
number of spines, gap, shadow length); [branding/emit.py](branding/emit.py) writes every
icon file from it:

| File | What |
|---|---|
| `res/drawable/app_launcher_foreground.xml` | Adaptive launcher icon foreground, with the shadow (inside the 66 dp safe zone) |
| `res/drawable/app_launcher_monochrome.xml` | Themed-icon layer (Android 13+): the spines only, rules cut out |
| `res/mipmap-*/app_launcher*.png` | Square and round PNGs for launchers and stores that don't read adaptive icons |
| `res/drawable/ic_logo.xml` | In-app logo (splash, About, intro) |
| `res/drawable/ic_app.xml` | White silhouette: notifications and small in-app icons |
| `res/values/ic_launcher_background.xml` | The background colour |
| `fastlane/metadata/android/en-US/images/icon.png` | 512 px store icon |

To change the icon, edit `heart.py`, then regenerate everything from the repository root
(needs Python 3 with Pillow):

```bash
python3 -I docs/tankobon/branding/emit.py app/src/main/res fastlane/metadata/android/en-US/images
```

With `-Ptankobon.screenshots=true`, `ScreenshotTest.icons` draws the generated drawables as
Android renders them, to `app/build/screenshots/icons.png`.

## Package ID

`io.github.natethesage.tankobon` (`.debug` for debug builds), in `app/build.gradle`. It's the only place that
names the package: the FileProvider authorities derive from it. F-Droid accepts an
`io.github.<user>` ID while the code is hosted at github.com/<user>. It can't change after
the first public release. Earlier builds used the original Hendroid's
`org.nonononoki.hendroid`; those test installs are a different app to Android.

## Credits

The About screen and the README credit Hentoid (Cesar Arasaki and its maintainers) and
Hendroid (Nonononoki). Issues go to Tankobon, not to either project.

## The app's name in upstream strings

Strings Tankobon adds live in `strings_tankobon.xml`. Upstream strings that name the app
are changed in place, in every language ("Hentoid" → "Tankobon"), so expect small
conflicts on them when merging Hentoid. These are left as they were:

- strings nothing shows any more (`about1`, `personalDataStatement1`/`2`,
  `about_app_version`, `pref_analytics_preference_summary_on`, `slide_01_header`/`_text`)
- `log_api29_migration`, which names a real Hentoid version
- the folder name `.Hentoid` (`DEFAULT_PRIMARY_FOLDER`), which libraries already on disk use

## Pictures

Everything shown of the app is made from `StoreScreenshotTest`: a made-up library whose
titles, artists, covers and pages the test draws itself. No picture holds explicit content
or anybody else's work. Keep it that way: F-Droid's forum objected to Hendroid's explicit
screenshots.

| Picture | Where | Used by |
|---|---|---|
| Screenshots (5) | `fastlane/metadata/android/en-US/images/phoneScreenshots/` | F-Droid listing |
| Feature graphic (1024 × 500) | `fastlane/metadata/android/en-US/images/featureGraphic.png` | F-Droid listing banner |
| Hero (2000 × 1000) | `docs/tankobon/branding/images/hero.png` | Top of the README |
| Feature panels (1000 × 1500) | `docs/tankobon/branding/images/feature-*.png` | README "Features" |

[branding/glory.py](branding/glory.py) builds the hero, the feature graphic and the
panels from the screenshots: Hendroid's purple, the long-shadow stripe, a plain phone frame
with the status bar Robolectric doesn't draw, Caladea for headings and Carlito for text.
To redo them all after a UI change (needs Pillow and the two fonts, packaged as
`fonts-crosextra-caladea` and `fonts-crosextra-carlito`):

```bash
./gradlew :app:testDebugUnitTest --tests '*StoreScreenshotTest*' -Ptankobon.storeScreenshots=true --rerun
```

```bash
python3 -I docs/tankobon/branding/glory.py app/build/store-screenshots fastlane/metadata/android/en-US/images/icon.png docs/tankobon/branding/images
```

Then move `docs/tankobon/branding/images/featureGraphic.png` to
`fastlane/metadata/android/en-US/images/`, and copy the screenshots to `phoneScreenshots/`.
Look at every picture before committing.
