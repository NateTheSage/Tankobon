package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.database.relation.ToOne
import me.devsaki.hentoid.database.safeReach

@Entity(tableName = "queue_record")
data class QueueRecord(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    var rank: Int = 0,
    var frozen: Boolean = false
) {
    @ColumnInfo(name = "contentId", index = true)
    var dbContentId: Long = 0

    @Ignore
    var content: ToOne<Content> = ToOne(this, Content::class.java, { dbContentId }, { dbContentId = it })

    @Ignore
    constructor(contentId: Long, rank: Int) : this(0, rank, false) {
        content.targetId = contentId
    }

    val linkedContent: Content?
        get() = content.safeReach(this)
}