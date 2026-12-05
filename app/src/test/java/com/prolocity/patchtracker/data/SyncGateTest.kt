package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The session screen's League Report section shows for an open session too, so the table of states
// lives here where a JVM test can pin it, rather than inline in Compose where nothing can.
class SyncGateTest {

    @Test
    fun anOpenSessionWithLinesIsReady() {
        // Never uploaded, so every line is unsynced and there is something to send.
        assertEquals(SyncGateState.READY, SyncGate.of(false, 1, false, true, false))
    }

    @Test
    fun anEmptyOpenSessionNeverSyncedIsHidden() {
        assertEquals(SyncGateState.HIDDEN, SyncGate.of(false, 0, false, false, false))
    }

    @Test
    fun anEmptyOpenSessionSyncedBeforeIsReady() {
        // The rep removed every patch after a sync, so Sync must still clear that session's rows.
        assertEquals(SyncGateState.READY, SyncGate.of(false, 0, true, false, false))
    }

    @Test
    fun aFinalizedSessionWithAPreparedBodyIsReady() {
        assertEquals(SyncGateState.READY, SyncGate.of(true, 1, true, false, true))
    }

    @Test
    fun aFinalizedSessionWithNothingPreparedSaysNothingToSync() {
        assertEquals(SyncGateState.NOTHING_TO_SYNC, SyncGate.of(true, 1, true, false, false))
    }

    @Test
    fun anEmptyOpenSessionSyncedBeforeMayStillSend() {
        // The clear: the rep removed every patch, and this tap is how the sheet's rows go.
        assertTrue(SyncGate.maySendOpenBody(0, true))
    }

    @Test
    fun anEmptyOpenSessionNeverSyncedMayNotSend() {
        assertFalse(SyncGate.maySendOpenBody(0, false))
    }

    @Test
    fun anOpenSessionWithLinesMaySend() {
        assertTrue(SyncGate.maySendOpenBody(1, false))
    }

    @Test
    fun aFinalizedSessionCountsOnlyThePreparedBody() {
        // An empty finalized session has nothing to send: the marker and its lines are irrelevant.
        assertEquals(SyncGateState.NOTHING_TO_SYNC, SyncGate.of(true, 0, false, false, false))
    }

    @Test
    fun anOpenSessionWithAnUnsyncedLineIsReady() {
        // Uploaded before, and one award changed since, so that change still has to reach the sheet.
        assertEquals(SyncGateState.READY, SyncGate.of(false, 2, true, true, false))
    }

    @Test
    fun anOpenSessionWithEveryLineSyncedHasNothingToSync() {
        assertEquals(SyncGateState.NOTHING_TO_SYNC, SyncGate.of(false, 2, true, false, false))
    }

    @Test
    fun anOpenSessionNeverUploadedIsReady() {
        assertEquals(SyncGateState.READY, SyncGate.of(false, 2, false, false, false))
    }

    @Test
    fun anEmptySessionNeverUploadedIsHiddenAndAnUploadedOneCanClear() {
        assertEquals(SyncGateState.HIDDEN, SyncGate.of(false, 0, false, false, false))
        assertEquals(SyncGateState.READY, SyncGate.of(false, 0, true, false, false))
    }
}
