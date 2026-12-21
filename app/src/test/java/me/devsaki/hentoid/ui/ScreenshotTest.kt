package me.devsaki.hentoid.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import me.devsaki.hentoid.activities.settings.SettingsActivity
import me.devsaki.hentoid.activities.settings.SettingsPinActivity
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.fragments.settings.SettingsFragment
import me.devsaki.hentoid.util.PinHelper
import me.devsaki.hentoid.util.Settings
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Tankobon : renders screens to PNG files on a large phone, to check layouts without a device.
 * Off by default; run with -Ptankobon.screenshots=true, the pictures go to app/build/screenshots.
 * Robolectric draws no status or navigation bar, so these show the layout only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w448dp-h997dp-xxhdpi")
class ScreenshotTest : ScreenTestBase() {

    @Before
    fun onlyWhenAsked() {
        assumeTrue(System.getProperty("tankobon.screenshots") == "true")
    }

    private fun shot(name: String, activity: Activity) {
        settle()
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val folder = File("build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun settingsPrivacy() {
        launch<SettingsActivity>().use { scenario ->
            scenario.onActivity { activity ->
                val fm = activity.supportFragmentManager
                fm.fragments.filterIsInstance<SettingsFragment>().first()
                    .navigateToScreen(fm, "privacy")
                fm.executePendingTransactions()
                shot("settings_privacy", activity)
            }
        }
    }

    @Test
    fun icons() {
        // The icon drawables as Android draws them: launcher (masked), monochrome, logo, notification
        val size = 432
        val bitmap = Bitmap.createBitmap(size * 4, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.DKGRAY)
        val launcher = context.getDrawable(me.devsaki.hentoid.R.mipmap.app_launcher_round)!!
        launcher.setBounds(0, 0, size, size); launcher.draw(canvas)
        val mono = context.getDrawable(me.devsaki.hentoid.R.drawable.app_launcher_monochrome)!!
        mono.setBounds(size, 0, size * 2, size); mono.draw(canvas)
        val logo = context.getDrawable(me.devsaki.hentoid.R.drawable.ic_logo)!!
        logo.setBounds(size * 2, 0, size * 3, size); logo.draw(canvas)
        val small = context.getDrawable(me.devsaki.hentoid.R.drawable.ic_app)!!
        small.setBounds(size * 3 + 168, 168, size * 3 + 264, 264); small.draw(canvas)
        val folder = File("build/screenshots").apply { mkdirs() }
        File(folder, "icons.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun about() {
        launch<me.devsaki.hentoid.activities.AboutActivity>().use { scenario ->
            scenario.onActivity { shot("about", it) }
        }
    }

    @Test
    fun appLockOff() {
        launch<SettingsPinActivity>().use { scenario ->
            scenario.onActivity { shot("app_lock_off", it) }
        }
    }

    @Test
    fun appLockPin() {
        PinHelper.setPin("1234")
        Settings.lockType = 1
        Settings.lockOnAppRestore = true
        HentoidApp.setUnlocked(true)
        launch<SettingsPinActivity>().use { scenario ->
            scenario.onActivity { shot("app_lock_pin", it) }
        }
    }
}
