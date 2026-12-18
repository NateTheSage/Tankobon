package me.devsaki.hentoid.database

import me.devsaki.hentoid.database.ObjectBoxDB.ATTRIBUTE
import me.devsaki.hentoid.database.ObjectBoxDB.CHAPTER
import me.devsaki.hentoid.database.ObjectBoxDB.CONTENT
import me.devsaki.hentoid.database.ObjectBoxDB.IMAGE
import me.devsaki.hentoid.database.domains.Attribute
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.Site
import kotlin.math.max

/**
 * DAO specialized in achievements management
 */
class AchievementsDAO {
    fun cleanup() {
        ObjectBoxDB.cleanup()
    }

    fun selectEligibleContentIds(): Set<Long> {
        val query = ObjectBoxDB.selectStoredContentQ(false, -1, false)
        // Can't remove edited books based on getLastEditDate as this field is updated when reimporting and transforming books
        return query.safeFindIds().toSet()
    }

    fun selectUngroupedContentIds(): Set<Long> {
        return ObjectBoxDB.selectUngroupedContentIds()
    }

    fun selectTotalReadPages(): Long {
        return Query(IMAGE, Cond.eq("read", true)).safeCount()
    }

    fun selectLargestArtist(eligibleContent: Set<Long>, max: Int): Long {
        // Select all ARTIST attributes
        val artists: List<Attribute> =
            Query(ATTRIBUTE, Cond.eq("type", AttributeType.ARTIST.code)).safeFind()

        var largest: Long = 0
        for (a in artists) {
            val linkedContents: MutableSet<Long> = a.contents.map { c -> c.id }.toHashSet()
            // Limit to stored books
            linkedContents.retainAll(eligibleContent)
            largest = max(largest, linkedContents.size.toLong())
            if (largest >= max) break
        }
        return largest
    }

    private fun selectTags(name: String): List<Attribute> =
        Query(ATTRIBUTE, Cond.eqNoCase("name", name)).safeFind()

    fun countWithTagsOr(eligibleContent: Set<Long>, vararg tagNames: String): Long {
        val tags = tagNames.flatMap { selectTags(it) }
        val linkedContents = tags.flatMap { t -> t.contents }.map { c -> c.id }.toMutableSet()

        // Limit to stored books
        linkedContents.retainAll(eligibleContent)
        return linkedContents.size.toLong()
    }

    fun countWithTagsAnd(eligibleContent: Set<Long>, vararg tagNames: String): Long {
        // Populate with first set
        var tags = selectTags(tagNames[0])
        val linkedContents = tags.flatMap { t -> t.contents }.map { c -> c.id }.toMutableSet()

        // Retain all subsequent sets
        for (i in 1..<tagNames.size) {
            tags = selectTags(tagNames[i])
            for (a in tags) linkedContents.retainAll(a.contents.map { c -> c.id }.toSet())
        }

        // Limit to stored books
        linkedContents.retainAll(eligibleContent)
        return linkedContents.size.toLong()
    }

    fun countWithSitesOr(eligibleContent: Set<Long>, sites: List<Site>): Long {
        val linkedContents = Query(
            CONTENT,
            Cond.oneOf("site", sites.map { it.code.toLong() })
        ).safeFindIds().toHashSet()

        // Limit to stored books
        linkedContents.retainAll(eligibleContent)
        return linkedContents.size.toLong()
    }

    fun selectNewestRead(): Long {
        return Query(CONTENT).max("lastReadDate")
    }

    fun selectNewestDownload(): Long {
        return Query(CONTENT).max("downloadDate")
    }

    fun selectOldestUpload(): Long {
        val c = Query(CONTENT, Cond.gt("uploadDate", 0), "uploadDate").safeFindFirst()
        return c?.uploadDate ?: 0
    }

    fun countQueuedBooks(): Long {
        return Query(CONTENT, Cond.oneOf("status", ObjectBoxDB.queueStatus)).safeCount()
    }

    fun hasAtLeastCHapters(eligibleContent: Set<Long>, max: Int): Boolean {
        eligibleContent.forEach {
            val nbChaps = Query(CHAPTER, Cond.eq("contentId", it)).safeCount()
            if (nbChaps >= max) return true
        }
        return false
    }
}
