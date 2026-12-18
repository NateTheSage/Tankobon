package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.BuildConfig
import me.devsaki.hentoid.database.isReachable
import me.devsaki.hentoid.database.relation.ToMany
import me.devsaki.hentoid.database.relation.ToOne
import me.devsaki.hentoid.database.safeReach
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.util.hash64
import timber.log.Timber
import java.util.Objects

@Entity(tableName = "attribute")
data class Attribute(
    @PrimaryKey(autoGenerate = true)
    var dbId: Long = 0,
    @ColumnInfo(index = true)
    var name: String = "",
    @ColumnInfo(index = true)
    var type: AttributeType = AttributeType.UNDEFINED,
) {
    @Ignore
    var locations: ToMany<AttributeLocation> = ToMany(this, "Attribute.locations", AttributeLocation::class.java) // One entry per site

    @ColumnInfo(name = "groupId", index = true)
    var dbGroupId: Long = 0

    @Ignore
    var group: ToOne<Group> = ToOne(this, Group::class.java, { dbGroupId }, { dbGroupId = it }) // Associated group

    // backed by the to-many relation in Content
    @Ignore
    var contents: ToMany<Content> = ToMany(this, "Attribute.contents", Content::class.java)

    // Runtime attributes; no need to expose them nor to persist them
    @Ignore
    var isExcluded = false

    @Ignore
    var isNew = false

    @Ignore
    var count = 0

    @Ignore
    var externalId = 0

    @Ignore
    private var m_displayName = ""

    @Ignore
    var uniqueHash: Long = 0 // cached value of uniqueHash

    @Ignore
    constructor(data: Attribute) : this(
        dbId = data.dbId,
        name = data.name,
        type = data.type
    ) {
        if (locations.isReachable(this)) {
            locations.clear()
            locations.addAll(data.locations) // this isn't a deep copy
        } else {
            this.locations = data.locations
        }
        if (data.group.isReachable(data)) {
            group.setTarget(data.group.target)
        } else {
            group.setTargetId(data.group.targetId)
        }
        this.isExcluded = data.isExcluded
        this.isNew = data.isNew
        this.count = data.count
        this.externalId = data.externalId
        if (contents.isReachable(this)) {
            contents.clear()
            contents.addAll(data.contents) // this isn't a deep copy
        } else {
            this.contents = data.contents
        }
        this.m_displayName = data.m_displayName
        this.uniqueHash = data.uniqueHash
    }

    @Ignore
    constructor(site: Site) : this(
        type = AttributeType.SOURCE,
        name = site.description
    )

    @Ignore
    constructor(type: AttributeType, name: String, url: String, site: Site) : this(
        type = type, name = name
    ) {
        computeLocation(site, url)
    }

    var id: Long
        get() = if (0 == externalId) this.dbId else externalId.toLong()
        set(value) {
            this.dbId = value
        }

    var displayName: String
        get() = m_displayName.ifEmpty { name }
        set(value) {
            this.m_displayName = value
        }

    fun getLinkedGroup(): Group? {
        return group.safeReach(this)
    }

    fun putGroup(group: Group) {
        this.group.setAndPutTarget(group)
    }

    private fun computeLocation(site: Site, url: String): Attribute {
        locations.add(AttributeLocation(site = site, url = url))
        return this
    }

    fun addLocationsFrom(sourceAttribute: Attribute) {
        for (sourceLocation in sourceAttribute.locations) {
            var foundSite = false
            for (loc in this.locations) {
                if (sourceLocation.site == loc.site) {
                    foundSite = true
                    if (BuildConfig.DEBUG && sourceLocation.url != loc.url) Timber.d(
                        "'%s' Attribute location mismatch : current '%s' vs. add's target '%s'",
                        this.name, loc.url, sourceLocation.url
                    )
                    break
                }
            }
            if (!foundSite) locations.add(sourceLocation)
        }
    }

    fun getLocation(site: Site): String? {
        return locations.firstOrNull { it.site == site }?.url
    }

    override fun toString(): String {
        return type.name.lowercase() + ":" + name
    }

    // Hashcode (and by consequence equals) has to take into account fields that get visually updated on the app UI
    // If not done, FastAdapter's PagedItemListImpl cache won't detect changes to the object
    // and items won't be visually updated on screen
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false

        val attribute = other as Attribute

        if ((externalId != 0 && attribute.externalId != 0) && externalId != attribute.externalId) return false
        if ((id != 0L && attribute.id != 0L) && id != attribute.id) return false
        if (name != attribute.name) return false
        return type == attribute.type
    }

    override fun hashCode(): Int {
        // Must be an int32, so we're bound to use Objects.hash
        var idComp = id
        if (externalId != 0) idComp = externalId.toLong()
        return Objects.hash(name, type, idComp)
    }

    fun uniqueHash(): Long {
        if (0L == uniqueHash) {
            var idComp = id
            if (externalId != 0) idComp = externalId.toLong()
            uniqueHash = hash64((idComp.toString() + "." + name + "." + type.code).toByteArray())
        }
        return uniqueHash
    }
}