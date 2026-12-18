package me.devsaki.hentoid.dao

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.devsaki.hentoid.database.LegacyDatabase
import me.devsaki.hentoid.database.CollectionDAO
import me.devsaki.hentoid.enums.StorageLocation
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.updateBookmarksJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
class LegacyDatabaseTest {

    private lateinit var context: Context
    private lateinit var legacyDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Settings.init(context)
        Settings.legacyDbChecked = false
        Settings.legacyDbPendingLocations = ""
        StorageLocation.entries.filter { it != StorageLocation.NONE }
            .forEach { Settings.setStorageUri(it, "") }
        legacyDir = File(context.filesDir, "objectbox")
        legacyDir.deleteRecursively()
    }

    private fun createLegacyStore() {
        val storeDir = File(legacyDir, "objectbox")
        storeDir.mkdirs()
        File(storeDir, "data.mdb").writeBytes(ByteArray(4096))
        File(storeDir, "lock.mdb").writeBytes(ByteArray(16))
    }

    @Test
    fun `fresh install has nothing to rebuild`() {
        assertTrue(LegacyDatabase.pendingLocations(context).isEmpty())
        assertFalse(LegacyDatabase.isPrimaryJsonWriteBlocked(context))
        assertTrue(Settings.legacyDbChecked)
    }

    @Test
    fun `upgrade rebuilds every configured location then deletes the old store`() {
        createLegacyStore()
        Settings.setStorageUri(StorageLocation.PRIMARY_1, "content://primary1")
        Settings.setStorageUri(StorageLocation.EXTERNAL, "content://external")

        assertEquals(
            listOf(StorageLocation.PRIMARY_1, StorageLocation.EXTERNAL),
            LegacyDatabase.pendingLocations(context)
        )
        assertEquals(4096L + 16L, LegacyDatabase.legacySizeBytes(context))
        assertTrue(LegacyDatabase.isPrimaryJsonWriteBlocked(context))

        // Locations configured later on don't count
        Settings.setStorageUri(StorageLocation.PRIMARY_2, "content://primary2")
        assertEquals(2, LegacyDatabase.pendingLocations(context).size)

        LegacyDatabase.onLocationRebuilt(context, StorageLocation.PRIMARY_1)
        assertEquals(listOf(StorageLocation.EXTERNAL), LegacyDatabase.pendingLocations(context))
        assertFalse(LegacyDatabase.isPrimaryJsonWriteBlocked(context))
        assertTrue(legacyDir.exists())

        // Rebuilding a location that isn't pending changes nothing
        LegacyDatabase.onLocationRebuilt(context, StorageLocation.PRIMARY_2)
        assertEquals(listOf(StorageLocation.EXTERNAL), LegacyDatabase.pendingLocations(context))

        LegacyDatabase.onLocationRebuilt(context, StorageLocation.EXTERNAL)
        assertTrue(LegacyDatabase.pendingLocations(context).isEmpty())
        assertFalse(legacyDir.exists())

        // Detection only happens once
        createLegacyStore()
        assertTrue(LegacyDatabase.pendingLocations(context).isEmpty())
    }

    @Test
    fun `old store without any storage folder is deleted right away`() {
        createLegacyStore()
        assertTrue(LegacyDatabase.pendingLocations(context).isEmpty())
        assertFalse(legacyDir.exists())
    }

    @Test
    fun `abandoning the rebuild unblocks the JSON files and deletes the old store`() {
        createLegacyStore()
        Settings.setStorageUri(StorageLocation.PRIMARY_1, "content://primary1")
        assertTrue(LegacyDatabase.isRebuildPending(context))
        LegacyDatabase.abandonRebuild(context)
        assertFalse(LegacyDatabase.isRebuildPending(context))
        assertFalse(legacyDir.exists())
    }

    @Test
    fun `backup JSON files aren't written while the rebuild is pending`() {
        createLegacyStore()
        Settings.setStorageUri(StorageLocation.PRIMARY_1, "content://primary1")
        // The DAO must not even be queried
        val untouchableDao = Proxy.newProxyInstance(
            CollectionDAO::class.java.classLoader, arrayOf(CollectionDAO::class.java)
        ) { _, method, _ -> throw AssertionError("DAO called : ${method.name}") } as CollectionDAO
        val written = runBlocking { updateBookmarksJson(context, untouchableDao) }
        assertFalse(written)
    }
}
