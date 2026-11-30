package com.prolocity.patchtracker.data

import android.content.Context
import java.io.File

/**
 * The upload body for a session, written when the session is exported and kept until an upload
 * succeeds.
 *
 * It has to be persisted on disk rather than rebuilt later: finalizing a session deletes its
 * awarded patch lines (only the still-owed ones carry forward to the current session), so by the
 * time you would want to retry, the rows are gone. The file holds no token — [SyncClient] adds
 * that at send time — so a pending upload sitting on the device contains nothing secret.
 */
object PendingSync {

    private fun directory(context: Context): File =
        File(context.filesDir, "pending_sync").apply { mkdirs() }

    private fun file(context: Context, sessionId: Long): File =
        File(directory(context), "session_$sessionId.json")

    fun save(context: Context, sessionId: Long, payload: String) {
        file(context, sessionId).writeText(payload, Charsets.UTF_8)
    }

    fun load(context: Context, sessionId: Long): String? =
        file(context, sessionId).takeIf { it.exists() }?.readText(Charsets.UTF_8)

    fun has(context: Context, sessionId: Long): Boolean = file(context, sessionId).exists()

    fun clear(context: Context, sessionId: Long) {
        file(context, sessionId).delete()
        Unit
    }
}
