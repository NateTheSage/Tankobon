package me.devsaki.hentoid.database

import androidx.lifecycle.LiveData
import androidx.room.InvalidationTracker
import androidx.room.RoomDatabase
import java.util.concurrent.atomic.AtomicBoolean

/**
 * LiveData that runs the given query and runs it again each time one of its tables changes
 *
 * Replaces ObjectBoxLiveData; inspired by Room's RoomTrackingLiveData
 */
class QueryLiveData<T : Any>(
    private val query: Query<T>,
    private val database: RoomDatabase = ObjectBoxDB.db,
    // Tankobon : runs on the query executor after each query, e.g. to load the relations the
    // screen will show, so they aren't loaded on the main thread
    private val prepare: ((List<T>) -> Unit)? = null
) : LiveData<List<T>>() {
    private val invalid = AtomicBoolean(true)
    private val computing = AtomicBoolean(false)
    private val registered = AtomicBoolean(false)

    private val observer: InvalidationTracker.Observer = object : InvalidationTracker.Observer(query.observedTables) {
        override fun onInvalidated(tables: Set<String>) {
            invalid.set(true)
            if (hasActiveObservers()) database.queryExecutor.execute(refresh)
        }
    }

    private val refresh: Runnable = Runnable {
        if (registered.compareAndSet(false, true))
            database.invalidationTracker.addObserver(observer)
        var computed: Boolean
        do {
            computed = false
            if (computing.compareAndSet(false, true)) {
                try {
                    var value: List<T>? = null
                    while (invalid.compareAndSet(true, false)) {
                        computed = true
                        value = query.find()
                        prepare?.invoke(value)
                    }
                    if (computed) postValue(value)
                } finally {
                    computing.set(false)
                }
            }
        } while (computed && invalid.get())
    }

    override fun onActive() {
        super.onActive()
        database.queryExecutor.execute(refresh)
    }
}
