package com.prolocity.patchtracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayerDao {
    @Query("SELECT * FROM players ORDER BY name ASC")
    fun getAll(): Flow<List<Player>>

    // One-shot snapshot for bulk operations (e.g. CSV import dedup/lookup), not observed.
    @Query("SELECT * FROM players")
    suspend fun getAllList(): List<Player>

    @Query("SELECT * FROM players WHERE id = :id")
    suspend fun getById(id: Long): Player?

    @Insert
    suspend fun insert(player: Player): Long

    @Update
    suspend fun update(player: Player)

    @Delete
    suspend fun delete(player: Player)

    // The end-of-season reset: every player, every patch record and every team slot, in one
    // transaction. Deleting a player already takes their awards and roster rows with it through the
    // FK cascades, but the rows are deleted here in order instead: a surviving roster row would keep
    // that number out of a team in that division next season, and a surviving award would outlive the
    // player it belongs to. Patch types and sessions are untouched.
    @Transaction
    suspend fun clearAll() {
        deleteAllAwardLines()
        deleteAllAwardEvents()
        deleteAllTeamMembers()
        deleteAllPlayers()
    }

    @Query("DELETE FROM patch_award_lines")
    suspend fun deleteAllAwardLines()

    @Query("DELETE FROM patch_award_events")
    suspend fun deleteAllAwardEvents()

    @Query("DELETE FROM team_members")
    suspend fun deleteAllTeamMembers()

    @Query("DELETE FROM players")
    suspend fun deleteAllPlayers()
}
