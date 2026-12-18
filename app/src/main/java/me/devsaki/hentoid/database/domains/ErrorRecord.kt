package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.database.relation.ToOne
import me.devsaki.hentoid.enums.ErrorType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Entity(tableName = "error_record")
data class ErrorRecord(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    var type: ErrorType = ErrorType.UNDEFINED,
    val url: String = "",
    val contentPart: String = "",
    val description: String = "",
    val timestamp: Instant = Instant.EPOCH
) {
    @ColumnInfo(name = "contentId", index = true)
    var dbContentId: Long = 0

    @Ignore
    var content: ToOne<Content> = ToOne(this, Content::class.java, { dbContentId }, { dbContentId = it })

    @Ignore
    constructor(
        contentId: Long,
        errorType: ErrorType,
        url: String,
        contentPart: String,
        description: String
    ) : this(
        type = errorType,
        url = url,
        contentPart = contentPart,
        description = description,
        timestamp = Instant.now()
    ) {
        content.targetId = contentId
    }

    override fun toString(): String {
        var timeStr = ""
        if (timestamp != Instant.EPOCH) {
            val formatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME // e.g. 2011-12-03T10:15:30
            timeStr = timestamp.atZone(ZoneId.systemDefault()).format(formatter) + " "
        }

        return String.format(
            "%s%s - [%s]: %s @ %s",
            timeStr,
            contentPart,
            type.engName,
            description,
            url
        )
    }
}