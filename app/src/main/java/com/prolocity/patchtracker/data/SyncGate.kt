package com.prolocity.patchtracker.data

/**
 * How much of the League Report section a session screen shows. [HIDDEN] means the session has
 * nothing to report and has never been synced; [NOTHING_TO_SYNC] means it is finalized and has no
 * prepared body left; [READY] means Sync is offered.
 */
enum class SyncGateState { HIDDEN, NOTHING_TO_SYNC, READY }

/**
 * The session screen's League Report states, split out of Compose so a JVM test can pin the table.
 *
 * An open (unfinalized) session is offered Sync as soon as one of its patch lines changed since
 * the last successful upload, so a rep can keep the league report current during league night
 * without exporting — and a tap with nothing changed sends nothing. An open session whose last patch
 * was removed is still offered Sync once an upload has succeeded, because that tap is the only way to
 * clear its rows on the sheet. A first attempt that fails never sets the marker (see
 * [SessionSyncState]), so an empty session the sheet has never seen cannot send an empty body.
 *
 * A finalized session keeps today's behaviour: offered Sync when its prepared [PendingSync] body
 * is waiting, "nothing to sync" otherwise.
 */
object SyncGate {
    fun of(
        finalized: Boolean,
        lineCount: Int,
        uploadedBefore: Boolean,
        anyUnsynced: Boolean,
        hasPendingUpload: Boolean
    ): SyncGateState = when {
        finalized -> if (hasPendingUpload) SyncGateState.READY else SyncGateState.NOTHING_TO_SYNC
        anyUnsynced -> SyncGateState.READY
        lineCount == 0 && uploadedBefore -> SyncGateState.READY
        lineCount == 0 -> SyncGateState.HIDDEN
        // An open session with lines but no successful upload cannot be "nothing to sync": its
        // lines are inserted unsynced (and a restored session's lines come in unsynced too), so
        // this only guards a lost mark; sending is the harmless replacement.
        !uploadedBefore -> SyncGateState.READY
        else -> SyncGateState.NOTHING_TO_SYNC
    }

    /**
     * Whether an open session's live tap may send its body. A session that has never reached
     * the sheet and has no awards has nothing to send, so it is refused; anything else may
     * send — once an upload has succeeded, an empty body is the clear, not a mistake.
     */
    fun maySendOpenBody(lineCount: Int, uploadedBefore: Boolean): Boolean =
        uploadedBefore || lineCount > 0
}
