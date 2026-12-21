package me.devsaki.hentoid.util

import me.devsaki.hentoid.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tankobon : versionCode = upstream Hentoid versionCode × 100 + Tankobon revision
 */
@RunWith(RobolectricTestRunner::class)
class UpstreamVersionCodeTest {

    @Test
    fun `new-scheme codes give the upstream code`() {
        assertEquals(979, Settings.upstreamVersionCode(97901))
        assertEquals(979, Settings.upstreamVersionCode(97999))
        assertEquals(1000, Settings.upstreamVersionCode(100001))
    }

    @Test
    fun `codes stored by earlier builds are kept`() {
        assertEquals(979, Settings.upstreamVersionCode(979)) // Hendroid before the scheme
        assertEquals(202, Settings.upstreamVersionCode(202)) // original Hendroid 1.16.9
    }

    @Test
    fun `this build follows the scheme`() {
        assertTrue(BuildConfig.VERSION_CODE > 202)
        val upstream = Settings.upstreamVersionCode(BuildConfig.VERSION_CODE)
        assertTrue(upstream >= 979)
        assertTrue(BuildConfig.VERSION_CODE % 100 in 1..99)
        assertTrue(BuildConfig.VERSION_NAME.contains("-t${BuildConfig.VERSION_CODE % 100}"))
    }
}
