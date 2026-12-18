package me.devsaki.hentoid.database.room

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.RawQuery
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import me.devsaki.hentoid.database.converters.RoomConverters
import me.devsaki.hentoid.database.domains.Attribute
import me.devsaki.hentoid.database.domains.AttributeLocation
import me.devsaki.hentoid.database.domains.Chapter
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.database.domains.DuplicateEntry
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

/**
 * Link table of the many-to-many relation between Content and Attribute
 */
@Entity(
    tableName = "content_attribute",
    primaryKeys = ["contentId", "attributeId"],
    indices = [Index("attributeId")]
)
data class ContentAttribute(val contentId: Long, val attributeId: Long)

@Database(
    entities = [
        Content::class, ImageFile::class, Chapter::class, Attribute::class,
        AttributeLocation::class, ContentAttribute::class, Group::class, GroupItem::class,
        QueueRecord::class, ErrorRecord::class, SearchRecord::class, SiteBookmark::class,
        SiteHistory::class, ShuffleRecord::class, RenamingRule::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class HentoidDatabase : RoomDatabase() {
    abstract fun raw(): RawDao
    abstract fun write(): WriteDao

    companion object {
        const val NAME = "hendroid.db"
    }
}

@Database(entities = [DuplicateEntry::class], version = 1, exportSchema = true)
abstract class DuplicatesDatabase : RoomDatabase() {
    abstract fun dao(): DuplicatesRoomDao

    companion object {
        const val NAME = "duplicates.db"
    }
}

/**
 * Read queries built at runtime (see [me.devsaki.hentoid.database.Query])
 */
@Dao
interface RawDao {
    @RawQuery
    fun contents(q: SupportSQLiteQuery): List<Content>

    @RawQuery
    fun imageFiles(q: SupportSQLiteQuery): List<ImageFile>

    @RawQuery
    fun chapters(q: SupportSQLiteQuery): List<Chapter>

    @RawQuery
    fun attributes(q: SupportSQLiteQuery): List<Attribute>

    @RawQuery
    fun attributeLocations(q: SupportSQLiteQuery): List<AttributeLocation>

    @RawQuery
    fun groups(q: SupportSQLiteQuery): List<Group>

    @RawQuery
    fun groupItems(q: SupportSQLiteQuery): List<GroupItem>

    @RawQuery
    fun queueRecords(q: SupportSQLiteQuery): List<QueueRecord>

    @RawQuery
    fun errorRecords(q: SupportSQLiteQuery): List<ErrorRecord>

    @RawQuery
    fun searchRecords(q: SupportSQLiteQuery): List<SearchRecord>

    @RawQuery
    fun siteBookmarks(q: SupportSQLiteQuery): List<SiteBookmark>

    @RawQuery
    fun siteHistories(q: SupportSQLiteQuery): List<SiteHistory>

    @RawQuery
    fun shuffleRecords(q: SupportSQLiteQuery): List<ShuffleRecord>

    @RawQuery
    fun renamingRules(q: SupportSQLiteQuery): List<RenamingRule>

    @RawQuery
    fun longs(q: SupportSQLiteQuery): List<Long>

    @RawQuery
    fun strings(q: SupportSQLiteQuery): List<String>

    @RawQuery
    fun pairs(q: SupportSQLiteQuery): List<LongPair>

    @RawQuery
    fun triples(q: SupportSQLiteQuery): List<LongTriple>
}

/** Row of two numbers; columns have to be named a and b */
data class LongPair(val a: Long, val b: Long)

/** Row of three numbers; columns have to be named a, b and c */
data class LongTriple(val a: Long, val b: Long, val c: Long)

@Dao
interface WriteDao {
    @Insert
    fun insert(e: Content): Long

    @Upsert
    fun upsert(e: Content)

    @Insert
    fun insert(e: ImageFile): Long

    @Upsert
    fun upsert(e: ImageFile)

    @Insert
    fun insert(e: Chapter): Long

    @Upsert
    fun upsert(e: Chapter)

    @Insert
    fun insert(e: Attribute): Long

    @Upsert
    fun upsert(e: Attribute)

    @Insert
    fun insert(e: AttributeLocation): Long

    @Upsert
    fun upsert(e: AttributeLocation)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insert(e: ContentAttribute): Long

    @Insert
    fun insert(e: Group): Long

    @Upsert
    fun upsert(e: Group)

    @Insert
    fun insert(e: GroupItem): Long

    @Upsert
    fun upsert(e: GroupItem)

    @Insert
    fun insert(e: QueueRecord): Long

    @Upsert
    fun upsert(e: QueueRecord)

    @Insert
    fun insert(e: ErrorRecord): Long

    @Upsert
    fun upsert(e: ErrorRecord)

    @Insert
    fun insert(e: SearchRecord): Long

    @Upsert
    fun upsert(e: SearchRecord)

    @Insert
    fun insert(e: SiteBookmark): Long

    @Upsert
    fun upsert(e: SiteBookmark)

    @Insert
    fun insert(e: SiteHistory): Long

    @Upsert
    fun upsert(e: SiteHistory)

    @Insert
    fun insert(e: ShuffleRecord): Long

    @Insert
    fun insert(e: RenamingRule): Long

    @Upsert
    fun upsert(e: RenamingRule)
}

@Dao
interface DuplicatesRoomDao {
    @RawQuery
    fun entries(q: SupportSQLiteQuery): List<DuplicateEntry>

    @Insert
    fun insert(e: List<DuplicateEntry>)
}
