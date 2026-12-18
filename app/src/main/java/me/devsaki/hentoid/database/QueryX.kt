package me.devsaki.hentoid.database

import me.devsaki.hentoid.database.relation.ToMany
import me.devsaki.hentoid.database.relation.ToOne

// NB : "safe" variants used to close ObjectBox resources; kept for API compatibility

fun <T : Any> Query<T>.safeFind(): List<T> = this.find()

fun <T : Any> Query<T>.safeFindFirst(): T? = this.findFirst()

fun <T : Any> Query<T>.safeFindIds(): LongArray = this.findIds()

fun <T : Any> Query<T>.safeCount(): Long = this.count()

fun <T : Any> Query<T>.safeRemove() {
    this.remove()
}

/**
 * Has the target been loaded or set already?
 * (with ObjectBox : has the target been loaded, or can it be loaded from the DB)
 */
@Suppress("UNUSED_PARAMETER")
fun <T> ToOne<T>.isReachable(entity: Any): Boolean = this.isResolved

@Suppress("UNUSED_PARAMETER")
fun <T> ToMany<T>.isReachable(entity: Any): Boolean = this.isResolved

/**
 * Targets of the relation; loaded from the DB if needed
 */
@Suppress("UNUSED_PARAMETER")
fun <T> ToMany<T>.safeReach(entity: Any): List<T> = this

@Suppress("UNUSED_PARAMETER")
fun <T> ToOne<T>.safeReach(entity: Any): T? = this.target
