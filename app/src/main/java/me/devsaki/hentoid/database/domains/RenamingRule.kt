package me.devsaki.hentoid.database.domains

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.enums.AttributeType
import me.devsaki.hentoid.enums.AttributeType.UNDEFINED
import java.util.Objects

private val WILDCARD_PATTERN by lazy { "\\*".toRegex() }

@Entity(tableName = "renaming_rule")
data class RenamingRule(
    @PrimaryKey(autoGenerate = true)
    var id: Long = 0,
    @ColumnInfo(index = true)
    var attributeType: AttributeType = UNDEFINED,
    @ColumnInfo(index = true)
    var sourceName: String = "",
    var targetName: String = ""
) {
    @Ignore
    var leftPart: String = ""

    @Ignore
    var rightPart: String = ""


    fun computeParts() {
        val starIndex = sourceName.indexOf('*')
        if (starIndex > -1) {
            leftPart = sourceName.substring(0, starIndex).lowercase()
            rightPart = if (starIndex < sourceName.length - 1)
                sourceName.substring(starIndex + 1, sourceName.length).lowercase()
            else ""
        }
    }

    fun doesMatchSourceName(name: String): Boolean {
        val starIndex = sourceName.indexOf('*')
        if (-1 == starIndex) return sourceName.equals(name, ignoreCase = true)
        else {
            var result = true
            val strLower = name.lowercase()
            if (leftPart.isNotEmpty()) result = strLower.startsWith(leftPart)
            if (rightPart.isNotEmpty()) result = result and strLower.endsWith(rightPart)
            return result
        }
    }

    fun getTargetName(name: String): String {
        if (!targetName.contains("*")) return targetName

        val starIndex = sourceName.indexOf('*')
        if (-1 == starIndex) return targetName
        else {
            var sourceWildcard = name
            if (leftPart.isNotEmpty()) sourceWildcard = sourceWildcard.substring(leftPart.length)
            if (rightPart.isNotEmpty()) sourceWildcard =
                sourceWildcard.substring(0, sourceWildcard.length - rightPart.length - 1)
            return targetName.replaceFirst(WILDCARD_PATTERN, sourceWildcard)
        }
    }

    override fun toString(): String {
        return "$attributeType:$sourceName=>$targetName"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as RenamingRule
        return attributeType == that.attributeType && sourceName == that.sourceName && targetName == that.targetName
    }

    override fun hashCode(): Int {
        return Objects.hash(attributeType, sourceName, targetName)
    }
}