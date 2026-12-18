package me.devsaki.hentoid.database.domains

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shuffle_record")
data class ShuffleRecord(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    val contentId: Long = 0
)