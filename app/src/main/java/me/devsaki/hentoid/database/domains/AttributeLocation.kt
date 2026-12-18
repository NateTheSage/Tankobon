package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.database.relation.ToOne
import me.devsaki.hentoid.enums.Site

@Entity(tableName = "attribute_location")
data class AttributeLocation(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    var site: Site = Site.NONE,
    var url: String = ""
) {
    @ColumnInfo(name = "attributeId", index = true)
    var dbAttributeId: Long = 0

    @Ignore
    var attribute: ToOne<Attribute> = ToOne(this, Attribute::class.java, { dbAttributeId }, { dbAttributeId = it })
}