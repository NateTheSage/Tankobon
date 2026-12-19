package me.devsaki.hentoid.database

import android.content.Context
import android.util.SparseIntArray
import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import me.devsaki.hentoid.activities.bundles.SearchActivityBundle.Companion.buildSearchUri
import me.devsaki.hentoid.activities.bundles.SearchActivityBundle.Companion.parseSearchUri
import me.devsaki.hentoid.core.HentoidApp
import me.devsaki.hentoid.core.SEED_CONTENT
import me.devsaki.hentoid.database.domains.Attribute
import me.devsaki.hentoid.database.domains.AttributeLocation
import me.devsaki.hentoid.database.domains.AttributeMap
import me.devsaki.hentoid.database.domains.Chapter
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.database.domains.DownloadMode
import me.devsaki.hentoid.database.domains.ErrorRecord
import me.devsaki.hentoid.database.domains.Group
import me.devsaki.hentoid.database.domains.GroupItem
import me.devsaki.hentoid.database.domains.ImageFile
import me.devsaki.hentoid.database.domains.QueueRecord
import me.devsaki.hentoid.database.domains.RenamingRule
import me.devsaki.hentoid.database.domains.SearchRecord
import me.devsaki.hentoid.database.domains.ShuffleRecord
import me.devsaki.hentoid.database.domains.SiteBookmark
import me.devsaki.hentoid.database.domains.SiteHistory
import me.devsaki.hentoid.database.relation.RelationResolver
import me.devsaki.hentoid.database.relation.Relations
import me.devsaki.hentoid.database.relation.ToMany
import me.devsaki.hentoid.database.relation.ToOne
import me.devsaki.hentoid.database.room.ContentAttribute
import me.devsaki.hentoid.database.room.HentoidDatabase
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.Grouping
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent
import me.devsaki.hentoid.enums.StorageLocation
import me.devsaki.hentoid.util.Location
import me.devsaki.hentoid.util.RandomSeed.getSeed
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.Type
import me.devsaki.hentoid.util.file.getSupportedExtensions
import me.devsaki.hentoid.util.getLibraryStatuses
import me.devsaki.hentoid.util.getQueueStatuses
import me.devsaki.hentoid.util.getQueueTabStatuses
import me.devsaki.hentoid.widget.ContentSearchManager.ContentSearchBundle
import timber.log.Timber
import java.io.File
import java.time.Instant
import java.util.EnumMap
import java.util.Locale
import java.util.Random
import java.util.concurrent.Executor

/**
 * Hendroid : collection database, backed by SQLite through Room
 *
 * NB : this object keeps its former name and API (it used to be built on ObjectBox) so that
 * changes from upstream Hentoid can still be merged into the DAOs that call it.
 * Each function reproduces the behaviour of its former ObjectBox implementation.
 */
object ObjectBoxDB {
    @Volatile
    private var instance: HentoidDatabase? = null

    val db: HentoidDatabase
        get() = instance ?: synchronized(this) {
            instance ?: build(HentoidApp.getInstance().applicationContext, false).also {
                instance = it
            }
        }

    val executor: Executor
        get() = db.queryExecutor

    // Status displayed in the library view (all books of the library; both internal and external)
    val libraryStatus: IntArray = getLibraryStatuses()
    val queueStatus: IntArray = getQueueStatuses()
    private val libraryQueueStatus: IntArray = libraryStatus + queueStatus

    private const val DAY_IN_MILLIS = 1000L * 60 * 60 * 24

    // == TABLES
    // NB : column names are the names of the entities' properties
    private const val CONTENT_T = "content"
    private const val IMAGE_T = "image_file"
    private const val CHAPTER_T = "chapter"
    private const val ATTR_T = "attribute"
    private const val LOCATION_T = "attribute_location"
    private const val CONTENT_ATTR_T = "content_attribute"
    private const val GROUP_T = "groups"
    private const val GROUP_ITEM_T = "group_item"
    private const val QUEUE_T = "queue_record"
    private const val ERROR_T = "error_record"
    private const val SEARCH_T = "search_record"
    private const val BOOKMARK_T = "site_bookmark"
    private const val HISTORY_T = "site_history"
    private const val SHUFFLE_T = "shuffle_record"
    private const val RULE_T = "renaming_rule"

    val CONTENT = Table(CONTENT_T, "id") { db.raw().contents(it) }
    val IMAGE = Table(IMAGE_T, "id") { db.raw().imageFiles(it) }
    val CHAPTER = Table(CHAPTER_T, "id") { db.raw().chapters(it) }
    val ATTRIBUTE = Table(ATTR_T, "dbId") { db.raw().attributes(it) }
    val LOCATION = Table(LOCATION_T, "id") { db.raw().attributeLocations(it) }
    val GROUP = Table(GROUP_T, "id") { db.raw().groups(it) }
    val GROUP_ITEM = Table(GROUP_ITEM_T, "id") { db.raw().groupItems(it) }
    val QUEUE = Table(QUEUE_T, "id") { db.raw().queueRecords(it) }
    val ERROR = Table(ERROR_T, "id") { db.raw().errorRecords(it) }
    val SEARCH = Table(SEARCH_T, "id") { db.raw().searchRecords(it) }
    val BOOKMARK = Table(BOOKMARK_T, "id") { db.raw().siteBookmarks(it) }
    val HISTORY = Table(HISTORY_T, "id") { db.raw().siteHistories(it) }
    val SHUFFLE = Table(SHUFFLE_T, "id") { db.raw().shuffleRecords(it) }
    val RULE = Table(RULE_T, "id") { db.raw().renamingRules(it) }


    // == LIFECYCLE

    private fun build(context: Context, inMemory: Boolean): HentoidDatabase {
        val builder = if (inMemory) Room.inMemoryDatabaseBuilder(context, HentoidDatabase::class.java)
        else Room.databaseBuilder(context, HentoidDatabase::class.java, HentoidDatabase.NAME)
        // Hendroid : explicit DAO calls are made off the main thread, but entities still load
        // their relations lazily (ToMany / ToOne) when the UI reads them, as they did with
        // ObjectBox. Those are small indexed lookups; debug builds log them (MainThreadQueryLogger)
        val result = MainThreadQueryLogger.install(builder).allowMainThreadQueries().build()
        Relations.setResolver(resolver)
        return result
    }

    /**
     * Use an in-memory database (tests only)
     */
    fun initInMemory(context: Context) {
        synchronized(this) {
            instance?.close()
            instance = build(context, true)
        }
    }

    fun cleanup() {
        // Nothing to do; ObjectBox needed to release thread resources
    }

    fun tearDown() {
        synchronized(this) {
            val context = HentoidApp.getInstance().applicationContext
            instance?.close()
            instance = null
            context.deleteDatabase(HentoidDatabase.NAME)
        }
    }

    fun getDbSizeBytes(): Long {
        val dbFile = HentoidApp.getInstance().applicationContext.getDatabasePath(HentoidDatabase.NAME)
        return listOf("", "-wal", "-shm").sumOf { File(dbFile.path + it).length() }
    }


    // == LOW-LEVEL ACCESS

    fun longs(q: SupportSQLiteQuery): List<Long> = db.raw().longs(q)

    fun strings(q: SupportSQLiteQuery): List<String> = db.raw().strings(q)

    private fun longs(sql: String, vararg args: Any?): List<Long> =
        longs(SimpleSQLiteQuery(sql, args))

    private fun exec(sql: String, vararg args: Any?) {
        db.runInTransaction {
            db.openHelper.writableDatabase.execSQL(sql, args)
        }
    }

    // NB : as with ObjectBox, observers of the query are only notified of changes to its main table
    private fun <T : Any> select(
        table: Table<T>,
        where: Cond = Cond.TRUE,
        orderBy: String = table.id
    ) = Query(table, where, orderBy)

    private fun <T : Any> get(table: Table<T>, id: Long): T? =
        if (id < 1) null else select(table, Cond.eq(table.id, id)).findFirst()

    /**
     * Entities of the given IDs, mapped by ID
     */
    fun <T : Any> selectByIds(table: Table<T>, ids: LongArray): Map<Long, T> {
        if (ids.isEmpty()) return emptyMap()
        val result = HashMap<Long, T>()
        ids.asList().chunked(5000).forEach { chunk ->
            select(table, Cond.oneOf(table.id, chunk)).find().forEach { result[idOf(it)] = it }
        }
        return result
    }

    /**
     * Entities of the given IDs, in the order of the given IDs (ignoring unknown IDs)
     */
    private fun <T : Any> getAll(table: Table<T>, ids: Collection<Long>): List<T> {
        val map = selectByIds(table, ids.toLongArray())
        return ids.mapNotNull { map[it] }
    }

    fun removeByIds(table: Table<*>, ids: LongArray) {
        if (ids.isEmpty()) return
        db.runInTransaction {
            ids.asList().chunked(5000).forEach { chunk ->
                val list = chunk.joinToString(",")
                // Remove links of many-to-many relations
                when (table.name) {
                    CONTENT_T -> exec("DELETE FROM $CONTENT_ATTR_T WHERE contentId IN ($list)")
                    ATTR_T -> exec("DELETE FROM $CONTENT_ATTR_T WHERE attributeId IN ($list)")
                }
                exec("DELETE FROM ${table.name} WHERE ${table.idColumn} IN ($list)")
            }
        }
    }

    private fun removeById(table: Table<*>, vararg ids: Long) = removeByIds(table, ids)


    // == ENTITY STORAGE
    // Reproduces ObjectBox's put : new to-one targets are stored first, then the entity itself,
    // then the pending changes of its to-many relations

    private fun idOf(entity: Any): Long = when (entity) {
        is Content -> entity.id
        is ImageFile -> entity.id
        is Chapter -> entity.id
        is Attribute -> entity.dbId
        is AttributeLocation -> entity.id
        is Group -> entity.id
        is GroupItem -> entity.id
        is QueueRecord -> entity.id
        is ErrorRecord -> entity.id
        is SearchRecord -> entity.id
        is SiteBookmark -> entity.id
        is SiteHistory -> entity.id
        is ShuffleRecord -> entity.id
        is RenamingRule -> entity.id
        else -> throw IllegalArgumentException("Unsupported entity : ${entity.javaClass}")
    }

