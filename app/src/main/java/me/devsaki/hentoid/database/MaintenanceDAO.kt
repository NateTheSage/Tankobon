package me.devsaki.hentoid.database

import me.devsaki.hentoid.database.ObjectBoxDB.CHAPTER
import me.devsaki.hentoid.database.ObjectBoxDB.CONTENT
import me.devsaki.hentoid.database.ObjectBoxDB.GROUP
import me.devsaki.hentoid.database.ObjectBoxDB.IMAGE
import me.devsaki.hentoid.database.ObjectBoxDB.QUEUE
import me.devsaki.hentoid.database.ObjectBoxDB.SEARCH
import me.devsaki.hentoid.database.domains.Chapter
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.database.domains.Group
import me.devsaki.hentoid.database.domains.ImageFile
import me.devsaki.hentoid.database.domains.SearchRecord
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.util.getQueueTabStatuses

/**
 * DAO specialized in one-shot queries (migration & maintenance)
 *
 * NB : the "null field" queries were used to fill properties added to the former ObjectBox
 * schema; as all columns of the Room schema are mandatory, they return nothing
 */
class MaintenanceDAO {
    fun cleanup() {
        ObjectBoxDB.cleanup()
    }

    private val siteHitomi = Cond.eq("site", Site.HITOMI.code)
    private val inLibrary = Cond.oneOf("content.status", ObjectBoxDB.libraryStatus)

    fun selectContentWithOldHitomiCovers(): List<Content> {
        return Query(CONTENT, siteHitomi and Cond.contains("coverImageUrl", "/smallbigtn/"))
            .safeFind()
    }

    fun selectDownloadedM18Books(): List<Content> {
        return Query(CONTENT, Cond.eq("site", Site.MANHWA18.code) and inLibrary).safeFind()
    }

    fun selectDownloadedNHBooksIncompleteCover(): List<Content> {
        return Query(
            CONTENT,
            Cond.eq("site", Site.NHENTAI.code) and inLibrary and
                    Cond.startsWith("coverImageUrl", "//")
        ).safeFind()
    }

    fun selectDownloadedNHBooksIncompleteUrls(): Set<Long> {
        val okayIds = Query(
            CONTENT,
            Cond.eq("site", Site.NHENTAI.code) and Cond.endsWith("dbUrl", "/")
        ).safeFindIds().toSet()

        return Query(CONTENT, Cond.eq("site", Site.NHENTAI.code))
            .safeFindIds().toSet().minus(okayIds)
    }

    fun selectDownloadedHiperdexBooksObsoleteUrls(): Set<Long> {
        return Query(
            CONTENT,
            Cond.eq("site", Site.HIPERDEX.code) and Cond.startsWith("dbUrl", "manhwa/")
        ).safeFindIds().toSet()
    }

    fun selectChaptersEmptyName(): List<Chapter> {
        return Query(CHAPTER, Cond.eq("name", "")).safeFind()
    }

    fun selectDownloadedContentWithNoSize(): List<Content> {
        return Query(CONTENT, inLibrary and Cond("size IS NULL")).safeFind()
    }

    fun selectDownloadedContentWithNoReadProgress(): List<Content> {
        return Query(CONTENT, inLibrary and Cond("readProgress IS NULL")).safeFind()
    }

    fun selectGroupsWithNoCoverContent(): List<Group> {
        return Query(GROUP, Cond("(coverContentId IS NULL OR coverContentId = 0)")).safeFind()
    }

    fun selectContentWithNullCompleteField(): List<Content> {
        return Query(CONTENT, Cond("completed IS NULL")).safeFind()
    }

    fun selectContentWithNullDlModeField(): List<Content> {
        return Query(CONTENT, Cond("downloadMode IS NULL")).safeFind()
    }

    fun selectContentWithNullMergeField(): List<Content> {
        return Query(CONTENT, Cond("manuallyMerged IS NULL")).safeFind()
    }

    fun selectContentWithNullDlCompletionDateField(): List<Content> {
        return Query(CONTENT, Cond("downloadCompletionDate IS NULL")).safeFind()
    }

