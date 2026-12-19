package me.devsaki.hentoid.util

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Hendroid : the LRR API key is stored encrypted (security review #13)
 */
@RunWith(RobolectricTestRunner::class)
class SecretStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    private var key: SecretKey = newKey()

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Before
    fun setUp() {
        // Robolectric has no Android Keystore
        SecretStore.keyProvider = { key }
        SecretStore.clearCache()
        Settings.init(context)
        prefs.edit().clear().commit()
    }

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
        SecretStore.clearCache()
    }

    @Test
    fun `round trip, never stored in plain`() {
        Settings.lrrApiKey = "my-secret-key"
        val stored = prefs.getString(Settings.Key.LRR_API_KEY, "")!!
        assertTrue(SecretStore.isEncrypted(stored))
        assertFalse(stored.contains("my-secret-key"))
        SecretStore.clearCache()
        assertEquals("my-secret-key", Settings.lrrApiKey)
    }

    @Test
    fun `each encryption uses a new IV`() {
        assertNotEquals(SecretStore.encrypt("same"), SecretStore.encrypt("same"))
    }

    @Test
    fun `empty key stays empty`() {
        Settings.lrrApiKey = ""
        assertEquals("", prefs.getString(Settings.Key.LRR_API_KEY, null))
        assertEquals("", Settings.lrrApiKey)
    }

    @Test
    fun `plain key from an earlier version is read, then migrated`() {
        prefs.edit().putString(Settings.Key.LRR_API_KEY, "legacy-key").commit()
        assertEquals("legacy-key", Settings.lrrApiKey)
        Settings.migrateLrrApiKey()
        val stored = prefs.getString(Settings.Key.LRR_API_KEY, "")!!
        assertTrue(SecretStore.isEncrypted(stored))
        SecretStore.clearCache()
        assertEquals("legacy-key", Settings.lrrApiKey)
    }

    @Test
    fun `undecryptable value reads as empty`() {
        Settings.lrrApiKey = "my-secret-key"
        key = newKey() // e.g. the Keystore key is gone
        SecretStore.clearCache()
        assertEquals("", Settings.lrrApiKey)
    }

    @Test
    fun `tampered value reads as empty`() {
        val stored = SecretStore.encrypt("my-secret-key")
        val tampered = stored.dropLast(2) + if (stored.endsWith("AA")) "BB" else "AA"
        SecretStore.clearCache()
        assertEquals("", SecretStore.decrypt(tampered))
    }

    @Test
    fun `keystore failure keeps the key usable`() {
        SecretStore.keyProvider = { throw IllegalStateException("broken keystore") }
        Settings.lrrApiKey = "my-secret-key"
        assertEquals("my-secret-key", Settings.lrrApiKey)
    }

    @Test
    fun `key is left out of settings exports and imports`() {
        Settings.lrrApiKey = "my-secret-key"
        assertFalse(Settings.extractPortableInformation().containsKey(Settings.Key.LRR_API_KEY))
        Settings.importInformation(mapOf(Settings.Key.LRR_API_KEY to "imported"))
        assertEquals("my-secret-key", Settings.lrrApiKey)
    }
}
