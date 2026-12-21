package me.devsaki.hentoid.database

import android.os.Looper
import androidx.room.RoomDatabase
import me.devsaki.hentoid.BuildConfig
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.util.LogEntry
import me.devsaki.hentoid.util.LogInfo
import me.devsaki.hentoid.util.writeLog
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Tankobon : debug builds log the places that query the database on the main thread.
 *
 * The databases still allow main-thread queries: entities load their relations lazily
 * ([me.devsaki.hentoid.database.relation.ToMany], [me.devsaki.hentoid.database.relation.ToOne]),
 * as they did with ObjectBox, and the UI reads those relations while it binds views.
 * Explicit DAO calls have been moved off the main thread; this logger shows what remains, once
 * per call site, so the slow ones can be found on a device: in logcat, and in the
 * "main-thread-queries" log that About → Share logs sends, for testers without adb.
 */
object MainThreadQueryLogger : RoomDatabase.QueryCallback {
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Call site → SQL of the first query seen from it; for tests */
    internal val reported = ConcurrentHashMap<String, String>()

    fun <T : RoomDatabase> install(builder: RoomDatabase.Builder<T>): RoomDatabase.Builder<T> {
        // The callback runs on the executor; run it inline, on the thread that made the query
        return if (BuildConfig.DEBUG) builder.setQueryCallback(this) { it.run() } else builder
    }

    override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        // Transaction bookkeeping; the statements inside are reported on their own
        if (sqlQuery.startsWith("BEGIN") || sqlQuery.startsWith("END") || sqlQuery.startsWith("COMMIT")
            || sqlQuery.startsWith("ROLLBACK") || sqlQuery.startsWith("TRANSACTION")
        ) return
        val stack = Throwable().stackTrace
        val site = stack.firstOrNull {
            it.className.startsWith("me.devsaki.hentoid.")
                    && !it.className.startsWith("me.devsaki.hentoid.database.")
        }?.toString() ?: sqlQuery
        if (seen.add(site)) {
            reported[site] = sqlQuery
            Timber.w(Throwable("Main-thread query: $sqlQuery"), "Database query on the main thread from %s", site)
            writer.execute(::writeReport)
        }
    }

    private val writer = Executors.newSingleThreadExecutor()

    private fun writeReport() {
        try {
            val log = LogInfo("main-thread-queries")
            log.setHeaderName("Database queries on the main thread (debug build)")
            log.setEntries(reported.entries.sortedBy { it.key }.map {
                LogEntry("${it.key}\n    ${it.value.take(300)}")
            })
            HentoidApp.getInstance().writeLog(log)
        } catch (e: Exception) {
            Timber.w(e)
        }
    }
}
