package com.prolocity.patchtracker.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase

// Helpers over the `patch_types` table, shared by `CatalogIconFixTest` and `CatalogSeedSurvivalTest`: both
// write rows with no callback attached (so nothing has been renamed, fixed or seeded yet), reopen through
// production's `buildForTest` and count rows afterwards. Each test class keeps its own database name and its
// own `@After`, so a run that fails mid-way cannot leave state behind for the other class. Nothing here
// asserts — the failure messages stay in the tests, beside the claim they describe.

/**
 * Writes one `patch_types` row with the current schema's columns, every optional column null unless given.
 * Only for the tests that write today's schema: the migration tests write older shapes (`unitCostCents`,
 * etc.) and must keep their own writes.
 */
internal fun SupportSQLiteDatabase.insertPatchType(
    id: Long,
    name: String,
    iconKey: String? = null,
    badgeText: String? = null,
    imagePath: String? = null,
) {
    execSQL(
        "INSERT INTO patch_types (id, name, iconKey, badgeText, imagePath) VALUES (?, ?, ?, ?, ?)",
        arrayOf<Any?>(id, name, iconKey, badgeText, imagePath)
    )
}

/**
 * [name]'s database with no callback attached, so opening it renames, fixes and seeds nothing — the state a
 * device is in before `AppDatabase` is next opened. The caller closes it, so it never becomes the app's own
 * database; the file itself is left for the class's own `@After` to delete.
 */
internal fun openWithoutCallback(context: Context, name: String): AppDatabase =
    Room.databaseBuilder(context, AppDatabase::class.java, name).build()

/** The number of `patch_types` rows named [name]. */
internal fun AppDatabase.countPatchTypesNamed(name: String): Int =
    openHelper.readableDatabase
        .query("SELECT COUNT(*) FROM patch_types WHERE name = ?", arrayOf(name))
        .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }

/** The number of `patch_types` rows. */
internal fun AppDatabase.countPatchTypes(): Int =
    openHelper.readableDatabase
        .query("SELECT COUNT(*) FROM patch_types")
        .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
