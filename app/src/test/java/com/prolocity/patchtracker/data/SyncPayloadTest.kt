package com.prolocity.patchtracker.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// The upload body is the one thing that has to match `web/apps-script/Code.gs` exactly, and the one
// thing that cannot be re-derived once it is wrong in the wild: a stored session that carries the
// wrong field name uploads nothing useful. These tests pin the shape, and pin what must NOT be in it.
class SyncPayloadTest {

    private val session = Session(
        id = 3,
        name = "Summer 2026",
        createdDate = LocalDate.of(2026, 5, 1),
        isCurrent = false,
        isFinalized = true,
        syncId = "sync-abc"
    )

    private fun line(
        eventId: Long,
        patchName: String,
        playerNumber: String = " 12345 ",
        division: String = "012",
        dateEarned: LocalDate = LocalDate.of(2026, 6, 2),
        awardedAtTime: Boolean = true,
        fulfilledDate: LocalDate? = null,
        optedForRaffle: Boolean = false,
        repeatFeePaid: Boolean = false,
        playerName: String = "Ada Lovelace",
        photoPath: String? = "/data/user/0/photos/face.jpg"
    ) = PatchAwardLineDetails(
        lineId = eventId * 10,
        eventId = eventId,
        playerId = 7,
        playerName = playerName,
        playerNumber = playerNumber,
        sessionId = 3,
        sessionName = "Summer 2026",
        sessionCreatedDate = LocalDate.of(2026, 5, 1),
        sessionFinalized = true,
        division = division,
        dateEarned = dateEarned,
        photoPath = photoPath,
        patchTypeId = 1,
        patchName = patchName,
        patchIconKey = "break_run_8",
        patchBadgeText = null,
        patchImagePath = "/data/user/0/photos/custom.jpg",
        awardedAtTime = awardedAtTime,
        fulfilledDate = fulfilledDate,
        optedForRaffle = optedForRaffle,
        syncedAt = null,
        repeatFeePaid = repeatFeePaid
    )

    private fun build(lines: List<PatchAwardLineDetails>): JSONObject = JSONObject(
        SyncPayload.build(
            session = session,
            lines = lines,
            syncId = "sync-abc",
            appVersionName = "1.0",
            appVersionCode = 8,
            exportedAt = LocalDate.of(2026, 7, 20)
        )
    )

    @Test
    fun buildsTheShapeTheEndpointExpects() {
        // One award entry (same eventId) carrying three patch lines — the shape the report expects.
        val json = build(
            listOf(
                line(1, "8-Ball on the Break"),
                line(1, "Mini Slam", awardedAtTime = false, fulfilledDate = LocalDate.of(2026, 6, 9)),
                line(1, "Rackless", awardedAtTime = false, optedForRaffle = true)
            )
        )

        assertEquals(1, json.getInt("schema"))
        assertEquals("sync-abc", json.getString("syncId"))
        assertEquals("android", json.getString("platform"))
        assertEquals("1.0", json.getString("appVersionName"))
        assertEquals(8, json.getInt("appVersionCode"))

        val sessionJson = json.getJSONObject("session")
        assertEquals("Summer 2026", sessionJson.getString("name"))
        assertEquals("2026-05-01", sessionJson.getString("createdDate"))
        assertEquals("2026-07-20", sessionJson.getString("exportedAt"))

        val awards = json.getJSONArray("awards")
        assertEquals(1, awards.length())
        val award = awards.getJSONObject(0)
        assertEquals("12345", award.getString("playerNumber"))
        assertEquals("012", award.getString("division"))
        assertEquals("2026-06-02", award.getString("dateEarned"))

        val patches = award.getJSONArray("patches")
        assertEquals(3, patches.length())
        assertEquals("8-Ball on the Break", patches.getJSONObject(0).getString("name"))
        assertTrue(patches.getJSONObject(0).getBoolean("awardedAtTime"))
        assertTrue(patches.getJSONObject(0).isNull("fulfilledDate"))

        assertEquals("2026-06-09", patches.getJSONObject(1).getString("fulfilledDate"))

        assertTrue(patches.getJSONObject(2).getBoolean("optedForRaffle"))
    }

    @Test
    fun carriesEachLinesFeeMark() {
        val json = build(
            listOf(
                line(1, "8-Ball on the Break"),
                line(1, "Mini Slam", awardedAtTime = false, repeatFeePaid = true)
            )
        )
        val patches = json.getJSONArray("awards").getJSONObject(0).getJSONArray("patches")
        assertFalse(
            "a first award carries no $1",
            patches.getJSONObject(0).getBoolean("feePaid")
        )
        assertTrue(
            "the rep marked the repeat's $1 collected",
            patches.getJSONObject(1).getBoolean("feePaid")
        )
    }

