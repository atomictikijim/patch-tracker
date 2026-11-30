package com.prolocity.patchtracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity(tableName = "sessions")
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdDate: LocalDate,
    val isCurrent: Boolean = false,
    // Set once the session has been exported to a backup. A finalized session's patch awards
    // can no longer be added to/edited, and only a finalized, non-current session can be deleted.
    val isFinalized: Boolean = false,
    // The reporting endpoint's idempotency key for this session: generated once, on first upload,
    // and kept so a retried upload replaces this device's rows on the sheet instead of appending a
    // second copy. Null until the session is first synced. Nullable rather than "" so the column
    // Room expects (nullable, no default) is exactly what MIGRATION_13_14 creates.
    val syncId: String? = null
)
