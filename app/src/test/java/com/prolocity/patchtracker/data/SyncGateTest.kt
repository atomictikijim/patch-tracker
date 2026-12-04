package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

// The session screen's League Report section shows for an open session too, so the table of states
// lives here where a JVM test can pin it, rather than inline in Compose where nothing can.
class SyncGateTest {

    @Test
    fun anOpenSessionWithLinesIsReady() {
        assertEquals(SyncGateState.READY, SyncGate.of(false, 1, false, false))
    }

    @Test
    fun anEmptyOpenSessionNeverSyncedIsHidden() {
        assertEquals(SyncGateState.HIDDEN, SyncGate.of(false, 0, false, false))
    }

    @Test
    fun anEmptyOpenSessionSyncedBeforeIsReady() {
        // The rep removed every patch after a sync, so Sync must still clear that session's rows.
        assertEquals(SyncGateState.READY, SyncGate.of(false, 0, true, false))
    }

    @Test
    fun aFinalizedSessionWithAPreparedBodyIsReady() {
        assertEquals(SyncGateState.READY, SyncGate.of(true, 1, true, true))
    }

    @Test
    fun aFinalizedSessionWithNothingPreparedSaysNothingToSync() {
        assertEquals(SyncGateState.NOTHING_TO_SYNC, SyncGate.of(true, 1, true, false))
    }

    @Test
    fun aFinalizedSessionCountsOnlyThePreparedBody() {
        // An empty finalized session has nothing to send: the marker and its lines are irrelevant.
        assertEquals(SyncGateState.NOTHING_TO_SYNC, SyncGate.of(true, 0, false, false))
    }
}
