package me.devsaki.hentoid.database.domains

import androidx.room.Entity
import androidx.room.PrimaryKey
import me.devsaki.hentoid.enums.Site

/**
 * Site browsing history
 */
@Entity(tableName = "site_history")
data class SiteHistory(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    val site: Site = Site.NONE,
    var url: String = "",
    var timestamp: Long = 0
)