    /**
     * Store the given entity and its pending relation changes
     *
     * @return ID of the stored entity
     */
    fun put(entity: Any): Long {
        return db.runInTransaction<Long> {
            val w = db.write()
            when (entity) {
                is Content -> {
                    entity.contentToReplace.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    applyToMany(entity, entity.attributes)
                    applyToMany(entity, entity.imageFiles)
                    applyToMany(entity, entity.chapters)
                    applyToMany(entity, entity.groupItems)
                    applyToMany(entity, entity.queueRecords)
                    applyToMany(entity, entity.errorLog)
                    entity.id
                }

                is ImageFile -> {
                    entity.content.internalPrepareForPut()
                    entity.chapter.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is Chapter -> {
                    entity.content.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    applyToMany(entity, entity.imageFiles)
                    entity.id
                }

                is Attribute -> {
                    entity.group.internalPrepareForPut()
                    if (0L == entity.dbId) entity.dbId = w.insert(entity) else w.upsert(entity)
                    applyToMany(entity, entity.locations)
                    applyToMany(entity, entity.contents)
                    entity.dbId
                }

                is AttributeLocation -> {
                    entity.attribute.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is Group -> {
                    entity.coverContent.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    applyToMany(entity, entity.itemsRelation)
                    entity.id
                }

                is GroupItem -> {
                    entity.content.internalPrepareForPut()
                    entity.group.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is QueueRecord -> {
                    entity.content.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is ErrorRecord -> {
                    entity.content.internalPrepareForPut()
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is SearchRecord -> {
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is SiteBookmark -> {
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is SiteHistory -> {
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                is ShuffleRecord -> {
                    entity.id = w.insert(entity)
                    entity.id
                }

                is RenamingRule -> {
                    if (0L == entity.id) entity.id = w.insert(entity) else w.upsert(entity)
                    entity.id
                }

                else -> throw IllegalArgumentException("Unsupported entity : ${entity.javaClass}")
            }
        }
    }

    fun putAll(entities: Collection<Any>) {
        if (entities.isEmpty()) return
        db.runInTransaction { entities.forEach { put(it) } }
    }

    /**
     * Access to the to-one relation of the target that backs the given to-many relation
     * (e.g. ImageFile.content for Content.imageFiles); null for many-to-many relations
     */
    private fun backlinkOf(relation: String, target: Any): ToOne<*>? = when (relation) {
        "Content.imageFiles" -> (target as ImageFile).content
        "Content.chapters" -> (target as Chapter).content
        "Content.groupItems" -> (target as GroupItem).content
        "Content.queueRecords" -> (target as QueueRecord).content
        "Content.errorLog" -> (target as ErrorRecord).content
        "Chapter.imageFiles" -> (target as ImageFile).chapter
        "Attribute.locations" -> (target as AttributeLocation).attribute
        "Group.items" -> (target as GroupItem).group
        "Content.attributes", "Attribute.contents" -> null
        else -> throw IllegalArgumentException("Unknown relation : $relation")
    }

    @Suppress("UNCHECKED_CAST")
    private fun applyToMany(owner: Any, rel: ToMany<*>) {
        if (!rel.internalHasPendingChanges()) return
        val ownerId = idOf(owner)
        if (0L == ownerId) return
        // Take pending changes first to avoid applying them twice in case of reentrance
        val added = rel.internalGetAdded().filterNotNull()
        val removed = rel.internalGetRemoved().filterNotNull()
        rel.internalClearPendingChanges()

        db.runInTransaction {
            when (rel.relation) {
                "Content.attributes" -> {
                    removed.forEach {
                        exec(
                            "DELETE FROM $CONTENT_ATTR_T WHERE contentId=? AND attributeId=?",
                            ownerId, idOf(it)
                        )
                    }
                    added.forEach {
                        if (0L == idOf(it)) put(it)
                        db.write().insert(ContentAttribute(ownerId, idOf(it)))
                    }
                }

                "Attribute.contents" -> {
                    removed.forEach {
                        exec(
                            "DELETE FROM $CONTENT_ATTR_T WHERE contentId=? AND attributeId=?",
                            idOf(it), ownerId
                        )
                    }
                    added.forEach {
                        if (0L == idOf(it)) put(it)
                        db.write().insert(ContentAttribute(idOf(it), ownerId))
                    }
                }

                else -> { // Backlinks
                    removed.forEach {
                        val toOne = backlinkOf(rel.relation, it) as ToOne<Any>
                        if (toOne.targetId == ownerId) toOne.setTarget(null)
                        put(it)
                    }
                    added.forEach {
                        val toOne = backlinkOf(rel.relation, it) as ToOne<Any>
                        toOne.setTarget(owner)
                        put(it)
                    }
                }
            }
        }
    }

    private val resolver = object : RelationResolver {
        override fun idOf(entity: Any): Long = this@ObjectBoxDB.idOf(entity)

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any?> get(type: Class<T>, id: Long): T? = when (type) {
            Content::class.java -> get(CONTENT, id)
            ImageFile::class.java -> get(IMAGE, id)
            Chapter::class.java -> get(CHAPTER, id)
            Attribute::class.java -> get(ATTRIBUTE, id)
            Group::class.java -> get(GROUP, id)
            else -> throw IllegalArgumentException("Unsupported type : $type")
        } as T?

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any?> getMany(relation: String, ownerId: Long, type: Class<T>): List<T> =
            when (relation) {
                "Content.attributes" -> Query(
                    ATTRIBUTE,
                    Cond.eq("ca.contentId", ownerId),
                    "ca.rowid",
                    "$ATTR_T JOIN $CONTENT_ATTR_T ca ON ca.attributeId = $ATTR_T.dbId"
                ).find()

                "Attribute.contents" -> Query(
                    CONTENT,
                    Cond.eq("ca.attributeId", ownerId),
                    "ca.rowid",
                    "$CONTENT_T JOIN $CONTENT_ATTR_T ca ON ca.contentId = $CONTENT_T.id"
                ).find()

                "Content.imageFiles" -> select(IMAGE, Cond.eq("contentId", ownerId)).find()
                "Content.chapters" -> select(CHAPTER, Cond.eq("contentId", ownerId)).find()
                "Content.groupItems" -> select(GROUP_ITEM, Cond.eq("contentId", ownerId)).find()
                "Content.queueRecords" -> select(QUEUE, Cond.eq("contentId", ownerId)).find()
                "Content.errorLog" -> select(ERROR, Cond.eq("contentId", ownerId)).find()
                "Chapter.imageFiles" -> select(IMAGE, Cond.eq("chapterId", ownerId)).find()
                "Attribute.locations" -> select(LOCATION, Cond.eq("attributeId", ownerId)).find()
                "Group.items" -> select(GROUP_ITEM, Cond.eq("groupId", ownerId)).find()
                else -> throw IllegalArgumentException("Unknown relation : $relation")
            } as List<T>

        override fun put(entity: Any) {
            this@ObjectBoxDB.put(entity)
        }

        override fun applyToMany(owner: Any, relation: ToMany<*>) {
            db.runInTransaction {
                if (0L == idOf(owner)) this@ObjectBoxDB.put(owner)
                else this@ObjectBoxDB.applyToMany(owner, relation)
            }
        }
    }


    // == CONTENT

    private fun statusIn(statuses: IntArray) = Cond.oneOf("$CONTENT_T.status", statuses)

    private fun c(col: String) = "$CONTENT_T.$col"

    // Content linked to an attribute of the given type (and name, if provided)
    private fun hasAttribute(type: AttributeType, name: String? = null): Cond {
        val nameSql = if (null == name) "" else " AND a.name = ? COLLATE NOCASE"
        val args = if (null == name) listOf<Any?>(type.code.toLong())
        else listOf<Any?>(type.code.toLong(), name)
        return Cond(
            "EXISTS (SELECT 1 FROM $CONTENT_ATTR_T ca JOIN $ATTR_T a ON a.dbId = ca.attributeId " +
                    "WHERE ca.contentId = $CONTENT_T.id AND a.type = ?$nameSql)", args
        )
    }

    // Content attached to a queue record
    private val hasQueueRecord =
        Cond("EXISTS (SELECT 1 FROM $QUEUE_T q WHERE q.contentId = $CONTENT_T.id)")

    // Content that are _actually_ part of the queue (i.e. attached to a QueueRecord)
    private val isInQueue =
        Cond.oneOf(c("status"), getQueueStatuses()) and
                (Cond.eq(c("status"), StatusContent.ERROR.code) or hasQueueRecord)

    fun insertContentAndAttributes(content: Content): Pair<Long, Set<Attribute>> {
        val attributes = content.attributeList.toMutableList() // Work on a clone
        val newAttrs: MutableSet<Attribute> = HashSet()
        return db.runInTransaction<Pair<Long, Set<Attribute>>> {
            try {
                // Master data management managed manually
                // Ensure all known attributes are replaced by their ID before being inserted
                for (i in attributes.indices) {
                    val inputAttr = attributes[i]
                    val dbAttr = select(
                        ATTRIBUTE,
                        Cond.eq("type", inputAttr.type.code) and Cond.eqNoCase(
                            "name",
                            inputAttr.name
                        )
                    ).findFirst()
                    // Existing attribute -> set the existing attribute
                    dbAttr?.let { attr ->
                        attributes[i] = attr
                        attr.addLocationsFrom(inputAttr) // Enrich with new locations
                        put(attr) // Store it back
                    } ?: run { // New attribute -> normalize name
                        inputAttr.name = inputAttr.name.lowercase(Locale.getDefault()).trim()
                        if (inputAttr.type == AttributeType.ARTIST || inputAttr.type == AttributeType.CIRCLE)
                            newAttrs.add(inputAttr)
                        // New attr will be stored by insertContentCore
                    }
                }
            } catch (e: Exception) {
                Timber.e(e)
            }
            content.putAttributes(attributes)
            val result = insertContentCore(content)
            Pair(result, newAttrs)
        }
    }

    // Faster alternative to insertContent when Content fields only need to be updated
    fun insertContentCore(content: Content): Long {
        return put(content)
    }

    fun updateContentStatus(updateFrom: StatusContent, updateTo: StatusContent) {
        exec(
            "UPDATE $CONTENT_T SET status = ? WHERE status = ?",
            updateTo.code, updateFrom.code
        )
    }

    fun updateContentProcessedFlag(contentId: Long, flag: Boolean) {
        markContentsAsBeingProcessed(longArrayOf(contentId), flag)
    }

    fun updateContentsProcessedFlag(contentIds: LongArray, flag: Boolean) {
        markContentsAsBeingProcessed(contentIds, flag)
    }

    fun selectContentByStatus(status: StatusContent): List<Content> {
        return selectContentByStatusCodes(intArrayOf(status.code))
    }

    private fun selectContentByStatusCodes(statusCodes: IntArray): List<Content> {
        return select(CONTENT, statusIn(statusCodes)).find()
    }

    private fun internalStatuses(includePlaceholders: Boolean): IntArray {
        // All statuses except SAVED, DOWNLOADING, PAUSED and ERROR that imply the book is in the download queue
        // and EXTERNAL because we only want to manage internal books here
        var storedContentStatus = intArrayOf(
            StatusContent.DOWNLOADED.code,
            StatusContent.MIGRATED.code,
            StatusContent.IGNORED.code,
            StatusContent.UNHANDLED_ERROR.code,
            StatusContent.CANCELED.code
        )
        if (includePlaceholders) storedContentStatus += StatusContent.PLACEHOLDER.code
        return storedContentStatus
    }

    fun selectAllInternalContentsQ(
        rootPath: String,
        favsOnly: Boolean,
        includePlaceholders: Boolean
    ): Query<Content> {
        var qc = statusIn(internalStatuses(includePlaceholders)) and
                Cond.startsWith(c("storageUri"), rootPath)
        if (favsOnly) qc = qc and Cond.eq(c("favourite"), true)
        return select(CONTENT, qc)
    }

    fun selectAllInternalContentsQ(rootPath: String, includePlaceholders: Boolean): Query<Content> {
        return select(
            CONTENT,
            statusIn(internalStatuses(includePlaceholders)) and
                    Cond.startsWith(c("storageUri"), rootPath)
        )
    }

    fun selectAllExternalContentsQ(): Query<Content> {
        return select(CONTENT, Cond.eq(c("status"), StatusContent.EXTERNAL.code))
    }

    fun selectAllErrorJsonBooksQ(): Query<Content> {
        return select(
            CONTENT,
            Cond.eq(c("status"), StatusContent.ERROR.code) and Cond.notEq(c("jsonUri"), "")
        )
    }

    fun selectAllQueueBooksQ(): Query<Content> {
        return select(CONTENT, isInQueue)
    }

    fun selectAllQueueBooksQ(rootPath: String): Query<Content> {
        return select(
            CONTENT,
            isInQueue and Cond.startsWith(c("storageUri"), rootPath)
        )
    }

    fun selectQueueUrls(site: Site): HashSet<String> {
        return select(CONTENT, isInQueue and Cond.eq(c("site"), site.code))
            .findStrings("dbUrl").toHashSet()
    }

    fun selectAllFlaggedContentsQ(): Query<Content> {
        return select(CONTENT, Cond.eq(c("isFlaggedForDeletion"), true))
    }

    fun selectAllFlaggedImgsQ(): Query<ImageFile> {
        return select(IMAGE, Cond.eq("isFlaggedForDeletion", true))
    }

    fun selectAllProcessedContentsQ(): Query<Content> {
        return select(CONTENT, Cond.eq(c("isBeingProcessed"), true))
    }

    private fun updateFlag(table: Table<*>, column: String, ids: LongArray, flag: Boolean) {
        if (ids.isEmpty()) return
        db.runInTransaction {
            ids.asList().chunked(5000).forEach { chunk ->
                exec(
                    "UPDATE ${table.name} SET $column = ? WHERE ${table.idColumn} IN (${chunk.joinToString(",")})",
                    if (flag) 1 else 0
                )
            }
        }
    }

    fun flagContentsForDeletion(ids: LongArray, flag: Boolean) {
        updateFlag(CONTENT, "isFlaggedForDeletion", ids, flag)
    }

    fun flagImagesForDeletion(ids: LongArray, flag: Boolean) {
        updateFlag(IMAGE, "isFlaggedForDeletion", ids, flag)
    }

    fun markContentsAsBeingProcessed(ids: LongArray, flag: Boolean) {
        updateFlag(CONTENT, "isBeingProcessed", ids, flag)
    }

    fun deleteContentById(contentId: Long) {
        deleteContentById(longArrayOf(contentId))
    }

    /**
     * Remove the given content and all related objects from the DB
     *
     * @param contentId IDs of the contents to be removed from the DB
     */
    fun deleteContentById(contentId: LongArray) {
        for (id in contentId) {
            db.runInTransaction {
                exec("DELETE FROM $IMAGE_T WHERE contentId = ?", id)
                exec("DELETE FROM $CHAPTER_T WHERE contentId = ?", id)
                exec("DELETE FROM $ERROR_T WHERE contentId = ?", id)

                // Clear links to all attributes
                // NB : Properly removing all attributes here is too costly, especially on large collections
                // It's done by calling cleanupOrphanAttributes
                exec("DELETE FROM $CONTENT_ATTR_T WHERE contentId = ?", id)

                // Delete corresponding groupItem
                val groupItems = select(GROUP_ITEM, Cond.eq("contentId", id)).find()
                for (groupItem in groupItems) {
                    // If we're not in the Custom grouping and it's the only item of its group, delete the group
                    val g = groupItem.linkedGroup
                    if (g != null && g.grouping != Grouping.CUSTOM && g.getItems().size < 2)
                        removeById(GROUP, g.id)
                    // Delete the item
                    removeById(GROUP_ITEM, groupItem.id)
                }
                exec("DELETE FROM $CONTENT_T WHERE id = ?", id) // Remove the content itself
            }
        }
    }

    /**
     * Cleanup all Attributes that don't have any backlink among content
     */
    fun cleanupOrphanAttributes() {
        db.runInTransaction {
            // Links to content that doesn't exist anymore
            exec("DELETE FROM $CONTENT_ATTR_T WHERE contentId NOT IN (SELECT id FROM $CONTENT_T)")
            val orphans =
                longs("SELECT dbId FROM $ATTR_T WHERE dbId NOT IN (SELECT attributeId FROM $CONTENT_ATTR_T)")
            if (orphans.isEmpty()) return@runInTransaction
            Timber.v(">> Found ${orphans.size} empty attributes")
            orphans.chunked(5000).forEach { chunk ->
                val list = chunk.joinToString(",")
                exec("DELETE FROM $LOCATION_T WHERE attributeId IN ($list)")
                exec("DELETE FROM $ATTR_T WHERE dbId IN ($list)")
            }
        }
    }

    /**
     * Cleanup all Chapters that aren't linked to any Content
     */
    fun cleanupOrphanChapters() {
        exec("DELETE FROM $CHAPTER_T WHERE contentId NOT IN (SELECT id FROM $CONTENT_T)")
    }

    /**
     * Cleanup all ImageFile that aren't linked to any Content
     */
    fun cleanupOrphanImageFiles() {
        exec("DELETE FROM $IMAGE_T WHERE contentId NOT IN (SELECT id FROM $CONTENT_T)")
    }

    fun selectQueueContents(): List<Content> {
        return selectQueueRecordsQ().find().mapNotNull { it.linkedContent }
    }

    fun selectQueueRecordsQ(): Query<QueueRecord> {
        return selectQueueRecordsQ(null, null)
    }

    fun selectQueueRecordsQ(query: String?, source: Site?): Query<QueueRecord> {
        var qc = Cond.TRUE
        if (!query.isNullOrEmpty() || source != null && source != Site.NONE) {
            val bundle = ContentSearchBundle()
            bundle.query = query ?: ""
            if (source != null && source != Site.NONE) {
                val sourceAttr: MutableSet<Attribute> = HashSet()
                sourceAttr.add(Attribute(source))
                bundle.attributes = buildSearchUri(sourceAttr, null, "", 0, 0).toString()
            }
            bundle.sortField = Settings.Value.ORDER_FIELD_NONE
            val contentIds = selectContentSearchId(
                bundle,
                LongArray(0),
                getQueueTabStatuses()
            )
            qc = Cond.oneOf("contentId", contentIds)
        }
        return select(QUEUE, qc, "$QUEUE_T.rank, $QUEUE_T.id")
    }

    fun isContentInQueue(c: Content): Boolean {
        return select(QUEUE, Cond.eq("contentId", c.id)).count() > 0
    }

    fun selectMaxQueueOrder(): Long {
        return select(QUEUE).max("rank")
    }

    fun insertQueue(contentId: Long, order: Int) {
        put(QueueRecord(contentId, order))
    }

    fun updateQueue(queue: List<QueueRecord>) {
        putAll(queue)
    }

    fun deleteQueueRecords(content: Content) {
        deleteQueueRecords(content.id)
    }

    fun deleteQueueRecords(queueIndex: Int) {
        removeById(QUEUE, selectQueueRecordsQ().find()[queueIndex].id)
    }

    fun deleteQueueRecords() {
        exec("DELETE FROM $QUEUE_T")
    }

    private fun deleteQueueRecords(contentId: Long) {
        select(QUEUE, Cond.eq("contentId", contentId)).findFirst()?.let {
            removeById(QUEUE, it.id)
        }
    }

    fun deleteQueueRecords(ids: LongArray) {
        removeByIds(QUEUE, ids)
    }

    fun selectVisibleContentQ(): Query<Content> {
        val bundle = ContentSearchBundle()
        bundle.sortField = Settings.Value.ORDER_FIELD_NONE
        return selectContentQ(
            bundle,
            LongArray(0),
            emptySet(),
            libraryStatus
        )
    }

    fun selectContentById(id: Long): Content? {
        return get(CONTENT, id)
    }

    fun selectContentById(ids: List<Long>): List<Content> {
        return getAll(CONTENT, ids)
    }

    private fun selectContentIdsByChapterUrl(url: String): LongArray {
        if (url.isEmpty()) return LongArray(0)
        return select(
            CHAPTER,
            Cond.notEq("url", "") and Cond.endsWith("url", url)
        ).findLongs("contentId")
    }

    private fun selectContentIdsByChapterUniqueId(id: String): LongArray {
        if (id.isEmpty()) return LongArray(0)
        return select(
            CHAPTER,
            Cond.notEq("uniqueId", "") and Cond.eqNoCase("uniqueId", id)
        ).findLongs("contentId")
    }

    // Find any book that has the given content URL _or_ a chapter with the given content URL _or_ has a cover starting with the given cover URL
    fun selectContentByUrlOrCover(
        site: Site,
        contentUrl: String,
        coverUrlStart: String = "",
        searchChapters: Boolean = true
    ): List<Content> {
        val siteCondition = Cond.eq(c("site"), site.code)
        val contentUrlCondition =
            Cond.notEq(c("dbUrl"), "") and Cond.eqNoCase(c("dbUrl"), contentUrl) and siteCondition

        val urlCondition = if (searchChapters) {
            val chapterUrlCondition =
                Cond.oneOf(c("id"), selectContentIdsByChapterUrl(contentUrl)) and siteCondition
            contentUrlCondition or chapterUrlCondition
        } else contentUrlCondition

        return if (coverUrlStart.isNotBlank()) {
            val coverCondition = Cond.notEq(c("coverImageUrl"), "") and
                    Cond.startsWith(c("coverImageUrl"), coverUrlStart) and siteCondition
            select(CONTENT, urlCondition or coverCondition).find()
        } else
            select(CONTENT, urlCondition).find()
    }

    fun selectContentsByQtyPageAndSize(qtyPage: Int, size: Long): Set<Content> {
        return select(
            CONTENT,
            Cond.eq(c("size"), size) and Cond.eq(c("qtyPages"), qtyPage)
        ).find().toSet()
    }

    fun selectContentsByUniqueId(site: Site, id: String): Set<Content> {
        val siteCondition = Cond.eq(c("site"), site.code)
        val contentIdCondition = Cond.notEq(c("uniqueSiteId"), "") and
                Cond.eqNoCase(c("uniqueSiteId"), id) and siteCondition
        val chapterIdCondition =
            Cond.oneOf(c("id"), selectContentIdsByChapterUniqueId(id)) and siteCondition
        return select(CONTENT, contentIdCondition or chapterIdCondition).find().toSet()
    }

    fun selectAllContentUrls(siteCode: Int): Set<String> {
        return select(
            CONTENT,
            Cond.eq(c("site"), siteCode) and statusIn(libraryStatus) and
                    Cond.notEq(c("dbUrl"), "")
        ).findStrings("dbUrl").toHashSet()
    }

    fun selectAllMergedContentUrls(site: Site): Set<String> {
        return select(CHAPTER, Cond.startsWith("url", site.url)).findStrings("url").toHashSet()
    }

    fun selectContentEndWithStorageUri(folderUriEnd: String, onlyFlagged: Boolean): Content? {
        var qc = Cond.endsWith(c("storageUri"), folderUriEnd)
        if (onlyFlagged) qc = qc and Cond.eq(c("isFlaggedForDeletion"), true)
        return select(CONTENT, qc).findFirst()
    }

    fun selectContentStartWithStorageUri(folderUri: String): List<Content> {
        return select(CONTENT, Cond.startsWith(c("storageUri"), folderUri)).find()
    }

    private fun getIdsFromAttributes(attrs: Set<Attribute>, combinationMode: Int): LongArray {
        if (attrs.isEmpty()) return LongArray(0)
        val firstAttr = attrs.firstOrNull()
        return if (firstAttr != null && firstAttr.isExcluded) {
            val filteredBooks = selectFilteredContent(attrs, combinationMode)

            // Find all content positively matching the given attributes
            // TODO... but the attrs are already negative ^^"
            // Extract sites from them
            longs(
                "SELECT DISTINCT site FROM $CONTENT_T WHERE ${statusIn(libraryStatus).sql} AND " +
                        Cond.oneOf("id", filteredBooks).sql
            ).toLongArray()
        } else {
            attrs.map { it.id }.toLongArray()
        }
    }

    private fun getSortOrder(orderField: Int, orderDesc: Boolean): String {
        // Random ordering is implemented post-query
        // Custom ordering depends on another "table"; implemented post-query
        // Average size is a calculated value, not a stored value; implemented post-query
        if (orderField == Settings.Value.ORDER_FIELD_RANDOM
            || orderField == Settings.Value.ORDER_FIELD_CUSTOM
            || orderField == Settings.Value.ORDER_FIELD_AVG_SIZE
        ) return c("id")

        val field = getPropertyFromField(orderField) ?: return c("id")
        val dir = if (orderDesc) " DESC" else ""
        val result = StringBuilder("$field$dir")

        // Specifics sub-sorting fields when ordering by reads
        if (orderField == Settings.Value.ORDER_FIELD_READS) {
            if (orderDesc) result.append(", ${c("lastReadDate")} DESC")
            else result.append(", ${c("lastReadDate")}, ${c("downloadDate")} DESC")
        }
        // Make paging deterministic
        result.append(", ${c("id")}")
        return result.toString()
    }

    private fun getPropertyFromField(prefsFieldCode: Int): String? {
        return when (prefsFieldCode) {
            // ObjectBox sorted strings case-insensitively
            Settings.Value.ORDER_FIELD_TITLE -> "${c("title")} COLLATE NOCASE"
            Settings.Value.ORDER_FIELD_ARTIST -> "${c("dbAuthor")} COLLATE NOCASE"
            Settings.Value.ORDER_FIELD_NB_PAGES -> c("qtyPages")
            Settings.Value.ORDER_FIELD_DOWNLOAD_PROCESSING_DATE -> c("downloadDate")
            Settings.Value.ORDER_FIELD_DOWNLOAD_COMPLETION_DATE -> c("downloadCompletionDate")
            Settings.Value.ORDER_FIELD_UPLOAD_DATE -> c("uploadDate")
            Settings.Value.ORDER_FIELD_READ_DATE -> c("lastReadDate")
            Settings.Value.ORDER_FIELD_READS -> c("reads")
            Settings.Value.ORDER_FIELD_SIZE -> c("size")
            Settings.Value.ORDER_FIELD_READ_PROGRESS -> c("readProgress")
            else -> null
        }
    }

    fun selectNoContentQ(): Query<Content> {
        return select(CONTENT, Cond.FALSE)
    }

    // Wrap selectContentQ around ORDER BY GroupItem.order; can only use Ids as output
    fun selectContentGroupOrderIds(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        metadata: Set<Attribute>?,
        statuses: IntArray = libraryStatus,
        additionalIds: LongArray = LongArray(0),
        exclusionIds: LongArray = LongArray(0)
    ): LongArray {
        if (searchBundle.sortField != Settings.Value.ORDER_FIELD_CUSTOM)
            throw Exception("Call reserved for CUSTOM ordering")

        // Pre-filter and order on GroupItem
        var qc = Cond.TRUE
        if (searchBundle.groupId > 0) {
            qc = if (dynamicGroupContentIds.isEmpty()) Cond.eq("gi.groupId", searchBundle.groupId)
            else Cond.oneOf("gi.contentId", dynamicGroupContentIds)
        }
        val contentQc = selectContentCond(
            searchBundle,
            dynamicGroupContentIds,
            metadata,
            statuses,
            additionalIds,
            exclusionIds
        )
        val dir = if (searchBundle.sortDesc) " DESC" else ""
        val where = qc and contentQc
        return longs(
            SimpleSQLiteQuery(
                "SELECT gi.contentId FROM $GROUP_ITEM_T gi JOIN $CONTENT_T ON $CONTENT_T.id = gi.contentId " +
                        "WHERE ${where.sql} ORDER BY gi.orderIndex$dir, gi.id",
                where.args.toTypedArray()
            )
        ).toLongArray()
    }

    private fun selectContentCond(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        metadata: Set<Attribute>?,
        statuses: IntArray,
        additionalIds: LongArray,
        exclusionIds: LongArray
    ): Cond {
        val metadataMap = AttributeMap()
        metadata?.let { metadataMap.addAll(it) }
        val hasFullTextQuery = searchBundle.query.isNotEmpty()
        val hasSiteFilter = !metadataMap[AttributeType.SOURCE].isNullOrEmpty()
        val hasTagFilter = metadataMap.keys.size > if (hasSiteFilter) 1 else 0

        // Baseline
        var qcBase = initContentQC(searchBundle, dynamicGroupContentIds, statuses)

        // Attributes
        if (hasSiteFilter || hasTagFilter) {
            var qcAttrs: Cond? = null

            // Filter on given SOURCE attribute
            if (hasSiteFilter)
                metadataMap[AttributeType.SOURCE]?.let { sources ->
                    qcAttrs = Cond.oneOf(
                        c("site"),
                        getIdsFromAttributes(sources, searchBundle.combinationMode)
                    )
                }

            // Filter on given non-SOURCE attributes
            if (hasTagFilter) {
                for ((attrType, attrs) in metadataMap) {
                    // Source is not a "real" attribute in database and has been taken care of above
                    if (attrs.isNotEmpty() && attrType != AttributeType.SOURCE) {
                        val qc = Cond.oneOf(
                            c("id"),
                            selectFilteredContent(attrs, searchBundle.combinationMode)
                        )
                        qcAttrs = qcAttrs?.let {
                            if (Settings.Value.SEARCH_COMBINATION_AND == searchBundle.combinationMode) it and qc
                            else it or qc
                        } ?: qc
                    }
                }
            }

            qcAttrs?.let { qcBase = qcBase and it }
        }

        var qcFinal = qcBase

        // Full text search
        if (hasFullTextQuery) {
            // Search inside content title & unique ID
            var qcFullText = Cond.contains(c("title"), searchBundle.query) or
                    Cond.eqNoCase(c("uniqueSiteId"), searchBundle.query)

            // Search inside attributes
            if (additionalIds.isNotEmpty())
                qcFullText = qcFullText or Cond.oneOf(c("id"), additionalIds)

            qcFinal = qcBase and qcFullText
        }

        // Exclude exclusions
        if (exclusionIds.isNotEmpty())
            qcFinal = qcFinal and Cond.notOneOf(c("id"), exclusionIds)

        // Filtering
        qcFinal = applyContentLocationFilter(
            qcFinal,
            Location.entries.first { it.value == searchBundle.location })
        qcFinal = applyContentTypeFilter(
            qcFinal,
            Type.entries.first { it.value == searchBundle.contentType })
        return qcFinal
    }

    fun selectContentQ(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        metadata: Set<Attribute>?,
        statuses: IntArray = libraryStatus,
        additionalIds: LongArray = LongArray(0),
        exclusionIds: LongArray = LongArray(0)
    ): Query<Content> {
        var qc = selectContentCond(
            searchBundle,
            dynamicGroupContentIds,
            metadata,
            statuses,
            additionalIds,
            exclusionIds
        )
        if (searchBundle.filterPageFavourites) qc = qc and hasFavouritePages
        return select(
            CONTENT,
            qc,
            getSortOrder(searchBundle.sortField, searchBundle.sortDesc)
        )
    }

    private fun selectContentFullTextAttributesQ(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        statuses: IntArray
    ): LongArray {
        val result: MutableSet<Long> = HashSet()
        // Full-text search attributes; combine with AND logic

        searchBundle.query.split(",").map { it.trim() }.forEach { fullTextQuery ->
            var qc = initContentQC(searchBundle, dynamicGroupContentIds, statuses)
            if (searchBundle.filterPageFavourites) qc = qc and hasFavouritePages
            val nameCond = Cond.contains("a.name", fullTextQuery)
            qc = qc and Cond(
                "EXISTS (SELECT 1 FROM $CONTENT_ATTR_T ca JOIN $ATTR_T a ON a.dbId = ca.attributeId " +
                        "WHERE ca.contentId = $CONTENT_T.id AND ${nameCond.sql})", nameCond.args
            )
            select(CONTENT, qc).findIds().toSet().let {
                if (result.isEmpty()) result.addAll(it)
                else result.retainAll(it)
            }
        }
        return result.toLongArray()
    }

    private fun initContentQC(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        statuses: IntArray
    ): Cond {
        var qc = statusIn(statuses)
        if (searchBundle.filterBookFavourites) qc = qc and Cond.eq(c("favourite"), true)
        else if (searchBundle.filterBookNonFavourites) qc = qc and Cond.eq(c("favourite"), false)
        if (searchBundle.filterBookCompleted) qc = qc and Cond.eq(c("completed"), true)
        else if (searchBundle.filterBookNotCompleted) qc = qc and Cond.eq(c("completed"), false)
        if (searchBundle.filterRating > -1)
            qc = qc and Cond.eq(c("rating"), searchBundle.filterRating)
        if (searchBundle.groupId > 0)
            qc = applyContentGroupFilter(qc, searchBundle.groupId, dynamicGroupContentIds)
        return qc
    }

    /**
     * Full-text search on content _and_ attributes
     */
    fun selectContentFullTextQ(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        status: IntArray = libraryStatus
    ): Query<Content> {
        // Full-text search on attributes if applicable
        val ids = if (searchBundle.query.isNotEmpty())
            selectContentFullTextAttributesQ(
                searchBundle,
                dynamicGroupContentIds,
                status
            )
        else LongArray(0)

        // Search content taking attributes into account
        val metadata: Set<Attribute> = parseSearchUri(searchBundle.attributes).attributes
        return selectContentQ(searchBundle, dynamicGroupContentIds, metadata, status, ids)
    }

    /**
     * Full-text search on content _and_ attributes
     */
    fun selectContentFullTextIds(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        status: IntArray = libraryStatus
    ): LongArray {
        // Full-text search on attributes if applicable
        val ids = if (searchBundle.query.isNotEmpty())
            selectContentFullTextAttributesQ(
                searchBundle,
                dynamicGroupContentIds,
                status
            )
        else LongArray(0)

        // Search content taking attributes into account
        val metadata: Set<Attribute> = parseSearchUri(searchBundle.attributes).attributes

        return selectContentGroupOrderIds(
            searchBundle,
            dynamicGroupContentIds,
            metadata,
            status,
            ids
        )
    }

    fun getShuffledIds(): List<Long> {
        return select(SHUFFLE).findLongs("contentId").toList()
    }

    fun shuffleContentIds() {
        db.runInTransaction {
            // Clear previous shuffled list
            exec("DELETE FROM $SHUFFLE_T")
            // Populate with a new list
            val allBooksIds = selectStoredContentQ(
                false,
                -1,
                false
            ).findIds().toMutableList()
            allBooksIds.shuffle(Random(getSeed(SEED_CONTENT)))
            putAll(allBooksIds.map { ShuffleRecord(contentId = it) })
        }
    }

    private fun shuffleRandomSortId(query: Query<Content>): LongArray {
        val queryIds = query.findIds().toMutableSet()
        val shuffleIds = getShuffledIds()
        val shuffledSet = LinkedHashSet<Long>(shuffleIds.size)
        shuffledSet.addAll(shuffleIds)

        // Keep common IDs
        shuffledSet.retainAll(queryIds)

        // Isolate new IDs that have never been shuffled and append them at the end
        if (shuffledSet.size < queryIds.size) {
            queryIds.removeAll(shuffledSet)
            shuffledSet.addAll(queryIds)
        }
        return shuffledSet.toLongArray()
    }

    private fun selectIdsWithAttributeType(type: AttributeType): LongArray {
        return select(CONTENT, statusIn(libraryStatus) and hasAttribute(type)).findIds()
    }

    fun selectContentSearchId(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        status: IntArray
    ): LongArray {
        // Full-text search on attributes if applicable
        val attributeIds = if (searchBundle.query.isNotEmpty())
            selectContentFullTextAttributesQ(
                searchBundle,
                dynamicGroupContentIds,
                status
            )
        else LongArray(0)

        // Excluded content if applicable
        val excludedIds = HashSet<Long>()
        if (searchBundle.excludedAttributeTypes?.isNotEmpty() ?: false) {
            searchBundle.excludedAttributeTypes!!
                .map { AttributeType.searchByCode(it) }.filterNotNull()
                .forEach { excludedIds.addAll(selectIdsWithAttributeType(it).toSet()) }
        }

        // Search content taking attributes into account
        val query = selectContentQ(
            searchBundle,
            dynamicGroupContentIds,
            parseSearchUri(searchBundle.attributes).attributes,
            status,
            attributeIds,
            exclusionIds = excludedIds.toLongArray()
        )
        return if (Settings.Value.ORDER_FIELD_RANDOM == searchBundle.sortField) {
            shuffleRandomSortId(query)
        } else if (Settings.Value.ORDER_FIELD_AVG_SIZE == searchBundle.sortField) {
            selectIdsByAverageSize(query, searchBundle.sortDesc)
        } else {
            query.findIds()
        }
    }

    /**
     * IDs of the results of the given query, sorted by average page size
     */
    fun selectIdsByAverageSize(query: Query<Content>, sortDesc: Boolean): LongArray {
        val weighedResults = ArrayList<Pair<Float, Long>>()
        query.forEach { weighedResults.add(Pair(it.size / (1f * it.qtyPages), it.id)) }
        if (sortDesc) weighedResults.sortByDescending { it.first }
        else weighedResults.sortBy { it.first }
        return weighedResults.map { it.second }.toLongArray()
    }

    private fun selectFilteredContent(groupId: Long): LongArray {
        if (groupId < 1) return LongArray(0)
        return longs(
            "SELECT DISTINCT contentId FROM $GROUP_ITEM_T WHERE groupId = ? " +
                    "AND contentId IN (SELECT id FROM $CONTENT_T) ORDER BY contentId", groupId
        ).toLongArray()
    }

    private fun selectFilteredContent(attrs: Set<Attribute>, combinationMode: Int): LongArray {
        return selectFilteredContent(
            -1,
            LongArray(0),
            attrs,
            combinationMode,
            Location.ANY,
            Type.ANY
        )
    }

    private fun selectFilteredContent(
        groupId: Long,
        dynamicGroupContentIds: LongArray,
        attributesFilter: Set<Attribute>?,
        combinationMode: Int,
        location: Location,
        contentType: Type
    ): LongArray {
        val attrs = attributesFilter ?: emptySet()
        if (attrs.isEmpty() && groupId < 1 && Location.ANY == location && Type.ANY == contentType)
            return LongArray(0)

        var baseQc = statusIn(libraryStatus)
        if (groupId > 0) baseQc = applyContentGroupFilter(baseQc, groupId, dynamicGroupContentIds)
        baseQc = applyContentLocationFilter(baseQc, location)
        baseQc = applyContentTypeFilter(baseQc, contentType)

        // 1- Handle simple case where no attributes have been selected
        // 2- Prepare first iteration for exclusion mode
        // If first tag is to be excluded, start with the whole database and _remove_ IDs (inverse logic)
        var idsFullAsSet: MutableSet<Long> = HashSet()
        if (attrs.isEmpty() || attrs.firstOrNull()?.isExcluded ?: false) {
            val idsFull = select(CONTENT, baseQc).findIds()
            // No attribute => one can leave now
            if (attrs.isEmpty()) return idsFull
            else idsFullAsSet = idsFull.toMutableSet()
        }

        // Cumulative query loop
        // Each iteration restricts the results of the next because advanced search uses an AND logic
        var results: MutableSet<Long> = HashSet()
        for (attr in attrs) {
            val ids = if (attr.type == AttributeType.SOURCE) {
                // Source is not an actual Attribute of the data model
                select(CONTENT, baseQc and Cond.eq(c("site"), attr.id)).findIds()
            } else {
                select(CONTENT, baseQc and hasAttribute(attr.type, attr.name)).findIds()
            }
            if (results.isEmpty()) { // First iteration
                // If first tag is to be excluded, start trimming results
                results = if (attr.isExcluded) {
                    idsFullAsSet.removeAll(ids.toSet())
                    idsFullAsSet
                } else ids.toMutableSet() // AND and OR logic
            } else {
                // Filter results with newly found IDs (only common IDs should stay)
                val idsAsSet = ids.toSet()
                // Remove ids that fit the attribute from results
                if (attr.isExcluded) results.removeAll(idsAsSet)
                else if (Settings.Value.SEARCH_COMBINATION_AND == combinationMode)
                    results.retainAll(idsAsSet)
                else results.addAll(idsAsSet)
            }
        }
        return results.toLongArray()
    }

    private val hasFavouritePages = Cond(
        "EXISTS (SELECT 1 FROM $IMAGE_T i WHERE i.contentId = $CONTENT_T.id AND i.favourite = 1)"
    )

    fun selectAvailableSources(): List<Attribute> {
        return selectAvailableSources(
            -1,
            LongArray(0),
            null,
            Location.ANY,
            Type.ANY,
            false,
            Settings.Value.SEARCH_COMBINATION_AND
        )
    }

    fun selectAvailableSources(
        groupId: Long,
        dynamicGroupContentIds: LongArray,
        filter: Set<Attribute>?,
        location: Location,
        contentType: Type,
        includeFreeAttrs: Boolean,
        combinationMode: Int
    ): List<Attribute> {
        var qc = statusIn(libraryStatus)
        if (groupId > 0) qc = applyContentGroupFilter(qc, groupId, dynamicGroupContentIds)
        qc = applyContentLocationFilter(qc, location)
        qc = applyContentTypeFilter(qc, contentType)

        if (Settings.Value.SEARCH_COMBINATION_AND == combinationMode && !filter.isNullOrEmpty()) {
            val metadataMap = AttributeMap()
            metadataMap.addAll(filter)
            val params = metadataMap[AttributeType.SOURCE]
            if (!params.isNullOrEmpty())
                qc = qc and Cond.oneOf(c("site"), getIdsFromAttributes(params, combinationMode))
            for ((attrType, attrs) in metadataMap) {
                if (attrType != AttributeType.SOURCE) { // Not a "real" attribute in database
                    if (attrs.isNotEmpty() && !includeFreeAttrs)
                        qc = qc and Cond.oneOf(
                            c("id"),
                            selectFilteredContent(attrs, combinationMode)
                        )
                }
            }
        }

        // Group and count by source
        val counts = db.raw().pairs(
            SimpleSQLiteQuery(
                "SELECT site AS a, COUNT(*) AS b FROM $CONTENT_T WHERE ${qc.sql} GROUP BY site",
                qc.args.toTypedArray()
            )
        )
        val result = counts.map {
            val site = Site.searchByCode(it.a.toInt())
            val attr = Attribute(site)
            attr.externalId = site.code
            attr.count = it.b.toInt()
            attr
        }
        // Order by count desc
        return result.sortedBy { -it.count }
    }

    fun selectErrorContentQ(): Query<Content> {
        return select(
            CONTENT,
            Cond.eq(c("status"), StatusContent.ERROR.code),
            "${c("downloadDate")} DESC, ${c("id")}"
        )
    }

    fun selectContentByDlDate(minDays: Int, maxDays: Int): List<Content> {
        val qc = applyContentDownloadDateFilter(statusIn(libraryStatus), minDays, maxDays)
        return select(CONTENT, qc).find()
    }

    private fun applyContentGroupFilter(
        qc: Cond,
        groupId: Long,
        dynamicGroupContentIds: LongArray
    ): Cond {
        return if (dynamicGroupContentIds.isEmpty()) {
            val group = get(GROUP, groupId)
            if (group != null && group.grouping == Grouping.DL_DATE) // According to days since download date
                applyContentDownloadDateFilter(qc, group.propertyMin, group.propertyMax)
            else if (group != null && group.isUngroupedGroup) // Ungrouped = Books with no CUSTOM group attached
                qc and Cond.notOneOf(c("id"), selectCustomGroupedContent())
            else  // Direct link to group
                qc and Cond.oneOf(c("id"), selectFilteredContent(groupId))
        } else { // Dynamic group
            qc and Cond.oneOf(c("id"), dynamicGroupContentIds)
        }
    }

    private fun applyContentDownloadDateFilter(qc: Cond, minDays: Int, maxDays: Int): Cond {
        val today = Instant.now().toEpochMilli()
        val minDownloadDate = today - maxDays * DAY_IN_MILLIS
        val maxDownloadDate = today - minDays * DAY_IN_MILLIS
        return qc and Cond.between(c("downloadDate"), minDownloadDate, maxDownloadDate)
    }


    // == ATTRIBUTES

    fun insertAttribute(attr: Attribute): Long {
        return put(attr)
    }

    fun selectAttribute(id: Long): Attribute? {
        return get(ATTRIBUTE, id)
    }

    /**
     * Attributes linked to content in the library (optionally restricted to the given content)
     */
    private fun linkedToLibraryContent(filteredContent: LongArray): Cond {
        val idCond = if (filteredContent.isNotEmpty())
            " AND " + Cond.oneOf("lc.id", filteredContent).sql else ""
        return Cond(
            "EXISTS (SELECT 1 FROM $CONTENT_ATTR_T lca JOIN $CONTENT_T lc ON lc.id = lca.contentId " +
                    "WHERE lca.attributeId = $ATTR_T.dbId AND ${Cond.oneOf("lc.status", libraryStatus).sql}$idCond)"
        )
    }

    private fun queryAvailableAttributesQ(
        type: AttributeType,
        textFilter: String?,
        filteredContent: LongArray,
        includeFreeAttrs: Boolean
    ): Query<Attribute> {
        var qc = Cond.eq("$ATTR_T.type", type.code)
        if (textFilter != null && textFilter.trim().isNotEmpty())
            qc = qc and Cond.contains("$ATTR_T.name", textFilter.trim())
        if (!includeFreeAttrs) qc = qc and linkedToLibraryContent(filteredContent)
        return select(ATTRIBUTE, qc)
    }

    fun countAvailableAttributes(
        type: AttributeType,
        groupId: Long,
        dynamicGroupContentIds: LongArray,
        attributeFilter: Set<Attribute>?,
        location: Location,
        contentType: Type,
        includeFreeAttrs: Boolean,
        filter: String?,
        combinationMode: Int
    ): Long {
        val filteredContent =
            if (includeFreeAttrs || Settings.Value.SEARCH_COMBINATION_OR == combinationMode)
                LongArray(0)
            else selectFilteredContent(
                groupId,
                dynamicGroupContentIds,
                attributeFilter,
                combinationMode,
                location,
                contentType
            )
        return queryAvailableAttributesQ(
            type,
            filter,
            filteredContent,
            includeFreeAttrs
        ).count()
    }

    // In our case, limit() argument has to be human-readable -> no issue concerning its type staying in the int range
    fun selectAvailableAttributes(
        type: AttributeType,
        groupId: Long,
        dynamicGroupContentIds: LongArray,
        attributeFilter: Set<Attribute>?,
        location: Location,
        contentType: Type,
        includeFreeAttrs: Boolean,
        filter: String?,
        sortOrder: Int,
        page: Int,
        itemsPerPage: Int,
        searchAttrCount: Boolean,
        combinationMode: Int
    ): List<Attribute> {
        val filteredContent =
            if (includeFreeAttrs || Settings.Value.SEARCH_COMBINATION_OR == combinationMode)
                LongArray(0)
            else selectFilteredContent(
                groupId,
                dynamicGroupContentIds,
                attributeFilter,
                combinationMode,
                location,
                contentType
            )

        if (filteredContent.isEmpty() && !attributeFilter.isNullOrEmpty() && !includeFreeAttrs && Settings.Value.SEARCH_COMBINATION_OR != combinationMode)
            return emptyList()

        val result = queryAvailableAttributesQ(
            type,
            filter,
            filteredContent,
            includeFreeAttrs
        ).find()

        // Compute attribute count for sorting
        if (searchAttrCount) {
            val counts = countAttributesContents(result.map { it.id }, filteredContent)
            result.forEach { it.count = counts[it.id] ?: 0 }
        }

        // Apply sort order
        var s = result.asSequence()
        s = if (Settings.Value.SEARCH_ORDER_ATTRIBUTES_ALPHABETIC == sortOrder) {
            s.sortedBy { -it.count }.sortedBy { it.name }
        } else {
            s.sortedBy { it.name }.sortedBy { -it.count }
        }
        // Apply paging on sorted items
        if (itemsPerPage > 0) {
            val start = (page - 1) * itemsPerPage
            s = s.take(page * itemsPerPage).drop(start)
        }
        return s.toList()
    }

    /**
     * Number of library books linked to each of the given attributes
     */
    private fun countAttributesContents(
        attrIds: List<Long>,
        filteredContentIds: LongArray
    ): Map<Long, Int> {
        if (attrIds.isEmpty()) return emptyMap()
        val result = HashMap<Long, Int>()
        val idCond = if (filteredContentIds.isNotEmpty())
            " AND " + Cond.oneOf("c.id", filteredContentIds).sql else ""
        attrIds.chunked(5000).forEach { chunk ->
            db.raw().pairs(
                SimpleSQLiteQuery(
                    "SELECT ca.attributeId AS a, COUNT(*) AS b FROM $CONTENT_ATTR_T ca " +
                            "JOIN $CONTENT_T c ON c.id = ca.contentId " +
                            "WHERE ${Cond.oneOf("ca.attributeId", chunk).sql} " +
                            "AND ${Cond.oneOf("c.status", libraryStatus).sql}$idCond " +
                            "GROUP BY ca.attributeId"
                )
            ).forEach { result[it.a] = it.b.toInt() }
        }
        return result
    }

    fun countAvailableAttributesPerType(): SparseIntArray {
        return countAvailableAttributesPerType(
            -1,
            LongArray(0),
            null,
            Location.ANY,
            Type.ANY,
            Settings.Value.SEARCH_COMBINATION_AND
        )
    }

    fun countAvailableAttributesPerType(
        groupId: Long,
        dynamicGroupContentIds: LongArray,
        attributeFilter: Set<Attribute>?,
        location: Location,
        contentType: Type,
        combinationMode: Int
    ): SparseIntArray {
        // Get Content filtered by current selection
        val filteredContent =
            if (Settings.Value.SEARCH_COMBINATION_OR == combinationMode) LongArray(0)
            else
                selectFilteredContent(
                    groupId,
                    dynamicGroupContentIds,
                    attributeFilter,
                    combinationMode,
                    location,
                    contentType
                )

        // Count available attributes of the resulting content list, per type
        val counts = db.raw().pairs(
            SimpleSQLiteQuery(
                "SELECT type AS a, COUNT(*) AS b FROM $ATTR_T WHERE " +
                        linkedToLibraryContent(filteredContent).sql + " GROUP BY type"
            )
        )
        val result = SparseIntArray()
        counts.sortedBy { it.a }.forEach { result.append(it.a.toInt(), it.b.toInt()) }
        return result
    }

    fun selectContentWithTitle(word: String, contentStatusCodes: IntArray): List<Content> {
        return select(
            CONTENT,
            Cond.contains(c("title"), word) and statusIn(contentStatusCodes)
        ).find()
    }

    private fun applyContentLocationFilter(qc: Cond, location: Location): Cond {
        return when (location) {
            Location.PRIMARY -> qc and Cond.notEq(c("status"), StatusContent.EXTERNAL.code)
            Location.PRIMARY_1 -> {
                var root = Settings.getStorageUri(StorageLocation.PRIMARY_1)
                if (root.isEmpty()) root = "FAIL" // Auto-fails condition
                qc and Cond.startsWith(c("storageUri"), root)
            }

            Location.PRIMARY_2 -> {
                var root = Settings.getStorageUri(StorageLocation.PRIMARY_2)
                if (root.isEmpty()) root = "FAIL" // Auto-fails condition
                qc and Cond.startsWith(c("storageUri"), root)
            }

            Location.EXTERNAL -> qc and Cond.eq(c("status"), StatusContent.EXTERNAL.code)
            else -> qc
        }
    }

    private fun applyContentTypeFilter(qc: Cond, contentType: Type): Cond {
        return when (contentType) {
            Type.STREAMED -> qc and Cond.eq(c("downloadMode"), DownloadMode.STREAM.value)

            Type.ARCHIVE -> {
                var combinedCondition: Cond? = null
                for (ext in getSupportedExtensions()) {
                    val extCond = Cond.endsWith(c("storageUri"), ext)
                    combinedCondition = combinedCondition?.let { it or extCond } ?: extCond
                }
                if (combinedCondition != null) qc and combinedCondition else qc
            }

            Type.PDF -> qc and Cond.endsWith(c("storageUri"), "pdf")

            Type.PLACEHOLDER -> qc and Cond.eq(c("status"), StatusContent.PLACEHOLDER.code)
            Type.FOLDER -> {
                // TODO : Should also not be an archive
                qc and Cond.eq(c("downloadMode"), DownloadMode.DOWNLOAD.value) and
                        Cond.notEq(c("status"), StatusContent.PLACEHOLDER.code)
            }

            Type.ANY -> qc
        }
    }


    // == IMAGES

    fun updateImageFileStatusParamsMimeTypeUriSize(image: ImageFile) {
        get(IMAGE, image.id)?.let { img ->
            img.status = image.status
            img.downloadParams = image.downloadParams
            img.fileUri = image.fileUri
            img.size = image.size
            put(img)
        }
    }

    fun updateImageContentStatus(
        contentId: Long,
        updateFrom: StatusContent?,
        updateTo: StatusContent
    ) {
        if (updateFrom != null)
            exec(
                "UPDATE $IMAGE_T SET status = ? WHERE contentId = ? AND status = ?",
                updateTo.code, contentId, updateFrom.code
            )
        else
            exec(
                "UPDATE $IMAGE_T SET status = ? WHERE contentId = ?",
                updateTo.code, contentId
            )
    }

    fun updateImageFileUri(locations: Map<Long, String>) {
        db.runInTransaction {
            locations.forEach { (id, uri) ->
                exec("UPDATE $IMAGE_T SET dbFileUri = ? WHERE id = ?", uri, id)
            }
        }
    }

    fun selectAllFavouritePagesQ(): Query<ImageFile> {
        return select(IMAGE, Cond.eq("favourite", true))
    }

    fun selectPrimaryMemoryUsagePerSource(rootPath: String?): Map<Site, Pair<Int, Long>> {
        return selectMemoryUsagePerSource(
            intArrayOf(
                StatusContent.DOWNLOADED.code,
                StatusContent.MIGRATED.code
            ), rootPath
        )
    }

    fun selectExternalMemoryUsagePerSource(): Map<Site, Pair<Int, Long>> {
        return selectMemoryUsagePerSource(intArrayOf(StatusContent.EXTERNAL.code), "")
    }

    private fun selectMemoryUsagePerSource(
        statusCodes: IntArray,
        rootPath: String?
    ): Map<Site, Pair<Int, Long>> {
        var qc = statusIn(statusCodes)
        if (!rootPath.isNullOrEmpty()) qc = qc and Cond.startsWith(c("storageUri"), rootPath)
        val result: MutableMap<Site, Pair<Int, Long>> = EnumMap(Site::class.java)
        db.raw().triples(
            SimpleSQLiteQuery(
                "SELECT site AS a, COUNT(*) AS b, TOTAL(size) AS c FROM $CONTENT_T " +
                        "WHERE ${qc.sql} GROUP BY site",
                qc.args.toTypedArray()
            )
        ).forEach { result[Site.searchByCode(it.a.toInt())] = Pair(it.b.toInt(), it.c) }
        return result
    }

    fun countTransformedPages(contentIds: LongArray): Long {
        return select(
            IMAGE,
            Cond.eq("isTransformed", true) and Cond.oneOf("contentId", contentIds)
        ).count()
    }

    fun insertErrorRecord(record: ErrorRecord) {
        put(record)
    }

    fun selectErrorRecordByContentId(contentId: Long): List<ErrorRecord> {
        return select(ERROR, Cond.eq("contentId", contentId)).find()
    }

    fun deleteErrorRecords(contentId: Long) {
        exec("DELETE FROM $ERROR_T WHERE contentId = ?", contentId)
    }

    fun updateImageFile(img: ImageFile) {
        if (img.id > 0) put(img)
    }

    fun insertImageFile(img: ImageFile): Long {
        return put(img)
    }

    private fun deleteImageFiles(contentId: Long) {
        exec("DELETE FROM $IMAGE_T WHERE contentId = ?", contentId)
    }

    fun deleteImageFiles(images: List<ImageFile>?) {
        if (images.isNullOrEmpty()) return
        removeByIds(IMAGE, images.map { it.id }.toLongArray())
    }

    fun insertImageFiles(imgs: List<ImageFile>) {
        putAll(imgs)
    }

    fun replaceImageFiles(contentId: Long, newList: List<ImageFile>) {
        db.runInTransaction {
            deleteImageFiles(contentId)
            newList.forEach { it.contentId = contentId }
            insertImageFiles(newList)
        }
    }

    fun selectImageFile(id: Long): ImageFile? {
        return get(IMAGE, id)
    }

    fun selectImageFiles(id: LongArray): List<ImageFile> {
        return getAll(IMAGE, id.asList())
    }

    fun selectChapterImageFiles(id: LongArray): List<ImageFile> {
        return select(IMAGE, Cond.oneOf("chapterId", id), "dbOrder, id").find()
    }

    fun selectImagesFromContentQ(id: Long, downloadedOnly: Boolean): Query<ImageFile> {
        var qc = Cond.eq("contentId", id)
        if (downloadedOnly) {
            qc = qc and Cond.oneOf(
                "$IMAGE_T.status",
                intArrayOf(
                    StatusContent.DOWNLOADED.code,
                    StatusContent.EXTERNAL.code,
                    StatusContent.ONLINE.code,
                    StatusContent.PLACEHOLDER.code,
                    StatusContent.STORAGE_RESOURCE.code
                )
            )
        }
        return select(IMAGE, qc, "dbOrder, id")
    }


    // == SITE HISTORY

    fun addSiteHistory(site: Site, url: String, timestamp: Long) {
        db.runInTransaction {
            val siteHistory = selectHistory(site).sortedBy { it.timestamp }

            // Always keep 5 items in history
            val extraEntries = siteHistory.size - 4
            for (i in 0..<extraEntries) removeById(HISTORY, siteHistory[i].id)

            put(SiteHistory(site = site, url = url, timestamp = timestamp))
        }
    }

    fun selectHistory(s: Site): List<SiteHistory> {
        return select(HISTORY, Cond.eq("site", s.code)).find()
    }

    fun selectHistory(): List<SiteHistory> {
        return select(HISTORY).find()
    }


    // == BOOKMARKS

    fun selectBookmarksQ(s: Site?): Query<SiteBookmark> {
        val qc = if (s != null) Cond.eq("site", s.code) else Cond.TRUE
        return select(BOOKMARK, qc, "orderIndex, id")
    }

    fun selectBookmarksContainsQ(str: String, s: Site?): Query<SiteBookmark> {
        var qc = Cond.contains("url", str)
        if (s != null) qc = Cond.eq("site", s.code) and qc
        return select(BOOKMARK, qc, "orderIndex, id")
    }

    fun selectHomepage(s: Site): SiteBookmark? {
        return select(
            BOOKMARK,
            Cond.eq("site", s.code) and Cond.eq("isHomepage", true)
        ).findFirst()
    }

    fun insertBookmark(bookmark: SiteBookmark): Long {
        return put(bookmark)
    }

    fun insertBookmarks(bookmarks: List<SiteBookmark>) {
        putAll(bookmarks)
    }

    fun deleteBookmark(bookmarkId: Long) {
        removeById(BOOKMARK, bookmarkId)
    }

    fun deleteBookmarks(ids: List<Long>) {
        removeByIds(BOOKMARK, ids.toLongArray())
    }

    fun getMaxBookmarkOrderFor(site: Site): Int {
        return select(BOOKMARK, Cond.eq("site", site.code)).max("orderIndex").toInt()
    }

    // Select all duplicate bookmarks that end with a "/"
    fun selectAllDuplicateBookmarksQ(): Query<SiteBookmark> {
        return select(
            BOOKMARK,
            Cond(
                "EXISTS (SELECT 1 FROM $BOOKMARK_T b2 " +
                        "WHERE $BOOKMARK_T.url = (b2.url || '/') COLLATE NOCASE)"
            )
        )
    }


    // == SEARCH RECORDS

    fun selectSearchRecordsQ(entityType: SearchRecord.EntityType? = null): Query<SearchRecord> {
        val qc = if (entityType != null) Cond.eq("entityType", entityType.code) else Cond.TRUE
        return select(SEARCH, qc, "timestamp, id")
    }

    fun deleteSearchRecord(id: Long) {
        removeById(SEARCH, id)
    }

    fun insertSearchRecords(records: List<SearchRecord>) {
        putAll(records)
    }


    // == RENAMING RULES

    fun selectRenamingRule(id: Long): RenamingRule? {
        return get(RULE, id)
    }

    fun selectRenamingRulesQ(type: AttributeType, nameFilter: String): Query<RenamingRule> {
        var qc = Cond.TRUE
        if (type != AttributeType.UNDEFINED) qc = Cond.eq("attributeType", type.code)
        if (nameFilter.isNotEmpty()) qc = qc and Cond.contains("sourceName", nameFilter)
        val sortField =
            if (Settings.Value.ORDER_FIELD_SOURCE_NAME == Settings.ruleSortField) "sourceName" else "targetName"
        val dir = if (Settings.isRuleSortDesc) " DESC" else ""
        return select(RULE, qc, "$sortField COLLATE NOCASE$dir, id")
    }

    fun insertRenamingRule(rule: RenamingRule): Long {
        return put(rule)
    }

    fun insertRenamingRules(rules: List<RenamingRule>) {
        putAll(rules)
    }

    fun deleteRenamingRules(ids: LongArray) {
        removeByIds(RULE, ids)
    }


    // == GROUPS

    fun insertGroup(group: Group): Long {
        return put(group)
    }

    fun insertGroupItem(item: GroupItem): Long {
        return put(item)
    }

    fun selectGroupItems(groupItemIds: LongArray): List<GroupItem> {
        return getAll(GROUP_ITEM, groupItemIds.asList())
    }

    fun selectGroupItems(contentId: Long, groupingId: Int): List<GroupItem> {
        return select(
            GROUP_ITEM,
            Cond.eq("contentId", contentId) and Cond.raw(
                "groupId IN (SELECT id FROM $GROUP_T WHERE grouping = ?)",
                groupingId
            )
        ).find()
    }

    fun deleteGroupItems(groupItemIds: LongArray) {
        removeByIds(GROUP_ITEM, groupItemIds)
    }

    fun countGroupsFor(grouping: Grouping): Long {
        return select(GROUP, Cond.eq("grouping", grouping.id)).count()
    }

    fun getMaxGroupOrderFor(grouping: Grouping): Int {
        return select(GROUP, Cond.eq("grouping", grouping.id)).max("orderIndex").toInt()
    }

    fun getMaxGroupItemOrderFor(groupid: Long): Int {
        return select(GROUP_ITEM, Cond.eq("groupId", groupid)).max("orderIndex").toInt()
    }

    fun selectGroupsQ(
        grouping: Int,
        query: String?,
        orderField: Int,
        orderDesc: Boolean,
        subType: Int,
        groupFavouritesOnly: Boolean,
        groupNonFavouritesOnly: Boolean,
        filterRating: Int
    ): Query<Group> {
        var qc = Cond.eq("grouping", grouping)
        if (query != null) qc = qc and Cond.contains("name", query)

        if (subType > -1) {
            // Subtype filtering for artists groups
            if (grouping == Grouping.ARTIST.id && subType != Settings.Value.ARTIST_GROUP_VISIBILITY_ARTISTS_GROUPS)
                qc = qc and Cond.eq("subtype", subType)
            // Subtype filtering for custom groups
            if (grouping == Grouping.CUSTOM.id) qc = qc and Cond.eq("subtype", subType)
        }
        if (groupFavouritesOnly) qc = qc and Cond.eq("favourite", true)
        else if (groupNonFavouritesOnly) qc = qc and Cond.eq("favourite", false)
        if (filterRating > -1) qc = qc and Cond.eq("rating", filterRating)
        val property =
            if (Settings.Value.ORDER_FIELD_CUSTOM == orderField || grouping == Grouping.DL_DATE.id) "orderIndex"
            else "name COLLATE NOCASE"
        // Order by number of children / download date is done by the DAO
        val dir = if (orderDesc) " DESC" else ""
        return select(GROUP, qc, "$property$dir, id")
    }

    fun selectSeriesQ(
        query: String?,
        orderDesc: Boolean
    ): Query<Attribute> {
        val qc = Cond.eq("type", AttributeType.SERIE.code) and Cond.contains("name", query ?: "")
        // Order by number of children is done by the DAO
        val dir = if (orderDesc) " DESC" else ""
        return select(ATTRIBUTE, qc, "name COLLATE NOCASE$dir, dbId")
    }

    fun selectArtistsQ(
        query: String?,
        orderDesc: Boolean,
        artistGroupVisibility: Int,
    ): Query<Attribute> {
        val qcArtist = Cond.eq("type", AttributeType.ARTIST.code)
        val qcCircle = Cond.eq("type", AttributeType.CIRCLE.code)
        val qcType =
            when (artistGroupVisibility) {
                Settings.Value.ARTIST_GROUP_VISIBILITY_ARTISTS_GROUPS -> qcArtist or qcCircle
                Settings.Value.ARTIST_GROUP_VISIBILITY_GROUPS -> qcCircle
                else -> qcArtist
            }
        val qcFinal = if (null == query) qcType else qcType and Cond.contains("name", query)
        // Order by number of children is done by the DAO
        val dir = if (orderDesc) " DESC" else ""
        return select(ATTRIBUTE, qcFinal, "name COLLATE NOCASE$dir, dbId")
    }

    fun selectContentWithoutAttributeTypesQ(
        searchBundle: ContentSearchBundle,
        dynamicGroupContentIds: LongArray,
        types: Collection<AttributeType>
    ): Query<Content> {
        // Build excluded IDs
        val excludedIds = HashSet<Long>()
        types.forEach { excludedIds.addAll(selectIdsWithAttributeType(it).toSet()) }

        // Select all eligible content
        return selectContentQ(
            searchBundle,
            dynamicGroupContentIds,
            parseSearchUri(searchBundle.attributes).attributes,
            exclusionIds = excludedIds.toLongArray()
        )
    }

    fun selectEditedGroups(grouping: Int): List<Group> {
        return select(
            GROUP,
            Cond.eq("grouping", grouping) and (Cond.eq("favourite", true) or Cond.gt("rating", 0))
        ).find()
    }

    fun selectGroup(groupId: Long): Group? {
        return get(GROUP, groupId)
    }

    fun selectGroups(groupIds: LongArray): List<Group>? {
        return getAll(GROUP, groupIds.asList())
    }

    fun selectGroupByName(grouping: Int, name: String): Group? {
        return select(
            GROUP,
            Cond.eq("grouping", grouping) and Cond.eqNoCase("name", name)
        ).findFirst()
    }

    fun deleteGroup(groupId: Long) {
        removeById(GROUP, groupId)
    }

    fun selectGroupsByGroupingQ(groupingId: Int, onlyFlagged: Boolean = false): Query<Group> {
        var qc = Cond.eq("grouping", groupingId)
        if (onlyFlagged) {
            qc = qc and (Cond.eq("favourite", true) or Cond.gt("rating", 0) or
                    Cond.gt("coverContentId", 0))
        }
        return select(GROUP, qc)
    }

    fun selectFlaggedGroupsQ(): Query<Group> {
        return select(GROUP, Cond.eq("isFlaggedForDeletion", true))
    }

    fun flagGroupsForDeletion(groupList: List<Group>) {
        for (g in groupList) g.isFlaggedForDeletion = true
        putAll(groupList)
    }

    fun deleteGroupsByGrouping(groupingId: Int) {
        exec("DELETE FROM $GROUP_T WHERE grouping = ?", groupingId)
    }

    fun deleteGroupItemsByGrouping(groupingId: Int) {
        exec(
            "DELETE FROM $GROUP_ITEM_T WHERE groupId IN (SELECT id FROM $GROUP_T WHERE grouping = ?)",
            groupingId
        )
    }

    fun deleteGroupItemsByGroup(groupId: Long) {
        exec("DELETE FROM $GROUP_ITEM_T WHERE groupId = ?", groupId)
    }


    // == CHAPTERS

    fun selectChapters(contentId: Long): List<Chapter> {
        return select(CHAPTER, Cond.eq("contentId", contentId), "orderIndex, id").find()
    }

    fun selectChapters(chapterIds: List<Long>): List<Chapter> {
        return getAll(CHAPTER, chapterIds)
    }

    fun selectChapter(chapterId: Long): Chapter? {
        return get(CHAPTER, chapterId)
    }

    fun insertChapters(chapters: List<Chapter>?) {
        chapters?.let { putAll(it) }
    }

    fun deleteChaptersByContentId(contentId: Long) {
        exec("DELETE FROM $CHAPTER_T WHERE contentId = ?", contentId)
    }

    fun deleteChapter(chapterId: Long) {
        removeById(CHAPTER, chapterId)
    }


    // == STORED CONTENT

    fun selectStoredContentQ(
        includeQueued: Boolean,
        orderField: Int,
        orderDesc: Boolean,
        sitesFilter: Set<Site>? = null
    ): Query<Content> {
        var qc = if (includeQueued) statusIn(libraryQueueStatus) else statusIn(libraryStatus)

        if (!sitesFilter.isNullOrEmpty())
            qc = qc and Cond.oneOf(c("site"), sitesFilter.map { it.code.toLong() })

        var order = c("id")
        if (orderField > -1) {
            getPropertyFromField(orderField)?.let {
                order = "$it${if (orderDesc) " DESC" else ""}, ${c("id")}"
            }
        }
        return select(CONTENT, qc, order)
    }

    fun selectStoredContentFavIds(bookFavs: Boolean, groupFavs: Boolean): Set<Long> {
        val result = HashSet<Long>()
        if (bookFavs) result.addAll(selectStoredContentFavBookBQ().findIds().toSet())
        if (groupFavs) result.addAll(selectStoredContentFavBookGQ().findIds().toSet())
        return result
    }

    private fun selectStoredContentFavBookBQ(): Query<Content> {
        return select(CONTENT, statusIn(libraryStatus) and Cond.eq(c("favourite"), true))
    }

    private fun selectStoredContentFavBookGQ(): Query<Content> {
        return select(
            CONTENT, Cond(
                "EXISTS (SELECT 1 FROM $GROUP_ITEM_T gi JOIN $GROUP_T g ON g.id = gi.groupId " +
                        "WHERE gi.contentId = $CONTENT_T.id AND g.favourite = 1)"
            )
        )
    }

    fun selectNonHashedContentQ(): Query<Content> {
        val qc = statusIn(
            intArrayOf(
                StatusContent.DOWNLOADED.code,
                StatusContent.MIGRATED.code,
                StatusContent.EXTERNAL.code
            )
        ) and Cond.notEq(c("storageUri"), "") and Cond.raw(
            "EXISTS (SELECT 1 FROM $IMAGE_T i WHERE i.contentId = $CONTENT_T.id AND i.dbIsCover = 1 " +
                    "AND (i.imageHash IS NULL OR i.imageHash IN (0, -1)) AND i.status <> ?)",
            StatusContent.ONLINE.code
        )
        return select(CONTENT, qc)
    }

    private fun selectCustomGroupedContent(): LongArray {
        return longs(
            "SELECT DISTINCT gi.contentId FROM $GROUP_ITEM_T gi JOIN $GROUP_T g ON g.id = gi.groupId " +
                    "WHERE g.grouping = ? AND g.subtype = 0 " + // Not the Ungrouped group (subtype 1)
                    "AND gi.contentId IN (SELECT id FROM $CONTENT_T) ORDER BY gi.contentId",
            Grouping.CUSTOM.id
        ).toLongArray()
    }

    fun selectUngroupedContentIds(): Set<Long> {
        // Select all eligible content
        val allContent = select(CONTENT, statusIn(libraryStatus)).findIds().toMutableSet()
        // Strip all content that have a Custom grouping
        allContent.removeAll(selectCustomGroupedContent().toSet())
        return allContent
    }

    fun selectContentIdsByGroup(groupId: Long): LongArray {
        return select(
            CONTENT, statusIn(libraryStatus) and Cond.raw(
                "EXISTS (SELECT 1 FROM $GROUP_ITEM_T gi WHERE gi.contentId = $CONTENT_T.id AND gi.groupId = ?)",
                groupId
            )
        ).findIds()
    }

    fun selectContentIdsWithUpdatableJson(): LongArray {
        return select(
            CONTENT,
            Cond.endsWith(c("jsonUri"), ".json") and Cond.gt(c("downloadCompletionDate"), 0) and
                    Cond.raw("ABS(${c("downloadCompletionDate")} - ${c("downloadDate")}) > 10")
        ).findIds()
    }

    fun selectContentSizes(ids: LongArray): LongArray {
        val result = LongArray(ids.size)
        if (ids.isEmpty()) return result
        val sizes = HashMap<Long, Long>()
        ids.asList().chunked(5000).forEach { chunk ->
            db.raw().pairs(
                SimpleSQLiteQuery(
                    "SELECT id AS a, size AS b FROM $CONTENT_T WHERE " +
                            statusIn(getLibraryStatuses()).sql + " AND " + Cond.oneOf("id", chunk).sql
                )
            ).forEach { sizes[it.a] = it.b }
        }
        ids.forEachIndexed { idx, id -> result[idx] = sizes[id] ?: 0 }
        return result
    }
}
