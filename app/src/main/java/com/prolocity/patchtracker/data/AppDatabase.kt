package com.prolocity.patchtracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [Player::class, PatchType::class, PatchAwardEvent::class, PatchAwardLine::class, Team::class, TeamMember::class, Session::class],
    version = 17,
    // Exported to app/schemas so MigrationTestHelper can build an older database and replay a
    // migration against it (androidTest/.../Migration13To14Test.kt, Migration14To15Test.kt,
    // Migration15To16Test.kt, Migration16To17Test.kt).
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playerDao(): PlayerDao
    abstract fun patchTypeDao(): PatchTypeDao
    abstract fun patchAwardDao(): PatchAwardDao
    abstract fun teamDao(): TeamDao
    abstract fun sessionDao(): SessionDao

    companion object {
        /**
         * The app's own database file. Internal rather than private so
         * `CatalogSeededOnLaunchTest` can count the store a device holds before the app next opens
         * it, without `getInstance`, which would open and seed it first.
         */
        internal const val DATABASE_NAME = "patch_tracker.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context, scope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context, scope, DATABASE_NAME).also { INSTANCE = it }
            }
        }

        /**
         * A separate database file with the production callback and migrations, for
         * `CatalogIconFixTest` to watch the on-open catalog fixes against a hand-written pre-fix
         * row. Never cached in [INSTANCE], so it can never become the app's own database — which
         * also means the callback's seeding coroutine is a no-op here (it looks the DAO up on
         * [INSTANCE]), so the test database holds only the rows the test itself writes.
         *
         * Internal, because it is called only from androidTest, which AGP compiles with the app's
         * `internal` visibility (the same friend-module setup the unit tests use).
         */
        internal fun buildForTest(context: Context, scope: CoroutineScope, name: String): AppDatabase =
            build(context, scope, name)

        private fun build(context: Context, scope: CoroutineScope, name: String): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                name
            )
                .addCallback(object : RoomDatabase.Callback() {
                    // Runs on every open (not just first creation) so the default catalog is
                    // restored after a destructive migration, using unique-name IGNORE inserts
                    // so it never duplicates patches the league already has. Its two halves are
                    // applyCatalogFixes (in place) and seedCatalog (insert-if-absent), shared
                    // with the instrumentation tests so they run this code rather than a copy.
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        applyCatalogFixes(db)
                        scope.launch(Dispatchers.IO) {
                            INSTANCE?.let { seedCatalog(it.patchTypeDao()) }
                        }
                    }
                })
                .addMigrations(
                    MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
                    MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17
                )
                // Deliberately no fallbackToDestructiveMigration(): the app now carries real
                // session and award history, so an unrecognised version gap must fail loudly
                // instead of silently wiping the database. Every shipped version from 9 to 17
                // has a real migration, and Room chains them for a device that skipped releases.
                .build()

        /**
         * The in-place half of the on-open catalog step: built-in renames first, synchronously, then
         * the icon-key fixes, both against that store. Renames run first so the insert-if-absent
         * seeding that follows can never recreate a row under an old name, and `OR IGNORE` leaves a
         * device that already holds the new name alone instead of failing on the unique-name index.
         * Shared with `CatalogIconFixTest`, which used to replay this SQL by hand.
         */
        internal fun applyCatalogFixes(db: SupportSQLiteDatabase) {
            DefaultPatchTypes.RENAMES.forEach { (from, to) ->
                db.execSQL(
                    "UPDATE OR IGNORE patch_types SET name = ? WHERE name = ?",
                    arrayOf(to, from)
                )
            }
            // Icon-key fixes follow, in place for the same reason: the new key only reaches a fresh
            // install through the seed list, so without this an upgraded device keeps the old shared
            // icon.
            DefaultPatchTypes.ICON_FIXES.forEach { fix ->
                db.execSQL(
                    "UPDATE patch_types SET iconKey = ? WHERE name = ? AND iconKey = ?",
                    arrayOf(fix.to, fix.name, fix.from)
                )
            }
        }

        /**
         * The seeding half of the on-open catalog step, exactly as the callback runs it:
         * insert-if-absent by unique name. Shared with the catalog tests, which used to rebuild this
         * mapping by hand, so a change here reaches them instead of drifting from them. Suspending
         * because the DAO's insert is.
         */
        internal suspend fun seedCatalog(dao: PatchTypeDao) {
            dao.insertAll(DefaultPatchTypes.SEEDS.map {
                PatchType(name = it.name, iconKey = it.iconKey, badgeText = it.badgeText)
            })
        }
    }
}
