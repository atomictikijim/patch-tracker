package com.prolocity.patchtracker.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// The app's first non-destructive migration: introduces a real Session entity in place of the
// free-text patch_award_events.session column, preserving existing on-device award history
// (previously every schema bump used fallbackToDestructiveMigration and wiped the database).
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sessions` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `createdDate` INTEGER NOT NULL,
              `isCurrent` INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // One Session row per distinct session string already present on device.
        db.execSQL(
            """
            INSERT INTO sessions (name, createdDate, isCurrent)
            SELECT session, MIN(dateEarned), 0 FROM patch_award_events GROUP BY session
            """.trimIndent()
        )

        // The most recently-dated session becomes the current one.
        db.execSQL(
            """
            UPDATE sessions SET isCurrent = 1
            WHERE id = (SELECT id FROM sessions ORDER BY createdDate DESC, id DESC LIMIT 1)
            """.trimIndent()
        )

        // SQLite can't ALTER TABLE ADD a FOREIGN KEY column, so rebuild patch_award_events.
        db.execSQL(
            """
            CREATE TABLE `patch_award_events_new` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `playerId` INTEGER NOT NULL,
              `sessionId` INTEGER NOT NULL,
              `division` TEXT NOT NULL,
              `dateEarned` INTEGER NOT NULL,
              `photoPath` TEXT,
              FOREIGN KEY(`playerId`) REFERENCES `players`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
              FOREIGN KEY(`sessionId`) REFERENCES `sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            INSERT INTO patch_award_events_new (id, playerId, sessionId, division, dateEarned, photoPath)
            SELECT e.id, e.playerId, s.id, e.division, e.dateEarned, e.photoPath
            FROM patch_award_events e
            JOIN sessions s ON s.name = e.session
            """.trimIndent()
        )

        db.execSQL("DROP TABLE patch_award_events")
        db.execSQL("ALTER TABLE patch_award_events_new RENAME TO patch_award_events")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_patch_award_events_playerId` ON `patch_award_events` (`playerId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_patch_award_events_sessionId` ON `patch_award_events` (`sessionId`)")
    }
}

// Adds the finalized flag (set once a session has been exported) - a plain column add, no
// foreign-key rebuild needed this time.
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sessions ADD COLUMN isFinalized INTEGER NOT NULL DEFAULT 0")
    }
}

// Enforces a unique player number: adds the unique index Room now expects on players. The
// index name must match Room's generated name (index_<table>_<column>) or the identity-hash
// check fails on open. Existing devices had no duplicate numbers, so the index builds cleanly.
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_players_playerNumber` ON `players` (`playerNumber`)")
    }
}

// Adds the "opted for Mini Mania raffle" flag on each patch line - a plain column add, no
// foreign-key rebuild needed. Defaults to false so every existing line keeps its current status.
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE patch_award_lines ADD COLUMN optedForRaffle INTEGER NOT NULL DEFAULT 0")
    }
}

// Adds the stable per-session id the league upload uses as its idempotency key - a plain column
// add, like MIGRATION_10_11 and MIGRATION_12_13. Existing sessions start NULL and are given one
// the first time they sync (PatchRepository.getOrCreateSyncId), so no backfill is needed here.
// Kept nullable with no DEFAULT so this matches the schema Room generates for `syncId: String?`
// exactly - a NOT NULL DEFAULT column Room didn't ask for is a migration-validation failure.
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sessions ADD COLUMN syncId TEXT")
    }
}

// Adds the per-patch-type price the session cost summary and the CSV report are costed from - a
// plain column add like the two above. Kept nullable with no DEFAULT so it matches what Room
// generates for `unitCostCents: Int?`: every patch type already on a device starts unpriced, and
// the report lists those as a task instead of costing them at zero. Nullable also means an old
// `.zip` backup (which has no price at all) still reads back as unpriced rather than as $0.00.
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE patch_types ADD COLUMN unitCostCents INTEGER")
    }
}

// Drops the price column again: prices live on the league's Google Sheet, not in the app (they were
// only ever a W2 experiment; the app has no per-line price history, so an on-device price re-costs
// past sessions). `ALTER TABLE ... DROP COLUMN` needs SQLite 3.35+, and this app still supports
// Android 8.0 (SQLite 3.19), so the table is rebuilt the way Room's own auto-migrations do it:
// create the new shape, copy the kept columns, swap, then recreate the unique-name index. The index
// name must match Room's generated `index_patch_types_name` or the identity check fails on open.
// MIGRATION_14_15 is deliberately kept: a device that skipped v15 still chains through it.
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `patch_types_new` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `iconKey` TEXT,
              `badgeText` TEXT,
              `imagePath` TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            "INSERT INTO patch_types_new (id, name, iconKey, badgeText, imagePath) " +
                "SELECT id, name, iconKey, badgeText, imagePath FROM patch_types"
        )
        db.execSQL("DROP TABLE patch_types")
        db.execSQL("ALTER TABLE patch_types_new RENAME TO patch_types")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_patch_types_name` ON `patch_types` (`name`)")
    }
}

// Adds the two per-line marks the changes-only sync and the repeat fee need: `syncedAt` (epoch
// millis of the last successful before-finalize upload, null until then and cleared by an edit) and
// `repeatFeePaid` (false until the rep records the repeat's $1). Plain column adds like 13 -> 14, so
// every existing award is kept and simply starts unsynced and unpaid.
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE patch_award_lines ADD COLUMN syncedAt INTEGER")
        db.execSQL("ALTER TABLE patch_award_lines ADD COLUMN repeatFeePaid INTEGER NOT NULL DEFAULT 0")
    }
}
