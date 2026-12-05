package com.prolocity.patchtracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity(
    tableName = "patch_award_lines",
    foreignKeys = [
        ForeignKey(
            entity = PatchAwardEvent::class,
            parentColumns = ["id"],
            childColumns = ["eventId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PatchType::class,
            parentColumns = ["id"],
            childColumns = ["patchTypeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("eventId"), Index("patchTypeId")]
)
data class PatchAwardLine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventId: Long,
    val patchTypeId: Long,
    // True if this specific patch was physically handed to the player when it was earned.
    val awardedAtTime: Boolean,
    // Set once an initially-owed patch is later handed over. Null while still outstanding.
    val fulfilledDate: LocalDate? = null,
    // True if the player entered the Mini Mania raffle for this patch. The raffle is an add-on, not a
    // replacement for the patch: it can stand in place of the patch (this line then has no handover at
    // all) or ride along with a patch that was handed over - see patchLineStatus below for how the
    // two combine.
    val optedForRaffle: Boolean = false,
    // Epoch millis of the last successful before-finalize upload that sent this line. Null until
    // then, and cleared by any edit to the line (or to its event's division or date earned), so a
    // session whose lines are all synced and unchanged has nothing left to send.
    val syncedAt: Long? = null,
    // True when the rep recorded that the player paid the $1 a repeat patch costs. Meaningless on a
    // first award of a patch type in a session and division: that one is free. The SQL default matches
    // MIGRATION_16_17's ADD COLUMN, so an upgraded database and a fresh install have one schema.
    @ColumnInfo(defaultValue = "0") val repeatFeePaid: Boolean = false
)

enum class PatchLineStatus { AWARDED, OWED, RAFFLE }

// A taken patch wins: entering the raffle as well does not stop the patch being handed over, so that
// line stays Awarded. The Raffle status is only for the player who took the raffle *instead of* the
// patch - there is no handover pending, so the line is resolved rather than owed.
fun patchLineStatus(awardedAtTime: Boolean, fulfilledDate: LocalDate?, optedForRaffle: Boolean): PatchLineStatus = when {
    awardedAtTime || fulfilledDate != null -> PatchLineStatus.AWARDED
    optedForRaffle -> PatchLineStatus.RAFFLE
    else -> PatchLineStatus.OWED
}

val PatchAwardLine.status: PatchLineStatus get() = patchLineStatus(awardedAtTime, fulfilledDate, optedForRaffle)
val PatchAwardLine.isOutstanding: Boolean get() = status == PatchLineStatus.OWED
