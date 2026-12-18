package me.devsaki.hentoid.database

import androidx.paging.DataSource
import androidx.paging.PositionalDataSource
import androidx.room.InvalidationTracker
import kotlin.math.min

/**
 * Pages through the results of the given query, in the order of the given shuffled IDs
 */
class ObjectBoxRandomDataSource<T : Any>(
    private val query: Query<T>,
    shuffleIds: List<Long>
) : PositionalDataSource<T>() {
    private val shuffledList: List<Long>
    private val observer = object : InvalidationTracker.Observer(query.observedTables) {
        override fun onInvalidated(tables: Set<String>) {
            invalidate()
        }
    }

    init {
        val queryIdSet: MutableSet<Long> = query.findIds().toHashSet()
        val shuffledSet = LinkedHashSet<Long>(shuffleIds.size)
        shuffledSet.addAll(shuffleIds)

        // Keep common IDs (intersect)
        shuffledSet.retainAll(queryIdSet)

        // Isolate new IDs that have never been shuffled and append them at the end
        if (shuffledSet.size < queryIdSet.size) {
            queryIdSet.removeAll(shuffledSet)
            shuffledSet.addAll(queryIdSet)
        }
        shuffledList = shuffledSet.toList()
        ObjectBoxDB.db.invalidationTracker.addObserver(observer)
        addInvalidatedCallback { ObjectBoxDB.db.invalidationTracker.removeObserver(observer) }
    }

    override fun loadInitial(params: LoadInitialParams, callback: LoadInitialCallback<T>) {
        val totalCount = shuffledList.size
        if (totalCount == 0) {
            callback.onResult(emptyList(), 0, 0)
        } else {
            val position = computeInitialLoadPosition(params, totalCount)
            val loadSize = computeInitialLoadSize(params, position, totalCount)
            val list = this.loadRange(position, loadSize)
            if (list.size == loadSize) {
                callback.onResult(list, position, totalCount)
            } else {
                invalidate()
            }
        }
    }

    override fun loadRange(params: LoadRangeParams, callback: LoadRangeCallback<T>) {
        callback.onResult(this.loadRange(params.startPosition, params.loadSize))
    }

    private fun loadRange(startPosition: Int, loadCount: Int): List<T> {
        val maxPage = min(startPosition + loadCount, shuffledList.size)
        if (startPosition >= maxPage) return emptyList()
        val ids = shuffledList.subList(startPosition, maxPage)
        val byId = ObjectBoxDB.selectByIds(query.table, ids.toLongArray())
        return ids.mapNotNull { byId[it] }
    }


    class RandomDataSourceFactory<I : Any> internal constructor(
        private val query: Query<I>,
        private val shuffleIds: List<Long>
    ) : Factory<Int, I>() {
        override fun create(): DataSource<Int, I> {
            return ObjectBoxRandomDataSource(query, shuffleIds)
        }
    }
}
