package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import me.devsaki.hentoid.enums.Site
import java.util.Objects

@Entity(tableName = "site_bookmark")
data class SiteBookmark(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    val site: Site = Site.NONE,
    var title: String = "",
    val url: String = "",
    @ColumnInfo(name = "orderIndex")
    var order: Int = -1,
    var isHomepage: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as SiteBookmark
        return urlsAreSame(url, that.url)
    }

    override fun hashCode(): Int {
        return Objects.hash(neutralizeUrl(url))
    }
}

private fun neutralizeUrl(url: String?): String {
    if (null == url) return ""
    return if (url.endsWith("/")) url.substring(0, url.length - 1) else url
}

// Quick comparator to avoid host/someurl and host/someurl/ to be considered as different by the bookmarks managaer
fun urlsAreSame(url1: String?, url2: String?): Boolean {
    return neutralizeUrl(url1).equals(neutralizeUrl(url2), ignoreCase = true)
}