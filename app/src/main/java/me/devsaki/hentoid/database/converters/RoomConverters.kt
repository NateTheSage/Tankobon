package me.devsaki.hentoid.database.converters

import androidx.room.TypeConverter
import me.devsaki.hentoid.database.domains.Content
import me.devsaki.hentoid.database.domains.DownloadMode
import me.devsaki.hentoid.database.domains.Group
import me.devsaki.hentoid.database.domains.SearchRecord
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.ErrorType
import me.devsaki.hentoid.enums.Grouping
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StatusContent
import java.time.Instant

/**
 * Room type converters; delegate to the entities' PropertyConverters
 */
class RoomConverters {
    private val statusConverter = StatusContent.Converter()
    private val siteConverter = Site.SiteConverter()
    private val attrTypeConverter = AttributeType.AttributeTypeConverter()
    private val errorTypeConverter = ErrorType.ErrorTypeConverter()
    private val groupingConverter = Group.GroupingConverter()
    private val stringMapConverter = Content.StringMapConverter()
    private val dlModeConverter = Content.DownloadModeConverter()
    private val entityTypeConverter = SearchRecord.EntityTypeConverter()
    private val instantConverter = InstantConverter()

    @TypeConverter
    fun statusFromDb(v: Int): StatusContent =
        statusConverter.convertToEntityProperty(v) ?: StatusContent.UNHANDLED_ERROR

    @TypeConverter
    fun statusToDb(v: StatusContent): Int = v.code

    @TypeConverter
    fun siteFromDb(v: Long): Site = siteConverter.convertToEntityProperty(v)

    @TypeConverter
    fun siteToDb(v: Site): Long = siteConverter.convertToDatabaseValue(v)

    @TypeConverter
    fun attrTypeFromDb(v: Int): AttributeType =
        attrTypeConverter.convertToEntityProperty(v) ?: AttributeType.TAG

    @TypeConverter
    fun attrTypeToDb(v: AttributeType): Int = attrTypeConverter.convertToDatabaseValue(v)

    @TypeConverter
    fun errorTypeFromDb(v: Int): ErrorType =
        errorTypeConverter.convertToEntityProperty(v) ?: ErrorType.UNDEFINED

    @TypeConverter
    fun errorTypeToDb(v: ErrorType): Int = errorTypeConverter.convertToDatabaseValue(v)

    @TypeConverter
    fun groupingFromDb(v: Int): Grouping =
        groupingConverter.convertToEntityProperty(v) ?: Grouping.NONE

    @TypeConverter
    fun groupingToDb(v: Grouping): Int = v.id

    @TypeConverter
    fun stringMapFromDb(v: String): Map<String, String> =
        stringMapConverter.convertToEntityProperty(v)

    @TypeConverter
    fun stringMapToDb(v: Map<String, String>): String =
        stringMapConverter.convertToDatabaseValue(v)

    @TypeConverter
    fun dlModeFromDb(v: Int): DownloadMode = dlModeConverter.convertToEntityProperty(v)

    @TypeConverter
    fun dlModeToDb(v: DownloadMode): Int = dlModeConverter.convertToDatabaseValue(v)

    @TypeConverter
    fun entityTypeFromDb(v: Int): SearchRecord.EntityType =
        entityTypeConverter.convertToEntityProperty(v)

    @TypeConverter
    fun entityTypeToDb(v: SearchRecord.EntityType): Int =
        entityTypeConverter.convertToDatabaseValue(v)

    @TypeConverter
    fun instantFromDb(v: Long): Instant = instantConverter.convertToEntityProperty(v) ?: Instant.EPOCH

    @TypeConverter
    fun instantToDb(v: Instant): Long = v.toEpochMilli()
}
