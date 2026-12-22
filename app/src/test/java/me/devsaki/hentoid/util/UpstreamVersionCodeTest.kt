package me.devsaki.hentoid.util

import androidx.test.core.app.ApplicationProvider
import me.devsaki.hentoid.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tankobon : the version is Tankobon's own (MAJOR.MINOR.PATCH); the Hentoid base it's built on
 * is kept apart, for upstream's settings migrations
 */
@RunWith(RobolectricTestRunner::class)
class UpstreamVersionCodeTest {

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `versionCode follows versionName`() {
        val (major, minor, patch) = BuildConfig.VERSION_NAME.removeSuffix("-DEBUG")
            .split('.').map { it.toInt() }
        assertTrue(minor in 0..99 && patch in 0..99)
        assertEquals(major * 10000 + minor * 100 + patch, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `the upstream base is a Hentoid release`() {
        assertTrue(BuildConfig.UPSTREAM_VERSION_CODE >= 979)
        assertTrue(BuildConfig.UPSTREAM_VERSION_NAME.matches(Regex("""\d+\.\d+\.\d+""")))
    }

    @Test
    fun `migrations run from the stored upstream base`() {
        Settings.lastKnownUpstreamVersionCode = 868
        assertEquals(868, Settings.upstreamVersionCodeToMigrateFrom())
    }

    @Test
    fun `an unknown upstream base runs no upstream migration`() {
        Settings.lastKnownUpstreamVersionCode = 0
        assertEquals(BuildConfig.UPSTREAM_VERSION_CODE, Settings.upstreamVersionCodeToMigrateFrom())
    }

    @Test
    fun `the stored base isn't exported with the settings`() {
        Settings.lastKnownUpstreamVersionCode = 979
        assertTrue(Settings.Key.LAST_KNOWN_UPSTREAM_VERSION_CODE !in Settings.extractPortableInformation().keys)
    }
}
