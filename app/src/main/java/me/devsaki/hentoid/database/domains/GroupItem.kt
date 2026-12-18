package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.database.relation.ToOne
import me.devsaki.hentoid.database.safeReach

@Entity(tableName = "group_item")
data class GroupItem(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    @ColumnInfo(name = "orderIndex")
    var order: Int = 0,
    var size: Long = 0
) {
    @ColumnInfo(name = "contentId", index = true)
    var dbContentId: Long = 0

    @Ignore
    var content: ToOne<Content> = ToOne(this, Content::class.java, { dbContentId }, { dbContentId = it })

    @ColumnInfo(name = "groupId", index = true)
    var dbGroupId: Long = 0

    @Ignore
    var group: ToOne<Group> = ToOne(this, Group::class.java, { dbGroupId }, { dbGroupId = it })

    @Ignore
    constructor(content: Content, group: Group, order: Int, size: Long = 0) : this(0, order, size) {
        this.content.target = content
        this.group.target = group
    }

    @Ignore
    constructor(contentId: Long, group: Group, order: Int, size: Long = 0) : this(0, order, size) {
        content.targetId = contentId
        this.group.target = group
    }

    val contentId: Long
        get() = content.targetId

    val groupId: Long
        get() = group.targetId

    val linkedContent: Content?
        get() = content.safeReach(this)

    val linkedGroup: Group?
        get() = group.safeReach(this)
}