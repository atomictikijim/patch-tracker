package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// The restore's rules are pure, so they are pinned here without a database or a network: an owed
// line that finalizing carried into the next session must come back once, a session the phone
// already has is skipped, and a session with no lines is nothing to rebuild.
class RestorePlanTest {

    private val json = """
        {"ok":true,"schema":1,"reporterId":"rep-1",
         "reporterName":"Dana","reporterPlayerNumber":"12345",
         "reporterDivisions":["012","034"],
         "sessions":[
           {"syncId":"s-old","name":"Summer 2026","createdDate":"2026-05-01","exportedAt":"2026-07-20","uploadedAt":"2026-07-20T18:04:11.000Z","lineCount":2},
           {"syncId":"s-new","name":"Fall 2026","createdDate":"2026-11-01","exportedAt":"2026-11-15","uploadedAt":"2026-11-15T20:00:00.000Z","lineCount":2}
         ],
         "lines":[
           {"syncId":"s-old","playerNumber":"12345","division":"012","dateEarned":"2026-06-02","patchName":"8-Ball on the Break","awardedAtTime":true,"fulfilledDate":null,"optedForRaffle":false},
           {"syncId":"s-old","playerNumber":"12345","division":"012","dateEarned":"2026-06-02","patchName":"Mini Slam","awardedAtTime":false,"fulfilledDate":null,"optedForRaffle":false},
           {"syncId":"s-new","playerNumber":"12345","division":"012","dateEarned":"2026-06-02","patchName":"Mini Slam","awardedAtTime":false,"fulfilledDate":null,"optedForRaffle":false},
           {"syncId":"s-new","playerNumber":"12345","division":"012","dateEarned":"2026-11-02","patchName":"Mini Slam","awardedAtTime":true,"fulfilledDate":null,"optedForRaffle":false}
         ]}
    """.trimIndent()

    private val plan = RestorePlan.of(json, emptySet())!!

    @Test
    fun sessionsComeBackOldestFirst() {
        assertEquals(listOf("s-old", "s-new"), plan.sessions.map { it.syncId })
    }

    @Test
    fun anOwedLineCarriedForwardIsKeptOnlyInTheNewerSession() {
        assertEquals(1, plan.sessions.first { it.syncId == "s-old" }.awards.sumOf { it.lines.size })
        assertEquals(2, plan.sessions.first { it.syncId == "s-new" }.awards.sumOf { it.lines.size })
    }

    @Test
    fun aSessionThePhoneAlreadyHasIsSkipped() {
        val skipped = RestorePlan.of(json, setOf("s-old"))!!
        assertEquals(listOf("s-new"), skipped.sessions.map { it.syncId })
        assertEquals(1, skipped.skipped)
    }

    @Test
    fun anEmptySessionIsSkipped() {
        val withEmpty = """
            {"ok":true,"reporterName":"","reporterPlayerNumber":"","reporterDivisions":[],
             "sessions":[{"syncId":"s-empty","name":"Empty","createdDate":"2027-01-01","exportedAt":"2027-01-01","uploadedAt":"","lineCount":0}],
             "lines":[]}
        """.trimIndent()
        assertTrue(RestorePlan.of(withEmpty, emptySet())!!.sessions.isEmpty())
    }

    @Test
    fun theIdentityComesBack() {
        assertEquals(RestoredIdentity("Dana", "12345", listOf("012", "034")), plan.identity)
    }

    @Test
    fun aRestoredLineCarriesItsFeeMark() {
        val withFee = """
            {"ok":true,"reporterName":"Dana","reporterPlayerNumber":"12345","reporterDivisions":[],
             "sessions":[{"syncId":"s-fee","name":"Fall 2026","createdDate":"2026-11-01","exportedAt":"2026-11-15","uploadedAt":"","lineCount":2}],
             "lines":[
               {"syncId":"s-fee","playerNumber":"12345","division":"012","dateEarned":"2026-11-02","patchName":"Mini Slam","awardedAtTime":true,"fulfilledDate":null,"optedForRaffle":false,"feePaid":true},
               {"syncId":"s-fee","playerNumber":"12345","division":"012","dateEarned":"2026-11-02","patchName":"8-Ball on the Break","awardedAtTime":true,"fulfilledDate":null,"optedForRaffle":false,"feePaid":false}
             ]}
        """.trimIndent()
        val lines = RestorePlan.of(withFee, emptySet())!!.sessions.single().awards.single().lines
        val byName = lines.associateBy { it.patchName }
        assertTrue(byName.getValue("Mini Slam").repeatFeePaid)
        assertFalse(byName.getValue("8-Ball on the Break").repeatFeePaid)
    }

    @Test
    fun aLineWithoutAFeeMarkCountsAsPaid() {
        val lines = plan.sessions.flatMap { it.awards }.flatMap { it.lines }
        assertTrue(lines.isNotEmpty())
        assertTrue(
            "every line in this fixture predates feePaid",
            lines.all { it.repeatFeePaid }
        )
    }

    @Test
    fun twoAwardsOnOneDayStaySeparate() {
        val newest = plan.sessions.first { it.syncId == "s-new" }
        assertEquals(2, newest.awards.size)
        assertEquals(LocalDate.of(2026, 6, 2), newest.awards.first().dateEarned)
        assertEquals(listOf("Mini Slam"), newest.awards.first().lines.map { it.patchName })
    }

    @Test
    fun brokenJsonIsNoRestore() {
        assertNull(RestorePlan.of("not json", emptySet()))
    }
}
