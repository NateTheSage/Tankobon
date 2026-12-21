package me.devsaki.hentoid.util

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PinHelperTest {

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
        PinHelper.clearPin()
    }

    @Test
    fun `the PIN is stored hashed and salted`() {
        PinHelper.setPin("1234")
        val stored1 = Settings.appLockPin
        assertTrue(PinHelper.isHashed(stored1))
        assertFalse(stored1.contains("1234"))
        PinHelper.setPin("1234")
        assertNotEquals(stored1, Settings.appLockPin) // New salt
        assertEquals(PinHelper.Check.Ok, PinHelper.check("1234"))
        assertEquals(PinHelper.Check.Wrong, PinHelper.check("4321"))
    }

    @Test
    fun `a legacy plain text PIN is upgraded`() {
        Settings.appLockPin = "2580"
        assertEquals(PinHelper.Check.Wrong, PinHelper.check("0000"))
        assertEquals(PinHelper.Check.Ok, PinHelper.check("2580"))
        assertTrue(PinHelper.isHashed(Settings.appLockPin))
        assertEquals(PinHelper.Check.Ok, PinHelper.check("2580"))

        Settings.appLockPin = "1111"
        PinHelper.migrateLegacyPin()
        assertTrue(PinHelper.isHashed(Settings.appLockPin))
        assertEquals(PinHelper.Check.Ok, PinHelper.check("1111"))
    }

    @Test
    fun `no PIN never unlocks`() {
        assertEquals(PinHelper.Check.Wrong, PinHelper.check(""))
    }

    @Test
    fun `failed attempts lock the PIN pad for longer and longer`() {
        PinHelper.setPin("1234")
        val t0 = 1_000_000_000L
        repeat(4) { assertEquals(PinHelper.Check.Wrong, PinHelper.check("0000", t0)) }
        // 5th failure : 30 s
        assertEquals(PinHelper.Check.LockedOut(30), PinHelper.check("0000", t0))
        // Even the right PIN is refused during the lockout
        assertEquals(PinHelper.Check.LockedOut(20), PinHelper.check("1234", t0 + 10_000))
        // 6th failure after the lockout : 60 s
        assertEquals(PinHelper.Check.LockedOut(60), PinHelper.check("0000", t0 + 31_000))
        // Setting the clock back doesn't help
        assertTrue(PinHelper.check("1234", t0 - 1_000_000) is PinHelper.Check.LockedOut)
        // The right PIN after the lockout resets the counter
        assertEquals(PinHelper.Check.Ok, PinHelper.check("1234", t0 + 10_000_000))
        assertEquals(0, Settings.pinFailedAttempts)
        // Capped at 1 hour
        assertEquals(3_600_000L, PinHelper.lockoutDurationMs(40))
    }

    @Test
    fun `the PIN and device-specific state are never exported nor imported`() {
        PinHelper.setPin("1234")
        Settings.legacyDbPendingLocations = "PRIMARY_1"
        val exported = Settings.extractPortableInformation()
        assertFalse(exported.containsKey("pref_app_lock"))
        assertFalse(exported.containsKey("tankobon_legacy_db_pending"))
        assertFalse(exported.containsKey("tankobon_pin_failed_attempts"))

        val stored = Settings.appLockPin
        Settings.importInformation(
            mapOf("pref_app_lock" to "0000", "tankobon_legacy_db_pending" to "EXTERNAL")
        )
        assertEquals(stored, Settings.appLockPin)
        assertEquals("PRIMARY_1", Settings.legacyDbPendingLocations)
        Settings.legacyDbPendingLocations = ""
    }
}
