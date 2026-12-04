package com.prolocity.patchtracker.data

import android.content.Context
import java.io.File

/**
 * Remembers that a session has been uploaded to the league report at least once.
 *
 * Only an unfinalized session needs this: once the rep removes every patch, the session has no
 * lines left to make [SyncGate] show Sync, but the sheet still holds the rows the earlier upload
 * wrote — and a tap is the only way to clear them. Without the record, a session the sheet has
 * never seen could send an empty body and leave a zero-line `Sessions` row behind.
 *
 * The marker is written only after the endpoint accepts an upload, never when the request is
 * prepared: a failed first attempt must not count. It mirrors [PendingSync]'s file plumbing (an
 * empty file under `filesDir`, no token, no session data) and is cleared with the session, beside
 * the prepared body.
 */
object SessionSyncState {

    private fun directory(context: Context): File =
        File(context.filesDir, "sync_state").apply { mkdirs() }

    private fun file(context: Context, sessionId: Long): File =
        File(directory(context), "session_$sessionId")

    fun markUploaded(context: Context, sessionId: Long) {
        file(context, sessionId).writeText("")
    }

    fun hasUploaded(context: Context, sessionId: Long): Boolean = file(context, sessionId).exists()

    fun clear(context: Context, sessionId: Long) {
        file(context, sessionId).delete()
    }
}
