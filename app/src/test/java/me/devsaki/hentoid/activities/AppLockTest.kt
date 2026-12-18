package me.devsaki.hentoid.activities

import androidx.test.core.app.ApplicationProvider
import me.devsaki.hentoid.core.AppStartup
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.util.PinHelper
import me.devsaki.hentoid.util.Settings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AppLockTest {

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
        AppStartup.appKilled = false
        PinHelper.setPin("1234")
        Settings.lockType = 1
        HentoidApp.setUnlocked(false)
        HentoidApp.setLockInstant(0)
    }

    @After
    fun tearDown() {
        Settings.lockType = 0
        PinHelper.clearPin()
    }

    @Test
    fun `a screen opened while locked asks for the PIN first`() {
        val controller = Robolectric.buildActivity(AboutActivity::class.java).create()
        val activity = controller.get()
        assertTrue(activity.isFinishing)
        val next = shadowOf(activity).nextStartedActivity
        assertEquals(UnlockActivity::class.java.name, next.component?.className)
        @Suppress("DEPRECATION")
        val wrapped = next.getParcelableExtra<android.content.Intent>(UnlockActivity.EXTRA_INTENT)
        assertEquals(AboutActivity::class.java.name, wrapped?.component?.className)
    }

    @Test
    fun `a screen opened while unlocked shows directly`() {
        HentoidApp.setUnlocked(true)
        val activity = Robolectric.buildActivity(AboutActivity::class.java).create().get()
        assertFalse(activity.isFinishing)
        assertNull(shadowOf(activity).nextStartedActivity)
    }
}
