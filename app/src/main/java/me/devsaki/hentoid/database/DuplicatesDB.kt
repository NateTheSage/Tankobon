package me.devsaki.hentoid.database

import androidx.room.Room
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.database.domains.DuplicateEntry
import me.devsaki.hentoid.database.room.DuplicatesDatabase

/**
 * Separate database holding the results of the duplicate detector
 */
object DuplicatesDB {
    @Volatile
    private var instance: DuplicatesDatabase? = null

    val db: DuplicatesDatabase
        get() = instance ?: synchronized(this) {
            instance ?: MainThreadQueryLogger.install(
                Room.databaseBuilder(
                    HentoidApp.getInstance().applicationContext,
                    DuplicatesDatabase::class.java,
                    DuplicatesDatabase.NAME
                )
            ).allowMainThreadQueries().build().also { instance = it }
        }

    private val ENTRY = Table("duplicate_entry", "id") { db.dao().entries(it) }

    fun cleanup() {
        // Nothing to do; ObjectBox needed to release thread resources
    }

    fun tearDown() {
        synchronized(this) {
            instance?.close()
            instance = null
            HentoidApp.getInstance().applicationContext.deleteDatabase(DuplicatesDatabase.NAME)
        }
    }

    fun selectEntries(): List<DuplicateEntry> {
        return Query(ENTRY, orderBy = "referenceSize DESC, id").find()
    }

    /**
     * Notifies observers each time the entries change
     */
    fun selectEntriesLive(): QueryLiveData<DuplicateEntry> {
        return QueryLiveData(Query(ENTRY, orderBy = "referenceSize DESC, id"), db)
    }

    fun insertEntries(entry: List<DuplicateEntry>) {
        db.dao().insert(entry)
    }

    fun delete(entry: DuplicateEntry) {
        db.runInTransaction {
            db.openHelper.writableDatabase.execSQL(
                "DELETE FROM duplicate_entry WHERE id = ?",
                arrayOf<Any?>(entry.id)
            )
        }
    }

    fun clearEntries() {
        db.runInTransaction {
            db.openHelper.writableDatabase.execSQL("DELETE FROM duplicate_entry")
        }
    }
}