    @Test
    fun groupsSeparateEventsIntoSeparateAwards() {
        val json = build(
            listOf(
                line(1, "8-Ball on the Break"),
                line(2, "9-Ball on the Break", playerNumber = "67890", dateEarned = LocalDate.of(2026, 6, 9))
            )
        )
        val awards = json.getJSONArray("awards")
        assertEquals(2, awards.length())
        assertEquals("12345", awards.getJSONObject(0).getString("playerNumber"))
        assertEquals("67890", awards.getJSONObject(1).getString("playerNumber"))
        assertEquals("2026-06-09", awards.getJSONObject(1).getString("dateEarned"))
    }

    @Test
    fun leavesOutNamesPhotosAndTheToken() {
        val text = SyncPayload.build(
            session = session,
            lines = listOf(line(1, "8-Ball on the Break")),
            syncId = "sync-abc",
            appVersionName = "1.0",
            appVersionCode = 8
        )

        val json = JSONObject(text)
        assertFalse("the token is added by SyncClient at send time", json.has("token"))
        assertFalse("player names stay on the device", text.contains("Ada Lovelace"))
        assertFalse("photos stay on the device", text.contains("face.jpg"))
        assertFalse("custom patch photos stay on the device", text.contains("custom.jpg"))
        assertFalse("prices are the server's job", text.contains("cost"))
    }

    @Test
    fun namesTheReportingRepSoTheirTabCanBeLabelled() {
        val json = JSONObject(
            SyncPayload.build(
                session = session,
                lines = listOf(line(1, "8-Ball on the Break")),
                syncId = "sync-abc",
                appVersionName = "1.0",
                appVersionCode = 8,
                reporterName = " Dana ",
                reporterPlayerNumber = " 12345 ",
                reporterDivisions = listOf(" 012 ")
            )
        )
        val reporter = json.getJSONObject("reporter")
        assertEquals("Dana", reporter.getString("name"))
        assertEquals("12345", reporter.getString("playerNumber"))
        assertEquals("012", reporter.getJSONArray("divisions").getString(0))
        assertEquals("012", reporter.getString("division"))
    }

    @Test
    fun sendsEveryDeclaredDivisionAndTheLegacyFieldOnlyForOne() {
        // One token for a rep who covers several divisions; `division` is what an older deployment
        // fills awards from, so it may only be sent when it is unambiguous.
        val reporter = JSONObject(
            SyncPayload.build(
                session = session,
                lines = listOf(line(1, "8-Ball on the Break")),
                syncId = "sync-abc",
                appVersionName = "1.0",
                appVersionCode = 8,
                reporterDivisions = listOf("012", " 034 ")
            )
        ).getJSONObject("reporter")

        val divisions = reporter.getJSONArray("divisions")
        assertEquals(2, divisions.length())
        assertEquals("012", divisions.getString(0))
        assertEquals("034", divisions.getString(1))
        assertFalse("two divisions must not claim one", reporter.has("division"))
    }

    @Test
    fun listsTheAwardsWithNoDivisionBeforeExport() {
        // Exporting finalizes the session, so this is the last moment a division can be filled in;
        // the list is the award fields the rep already sees, not a new data source.
        val lines = listOf(
            line(1, "8-Ball on the Break", division = ""),
            line(1, "Mini Slam", division = ""),
            line(2, "9-Ball on the Break", division = "013", playerNumber = "67890")
        )
        assertEquals(
            listOf("Ada Lovelace · 8-Ball on the Break, Mini Slam · 2026-06-02"),
            SyncPayload.undivisionedAwards(lines)
        )
        assertTrue(
            "an award with a division is not listed",
            SyncPayload.undivisionedAwards(listOf(line(2, "9-Ball on the Break", division = "013")))
                .isEmpty()
        )
    }

    @Test
    fun sendsTheRosterNumberTheRepIsKnownBy() {
        // Reps are players: this number is the only identity the league can key on safely, so it
        // must travel even when the rep never typed a name.
        val json = JSONObject(
            SyncPayload.build(
                session = session,
                lines = listOf(line(1, "8-Ball on the Break")),
                syncId = "sync-abc",
                appVersionName = "1.0",
                appVersionCode = 8,
                reporterPlayerNumber = "67890"
            )
        )
        val reporter = json.getJSONObject("reporter")
        assertEquals("67890", reporter.getString("playerNumber"))
        assertEquals("", reporter.getString("name"))
        assertFalse("the token is still added only at send time", reporter.has("token"))
    }

