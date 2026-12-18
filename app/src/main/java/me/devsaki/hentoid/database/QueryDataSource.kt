package me.devsaki.hentoid.database

import androidx.paging.DataSource
import androidx.paging.PositionalDataSource
import androidx.room.InvalidationTracker

/**
 * Pages through the results of the given query using LIMIT/OFFSET;
 * invalidated each time one of its tables changes
 *
 * Replaces ObjectBoxDataSource
 */
class QueryDataSource<T : Any>(private val query: Query<T>) : PositionalDataSource<T>() {
    private val observer = object : InvalidationTracker.Observer(query.observedTables) {
        override fun onInvalidated(tables: Set<String>) {
            invalidate()
        }
    }

    init {
        ObjectBoxDB.db.invalidationTracker.addObserver(observer)
        addInvalidatedCallback { ObjectBoxDB.db.invalidationTracker.removeObserver(observer) }
    }

    override fun loadInitial(params: LoadInitialParams, callback: LoadInitialCallback<T>) {
        val totalCount = query.count().toInt()
        if (totalCount == 0) {
            callback.onResult(emptyList(), 0, 0)
        } else {
            val position = computeInitialLoadPosition(params, totalCount)
            val loadSize = computeInitialLoadSize(params, position, totalCount)
            val list = query.find(position.toLong(), loadSize.toLong())
            if (list.size == loadSize) {
                callback.onResult(list, position, totalCount)
            } else {
                invalidate()
            }
        }
    }

    override fun loadRange(params: LoadRangeParams, callback: LoadRangeCallback<T>) {
        callback.onResult(query.find(params.startPosition.toLong(), params.loadSize.toLong()))
    }

    class Factory<I : Any>(private val query: Query<I>) : DataSource.Factory<Int, I>() {
        override fun create(): DataSource<Int, I> = QueryDataSource(query)
    }
}