    fun selectContentWithInvalidUploadDate(): List<Content> {
        return Query(
            CONTENT,
            Cond.gt("uploadDate", 0) and Cond.lt("uploadDate", 10000000000L)
        ).safeFind()
    }

    fun selectChapterWithNullUploadDate(): List<Chapter> {
        return Query(CHAPTER, Cond("uploadDate IS NULL")).safeFind()
    }

    fun selectSearchRecordWithNullEntity(): List<SearchRecord> {
        return Query(SEARCH, Cond("entityType IS NULL")).safeFind()
    }

    fun selectImageFileIdsWithNullPageUrl(): Set<Long> {
        return Query(IMAGE, Cond("(dbPageUrl IS NULL OR dbPageUrl = '')")).safeFindIds().toSet()
    }

    fun resetPageUrlForImageId(ids: Collection<Long>) {
        val imgFiles = ObjectBoxDB.selectImageFiles(ids.toLongArray())
        imgFiles.forEach { it.pageUrl = "" }
        ObjectBoxDB.insertImageFiles(imgFiles)
    }

    fun selectContentIdsWithNullDownloadRanges(): Set<Long> {
        return Query(CONTENT, Cond("(downloadRange IS NULL OR downloadRange = '')"))
            .safeFindIds().toSet()
    }

    fun selectContentIdsWithNullArchiveIds(): Set<Long> {
        return Query(CONTENT, Cond("(archiveId IS NULL OR archiveId = '')"))
            .safeFindIds().toSet()
    }

    fun resetDownloadRangeForContentId(ids: Collection<Long>) {
        val contents = ObjectBoxDB.selectContentById(ids.toList())
        contents.forEach { it.downloadRange = "" }
        ObjectBoxDB.putAll(contents)
    }

    fun selectChapterIdsWithNullDownloadRanges(): Set<Long> {
        return Query(CHAPTER, Cond("(downloadRange IS NULL OR downloadRange = '')"))
            .safeFindIds().toSet()
    }

    fun resetDownloadRangeForChapterId(ids: Collection<Long>) {
        val chapters = ObjectBoxDB.selectChapters(ids.toList())
        chapters.forEach { it.downloadRange = "" }
        ObjectBoxDB.insertChapters(chapters)
    }

    fun resetArchiveIdForContentId(ids: Collection<Long>) {
        val contents = ObjectBoxDB.selectContentById(ids.toList())
        contents.forEach { it.archiveId = "" }
        ObjectBoxDB.putAll(contents)
    }

    fun selectOrphanQueueRecordIds(): LongArray {
        return Query(QUEUE, Cond("(contentId IS NULL OR contentId <= 0)")).safeFindIds()
    }

    // Select content that have a queue status but no corresponding QueueRecord
    fun selectOrphanQueueContent(): List<Content> {
        return Query(
            CONTENT,
            Cond.oneOf("content.status", getQueueTabStatuses()) and
                    Cond("NOT EXISTS (SELECT 1 FROM queue_record q WHERE q.contentId = content.id)")
        ).safeFind()
    }

    // Proxies to the update functions of the regular DB

    fun selectContent(id: Long): Content? {
        return ObjectBoxDB.selectContentById(id)
    }

    fun insertContentCore(c: Content) {
        ObjectBoxDB.insertContentCore(c)
    }

    fun insertGroup(g: Group) {
        ObjectBoxDB.insertGroup(g)
    }

    fun insertImageFiles(imgs: List<ImageFile>) {
        ObjectBoxDB.insertImageFiles(imgs)
    }

    fun insertChapters(chps: List<Chapter>) {
        ObjectBoxDB.insertChapters(chps)
    }

    fun insertSearchRecords(data: List<SearchRecord>) {
        ObjectBoxDB.insertSearchRecords(data)
    }

    fun deleteQueueRecords(ids: LongArray) {
        ObjectBoxDB.deleteQueueRecords(ids)
    }
}