    @Test
    fun flagsAPlayerNumberTheServerWouldReject() {
        // The endpoint rejects the whole upload — every line — for a number that is not 5 digits,
        // so the phone must catch it first instead of letting a rep lose a session's upload.
        assertNull("blank means no number", SyncPayload.playerNumberProblem(""))
        assertNull("surrounding spaces are trimmed", SyncPayload.playerNumberProblem(" 12345 "))
        assertNotNull("four digits", SyncPayload.playerNumberProblem("1234"))
        assertNotNull("six digits", SyncPayload.playerNumberProblem("123456"))
        assertNotNull("letters", SyncPayload.playerNumberProblem("1234a"))
        assertNotNull("zero padded is still five, but only exactly", SyncPayload.playerNumberProblem("012345"))
        assertEquals(
            "Your player number in Settings must be 5 digits (or blank) — the league report " +
                "would reject this upload.",
            SyncPayload.playerNumberProblem("1234")
        )
    }

    @Test
    fun flagsANameTheServerWouldReject() {
        // The endpoint trims the name and rejects the whole upload past 40 characters, so a long
        // name is caught here rather than allowed to silently block the session's upload.
        assertNull("blank means no name", SyncPayload.reporterNameProblem(""))
        assertNull("40 characters is the limit", SyncPayload.reporterNameProblem("D".repeat(40)))
        assertNull(
            "it is the trimmed length that counts",
            SyncPayload.reporterNameProblem("  " + "D".repeat(40) + "  ")
        )
        assertNotNull("41 characters", SyncPayload.reporterNameProblem("D".repeat(41)))
        assertNotNull(
            "trimmed to 41",
            SyncPayload.reporterNameProblem("  " + "D".repeat(41) + "  ")
        )
        assertEquals(
            "Your name in Settings must be 40 characters or fewer — the league report would " +
                "reject this upload.",
            SyncPayload.reporterNameProblem("D".repeat(41))
        )
    }

    @Test
    fun flagsADivisionListTheServerWouldReject() {
        // Same whole-upload rejection as the player number, so the same before-send check.
        assertNull("no divisions means no list", SyncPayload.divisionsProblem(emptyList()))
        assertNull("surrounding spaces are trimmed", SyncPayload.divisionsProblem(listOf(" 012 ")))
        assertNull("ten is allowed", SyncPayload.divisionsProblem((0 until 10).map { "0%02d".format(it) }))
        assertNotNull(
            "eleven is too many",
            SyncPayload.divisionsProblem((0 until 11).map { "0%02d".format(it) })
        )
        assertNotNull("two digits", SyncPayload.divisionsProblem(listOf("12")))
        assertNotNull("four digits", SyncPayload.divisionsProblem(listOf("0123")))
        assertNotNull("letters", SyncPayload.divisionsProblem(listOf("01a")))
        assertEquals(
            "Each division in Settings must be 3 digits (or blank) — the league report " +
                "would reject this upload.",
            SyncPayload.divisionsProblem(listOf("12"))
        )
        assertEquals(
            "Up to 10 divisions can be listed in Settings — the league report would reject " +
                "this upload.",
            SyncPayload.divisionsProblem((0 until 11).map { "0%02d".format(it) })
        )
    }

    @Test
    fun sendsOnlyTheDivisionWhenNoNameIsSet() {
        val json = JSONObject(
            SyncPayload.build(
                session = session,
                lines = listOf(line(1, "8-Ball on the Break")),
                syncId = "sync-abc",
                appVersionName = "1.0",
                appVersionCode = 8,
                reporterDivisions = listOf("013")
            )
        )
        assertTrue("a division alone still identifies the tab", json.has("reporter"))
        assertEquals("013", json.getJSONObject("reporter").getString("division"))
        assertEquals("013", json.getJSONObject("reporter").getJSONArray("divisions").getString(0))
        assertEquals("", json.getJSONObject("reporter").getString("name"))
    }

    @Test
    fun leavesOutTheReporterBlockWhenSettingsAreBlank() {
        // What a phone that never filled the fields sends: the endpoint falls back to the name the
        // league owner set on that token, so this must stay byte-identical to the old body.
        val json = build(listOf(line(1, "8-Ball on the Break")))
        assertFalse(json.has("reporter"))
    }

    @Test
    fun keepsPatchOrderWithinAnAward() {
        val json = build(
            listOf(
                line(1, "First"),
                line(1, "Second"),
                line(1, "Third")
            )
        )
        val patches = json.getJSONArray("awards").getJSONObject(0).getJSONArray("patches")
        assertEquals("First", patches.getJSONObject(0).getString("name"))
        assertEquals("Second", patches.getJSONObject(1).getString("name"))
        assertEquals("Third", patches.getJSONObject(2).getString("name"))
    }
}
