package me.devsaki.hentoid.database

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import java.io.Closeable

/**
 * A database table and the way to read its rows into entities
 */
class Table<T : Any>(
    val name: String,
    val idColumn: String,
    internal val fetcher: (SupportSQLiteQuery) -> List<T>
) {
    val id: String get() = "$name.$idColumn"
    fun col(column: String) = "$name.$column"
}

/**
 * Piece of SQL WHERE clause, with its bound arguments
 *
 * Replaces ObjectBox's QueryCondition
 */
class Cond(val sql: String, val args: List<Any?> = emptyList()) {
    infix fun and(other: Cond): Cond = when {
        this === TRUE -> other
        other === TRUE -> this
        else -> Cond("($sql AND ${other.sql})", args + other.args)
    }

    infix fun or(other: Cond): Cond = when {
        this === FALSE -> other
        other === FALSE -> this
        else -> Cond("($sql OR ${other.sql})", args + other.args)
    }

    companion object {
        val TRUE = Cond("1")
        val FALSE = Cond("0")

        fun raw(sql: String, vararg args: Any?) = Cond(sql, args.map { norm(it) })

        fun eq(col: String, value: Any) = Cond("$col = ?", listOf(norm(value)))
        fun notEq(col: String, value: Any) = Cond("$col <> ?", listOf(norm(value)))
        fun gt(col: String, value: Long) = Cond("$col > ?", listOf(value))
        fun lt(col: String, value: Long) = Cond("$col < ?", listOf(value))
        fun between(col: String, min: Long, max: Long) =
            Cond("$col BETWEEN ? AND ?", listOf(min, max))

        /** Case-insensitive equality (ASCII case folding) */
        fun eqNoCase(col: String, value: String) = Cond("$col = ? COLLATE NOCASE", listOf(value))
        fun notEqNoCase(col: String, value: String) =
            Cond("$col <> ? COLLATE NOCASE", listOf(value))

        /** Case-insensitive (ASCII) prefix / suffix / substring matches */
        fun startsWith(col: String, value: String) =
            Cond("$col LIKE ? ESCAPE '\\'", listOf(escapeLike(value) + "%"))

        fun endsWith(col: String, value: String) =
            Cond("$col LIKE ? ESCAPE '\\'", listOf("%" + escapeLike(value)))

        fun contains(col: String, value: String) =
            Cond("$col LIKE ? ESCAPE '\\'", listOf("%" + escapeLike(value) + "%"))

        /** Equivalent of ObjectBox's oneOf : an empty list matches nothing */
        fun oneOf(col: String, values: LongArray): Cond =
            if (values.isEmpty()) FALSE else Cond("$col IN (${values.joinToString(",")})")

        fun oneOf(col: String, values: IntArray): Cond =
            if (values.isEmpty()) FALSE else Cond("$col IN (${values.joinToString(",")})")

        fun oneOf(col: String, values: Collection<Long>): Cond = oneOf(col, values.toLongArray())

        /** Equivalent of ObjectBox's notOneOf : an empty list matches everything */
        fun notOneOf(col: String, values: LongArray): Cond =
            if (values.isEmpty()) TRUE else Cond("$col NOT IN (${values.joinToString(",")})")

        private fun norm(value: Any?): Any? = when (value) {
            is Boolean -> if (value) 1L else 0L
            else -> value
        }

        private fun escapeLike(value: String): String =
            value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    }
}

/**
 * A runnable SELECT query on a single entity type; replaces ObjectBox's Query
 *
 * @param from FROM clause; defaults to the entity's table, may contain joins
 * @param orderBy ORDER BY clause, without the keywords
 * @param tables Tables the query reads (used to refresh observers)
 */
class Query<T : Any>(
    internal val table: Table<T>,
    private val where: Cond = Cond.TRUE,
    private val orderBy: String = "",
    private val from: String = table.name,
    tables: Collection<String> = emptyList()
) : Closeable {
    val observedTables: Array<String> = (tables + table.name).distinct().toTypedArray()

    private fun sql(columns: String, suffix: String = ""): String {
        val order = if (orderBy.isNotEmpty()) " ORDER BY $orderBy" else ""
        return "SELECT $columns FROM $from WHERE ${where.sql}$order$suffix"
    }

    private fun query(sql: String) = SimpleSQLiteQuery(sql, where.args.toTypedArray())

    fun find(): List<T> = table.fetcher(query(sql("${table.name}.*")))

    fun find(offset: Long, limit: Long): List<T> =
        table.fetcher(query(sql("${table.name}.*", " LIMIT $limit OFFSET $offset")))

    fun findFirst(): T? = table.fetcher(query(sql("${table.name}.*", " LIMIT 1"))).firstOrNull()

    fun findIds(): LongArray = ObjectBoxDB.longs(query(sql(table.id))).toLongArray()

    fun count(): Long =
        ObjectBoxDB.longs(query("SELECT COUNT(*) FROM (${sql(table.id)})")).firstOrNull() ?: 0

    /**
     * Values of the given column for all matching rows, in query order
     */
    fun findLongs(column: String): LongArray =
        ObjectBoxDB.longs(query(sql(table.col(column)))).toLongArray()

    fun findStrings(column: String): List<String> =
        ObjectBoxDB.strings(query(sql(table.col(column))))

    fun max(column: String): Long =
        ObjectBoxDB.longs(query(sql("MAX(${table.col(column)})"))).firstOrNull() ?: 0

    /**
     * Delete all matching rows
     */
    fun remove(): Long {
        val ids = findIds()
        ObjectBoxDB.removeByIds(table, ids)
        return ids.size.toLong()
    }

    /**
     * Process all matching rows without loading them all at once
     * NB : works on a snapshot of the matching IDs, as ObjectBox did
     */
    fun forEach(consumer: (T) -> Unit) {
        findIds().asList().chunked(BATCH_SIZE).forEach { batch ->
            val byId = ObjectBoxDB.selectByIds(table, batch.toLongArray())
            batch.forEach { id -> byId[id]?.let { consumer(it) } }
        }
    }

    override fun close() {
        // Nothing to release
    }

    companion object {
        private const val BATCH_SIZE = 500
    }
}
