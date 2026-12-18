package me.devsaki.hentoid.database.domains

import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import me.devsaki.hentoid.util.hash64
import me.devsaki.hentoid.util.weightedAverage
import kotlin.math.abs

@Entity(tableName = "duplicate_entry")
data class DuplicateEntry(
    val referenceId: Long,
    val referenceSize: Long,
    var duplicateId: Long = -1,
    var duplicateSize: Long = -1,
    val titleScore: Float = 0f,
    val coverScore: Float = 0f,
    val artistScore: Float = 0f,
    @PrimaryKey(autoGenerate = true) var id: Long = 0 // ID is mandatory for the database to work
) : Comparable<DuplicateEntry> {

    @Ignore
    private var totalScore = -1f

    @Ignore
    var nbDuplicates = 1

    @Ignore
    var referenceContent: Content? = null

    @Ignore
    var duplicateContent: Content? = null

    @Ignore
    var keep: Boolean = true

    @Ignore
    var isBeingDeleted: Boolean = false


    fun calcTotalScore(): Float {
        // Try to fetch pre-calculated score, if present
        if (totalScore > -1) return totalScore
        // Calculate
        val operands = ArrayList<Pair<Float, Float>>()
        if (titleScore > -1) operands.add(Pair(titleScore, 1f))
        if (coverScore > -1) operands.add(Pair(coverScore, 1f))
        return weightedAverage(operands) * (if (artistScore > -1) artistScore else 1f)
    }

    fun uniqueHash(): Long {
        return hash64(("$referenceId.$duplicateId").toByteArray())
    }

    override fun compareTo(other: DuplicateEntry): Int {
        if (referenceId == other.referenceId && duplicateId == other.duplicateId) return 0

        // If scores are within 0.01, they are considered equal
        val scoreDelta = abs(calcTotalScore() - other.calcTotalScore())
        if (scoreDelta >= 0.01) return calcTotalScore().compareTo(other.calcTotalScore())

        // Sort books with equivalent scores according to their size
        return duplicateSize.compareTo(other.duplicateSize)
    }
}