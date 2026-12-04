package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The pull's answer is read with the same body `ok`/`error` check as an upload's, and the one
// case that matters on a replacement phone is an old deployment, which reads the pull as an
// upload and refuses it. That must not surface as an upload error.
class PullResponseTest {

    @Test
    fun anOldDeploymentAnswersALikeAnUpload() {
        assertEquals(
            PullResult.ReportTooOld,
            PullResponse.of("""{"ok":false,"error":"missing_syncId"}""")
        )
    }

    @Test
    fun aRefusalKeepsItsCode() {
        assertEquals(
            PullResult.Rejected("unknown_token", null),
            PullResponse.of("""{"ok":false,"error":"unknown_token"}""")
        )
    }

    @Test
    fun aSuccessKeepsTheBody() {
        assertTrue(
            PullResponse.of("""{"ok":true,"sessions":[],"lines":[]}""") is PullResult.Ok
        )
    }

    @Test
    fun aNonJsonAnswerIsUnreachable() {
        assertTrue(PullResponse.of("<!doctype html>") is PullResult.Unreachable)
    }
}
