package me.devsaki.hentoid.database

import android.content.Context
import me.devsaki.hentoid.enums.StorageLocation
import me.devsaki.hentoid.util.Settings
import timber.log.Timber
import java.io.File

private const val OBJECTBOX_DIR = "objectbox"
private const val OBJECTBOX_DATA_FILE = "data.mdb"

private val REBUILDABLE_LOCATIONS = listOf(
    StorageLocation.PRIMARY_1,
    StorageLocation.PRIMARY_2,
    StorageLocation.EXTERNAL
)

/**
 * Earlier builds, like the original Hendroid, stored the library in ObjectBox, which has been
 * replaced by Room.
 * The ObjectBox files can't be read anymore (no more closed-source native library), so users
 * upgrading from an ObjectBox version start with an empty database and have to rebuild their
 * library from their storage folders, where the books and the backup JSON files
 * (groups, queue, bookmarks, renaming rules) still are.
 *
 * This object tracks which storage locations are still to be rebuilt:
 * - on first call, if the ObjectBox store is found, every configured location is marked as pending
 * - each successful import of a location removes it from the pending list
 * - the ObjectBox files are deleted once no location is pending anymore
 *
 * While PRIMARY_1 is pending, the backup JSON files it contains must not be overwritten
 * with the contents of the (still empty) database : see [isPrimaryJsonWriteBlocked]
 */
object LegacyDatabase {

    private fun legacyDir(context: Context) = File(context.filesDir, OBJECTBOX_DIR)

    private fun legacyStoreExists(context: Context): Boolean =
        legacyDir(context).walkTopDown().any { it.isFile && it.name == OBJECTBOX_DATA_FILE }

    /**
     * Size of the former ObjectBox files, in bytes
     */
    fun legacySizeBytes(context: Context): Long =
        legacyDir(context).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /**
     * Storage locations whose library still has to be rebuilt, in the order they should be
     * rebuilt; empty if nothing has to be done
     */
    @Synchronized
    fun pendingLocations(context: Context): List<StorageLocation> {
        if (!Settings.legacyDbChecked) {
            if (legacyStoreExists(context)) {
                val locations =
                    REBUILDABLE_LOCATIONS.filter { Settings.getStorageUri(it).isNotEmpty() }
                Timber.i("Legacy ObjectBox database found; locations to rebuild : $locations")
                setPending(locations)
                // Nothing to rebuild from : the old database is of no use anymore
                if (locations.isEmpty()) deleteLegacyStore(context)
            }
            Settings.legacyDbChecked = true
        }
        val pending = Settings.legacyDbPendingLocations
        if (pending.isEmpty()) return emptyList()
        return pending.split(",").mapNotNull { name ->
            StorageLocation.entries.firstOrNull { it.name == name }
        }
    }

    fun isRebuildPending(context: Context): Boolean = pendingLocations(context).isNotEmpty()

    /**
     * True if the backup JSON files of the primary location must not be written,
     * because they haven't been imported into the new database yet
     */
    fun isPrimaryJsonWriteBlocked(context: Context): Boolean {
        val result = pendingLocations(context).contains(StorageLocation.PRIMARY_1)
        if (result) Timber.i("Library rebuild pending : not overwriting backup JSON files")
        return result
    }

    /**
     * Signal that the library of the given location has been successfully (re)imported
     */
    @Synchronized
    fun onLocationRebuilt(context: Context, location: StorageLocation) {
        val pending = pendingLocations(context)
        if (!pending.contains(location)) return
        Timber.i("Library rebuilt for location $location")
        val remaining = pending - location
        setPending(remaining)
        if (remaining.isEmpty()) deleteLegacyStore(context)
    }

    /**
     * Give up rebuilding the library from the storage folders
     */
    @Synchronized
    fun abandonRebuild(context: Context) {
        Timber.i("Library rebuild abandoned")
        setPending(emptyList())
        deleteLegacyStore(context)
    }

    private fun setPending(locations: List<StorageLocation>) {
        Settings.legacyDbPendingLocations = locations.joinToString(",") { it.name }
    }

    private fun deleteLegacyStore(context: Context) {
        val dir = legacyDir(context)
        if (!dir.exists()) return
        if (dir.deleteRecursively()) Timber.i("Legacy ObjectBox database deleted")
        else Timber.w("Legacy ObjectBox database could not be deleted entirely")
    }
}
