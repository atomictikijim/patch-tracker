package com.prolocity.patchtracker.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

// Pins the cost definitions the owner invoices from (WEB_REPORTING_PLAN.md's "Report definitions"):
// raffle and owed lines are never spend, an unpriced issued line is counted but not costed at zero,
// and the CSV columns/escaping do not drift. A wrong number here reaches a real invoice.
class SessionReportTest {

    private val session = Session(
        id = 3,
        name = "Summer 2026",
        createdDate = LocalDate.of(2026, 5, 1),
        isCurrent = false,
        isFinalized = false
    )

    private fun line(
        lineId: Long,
        patchName: String,
        unitCostCents: Int?,
        awardedAtTime: Boolean = true,
        fulfilledDate: LocalDate? = null,
        optedForRaffle: Boolean = false,
        playerName: String = "Ada Lovelace",
        division: String = "041"
    ) = PatchAwardLineDetails(
        lineId = lineId,
        eventId = 1,
        playerId = 7,
        playerName = playerName,
        playerNumber = "11111",
        sessionId = 3,
        sessionName = "Summer 2026",
        sessionCreatedDate = LocalDate.of(2026, 5, 1),
        sessionFinalized = false,
        division = division,
        dateEarned = LocalDate.of(2026, 6, 2),
        photoPath = null,
        patchTypeId = lineId,
        patchName = patchName,
        patchIconKey = null,
        patchBadgeText = null,
        patchImagePath = null,
        awardedAtTime = awardedAtTime,
        fulfilledDate = fulfilledDate,
        optedForRaffle = optedForRaffle,
        patchUnitCostCents = unitCostCents
    )

    @Test
    fun `counts issued owed and raffle separately and costs only what was handed over`() {
        val summary = summarizeSessionCost(
            listOf(
                line(1, "8-Ball Break and Run", 500),
                line(2, "Mini Slam", 750),
                line(3, "9-Ball Run", 400, awardedAtTime = false),
                line(4, "8 on the Break", 900, awardedAtTime = false, optedForRaffle = true)
            )
        )
        assertEquals(2, summary.issuedCount)
        assertEquals(1250, summary.issuedCostCents)
        assertEquals(0, summary.unpricedIssuedCount)
        assertEquals(1, summary.owedCount)
        assertEquals(1, summary.raffleCount)
    }

    @Test
    fun `an owed patch marked fulfilled counts as issued`() {
        val summary = summarizeSessionCost(
            listOf(line(1, "Mini Slam", 600, awardedAtTime = false, fulfilledDate = LocalDate.of(2026, 6, 20)))
        )
        assertEquals(1, summary.issuedCount)
        assertEquals(600, summary.issuedCostCents)
        assertEquals(0, summary.owedCount)
    }

    @Test
    fun `an issued patch with no price is counted but never costed at zero`() {
        val summary = summarizeSessionCost(
            listOf(
                line(1, "League Custom Patch", null),
                line(2, "Mini Slam", 600),
                line(3, "8 on the Break", null, optedForRaffle = true)
            )
        )
        assertEquals(2, summary.issuedCount)
        assertEquals(600, summary.issuedCostCents)
        assertEquals(1, summary.unpricedIssuedCount)
        // A raffle line is not "unpriced" — it never had a patch to price.
        assertEquals(1, summary.raffleCount)
    }

    @Test
    fun `an empty session has an all-zero summary`() {
        assertEquals(SessionCostSummary(), summarizeSessionCost(emptyList()))
    }

    @Test
    fun `money is formatted from integer cents`() {
        assertEquals("$0.00", formatCents(0))
        assertEquals("$0.05", formatCents(5))
        assertEquals("$5.00", formatCents(500))
        assertEquals("$123.45", formatCents(12345))
    }

    @Test
    fun `price text parses dollars and cents, and rejects anything that is not an amount`() {
        assertEquals(500, parsePriceCents("5"))
        assertEquals(500, parsePriceCents("5.0"))
        assertEquals(500, parsePriceCents("5.00"))
        assertEquals(500, parsePriceCents("$5.00"))
        assertEquals(50, parsePriceCents(".50"))
        assertEquals(0, parsePriceCents("0"))
        assertNull(parsePriceCents(""))
        assertNull(parsePriceCents("   "))
        assertNull(parsePriceCents("5.001"))
        assertNull(parsePriceCents("5.0.0"))
        assertNull(parsePriceCents("abc"))
        assertNull(parsePriceCents("-5"))
        assertNull(parsePriceCents("."))

        assertTrue(isValidPriceText(""))
        assertTrue(isValidPriceText("5.00"))
        assertTrue(!isValidPriceText("5.001"))
    }

    private fun csvFor(lines: List<PatchAwardLineDetails>): String =
        buildSessionCsv(buildSessionBackupData(session, lines, exportedAt = LocalDate.of(2026, 7, 1)))

    @Test
    fun `the csv has one row per patch line with the report columns`() {
        val csv = csvFor(
            listOf(
                line(1, "8-Ball Break and Run", 500),
                line(2, "Mini Slam", 600, awardedAtTime = false, fulfilledDate = LocalDate.of(2026, 6, 20)),
                line(3, "9-Ball Run", 400, awardedAtTime = false),
                line(4, "8 on the Break", 900, awardedAtTime = false, optedForRaffle = true)
            )
        )
        val rows = csv.trimEnd().split("\r\n")
        assertEquals(
            "Session,Created,Exported,Date earned,Division,Player,Player number,Patch,Status," +
                "Fulfilled,Raffle,Unit cost,Line cost",
            rows[0]
        )
        assertEquals(5, rows.size) // header + 4 lines
        assertTrue(rows.any { it.contains("8-Ball Break and Run,Issued,,no,$5.00,$5.00") })
        assertTrue(rows.any { it.contains("Mini Slam,Issued,2026-06-20,no,$6.00,$6.00") })
        // Owed: priced but not spend, so the unit cost is shown and the line cost left blank.
        assertTrue(rows.any { it.contains("9-Ball Run,Owed,,no,$4.00,") })
        assertTrue(rows.any { it.contains("8 on the Break,Raffle,,yes,$9.00,") })
    }

    @Test
    fun `cells containing commas or quotes are escaped`() {
        val csv = csvFor(listOf(line(1, "Break, Run \"20-0\"", 500, playerName = "Lovelace, Ada")))
        assertTrue(csv.contains("\"Lovelace, Ada\""))
        assertTrue(csv.contains("\"Break, Run \"\"20-0\"\"\""))
        // The escaped row still parses back to the same number of columns through the app's parser.
        val parsed = parseCsv(csv)
        assertEquals(13, parsed[0].size)
        assertEquals(13, parsed[1].size)
        assertEquals("Lovelace, Ada", parsed[1][5])
        assertEquals("Break, Run \"20-0\"", parsed[1][7])
    }

    @Test
    fun `the backup records each line's price and carries the csv alongside`() {
        val data = buildSessionBackupData(
            session,
            listOf(line(1, "Mini Slam", 600), line(2, "League Custom Patch", null)),
            exportedAt = LocalDate.of(2026, 7, 1)
        )
        val zipBytes = ByteArrayOutputStream().also { writeSessionBackup(it, data) }.toByteArray()

        val entries = mutableMapOf<String, String>()
        ZipInputStream(zipBytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        assertEquals(setOf("session.json", "report.csv"), entries.keys)

        val patches = JSONObject(entries.getValue("session.json"))
            .getJSONArray("awards").getJSONObject(0).getJSONArray("patches")
        assertEquals(600, patches.getJSONObject(0).getInt("unitCostCents"))
        assertTrue(
            "an unpriced patch is written as null, not as 0",
            patches.getJSONObject(1).isNull("unitCostCents")
        )
        assertTrue(entries.getValue("report.csv").contains(",Mini Slam,Issued,,no,$6.00,$6.00"))
    }

    @Test
    fun `a backup written before prices existed reads back unpriced`() {
        val legacy = JSONObject(
            """
            {
              "sessionName": "Spring 2026",
              "createdDate": "2026-01-15",
              "exportedAt": "2026-01-20",
              "awards": [
                {
                  "playerName": "Grace Hopper",
                  "playerNumber": "22222",
                  "division": "112",
                  "dateEarned": "2026-01-16",
                  "photoFileName": null,
                  "patches": [
                    {
                      "name": "Mini Slam",
                      "iconKey": "mini_slam",
                      "badgeText": null,
                      "photoFileName": null,
                      "awardedAtTime": true,
                      "fulfilledDate": null,
                      "optedForRaffle": false
                    }
                  ]
                }
              ]
            }
            """.trimIndent()
        )

        val data = fromJson(legacy) { null }
        assertEquals("Spring 2026", data.sessionName)
        assertNull(data.awards.single().patches.single().unitCostCents)
        // The reopened backup is still costable: unpriced, not free.
        assertEquals(1, summarizeBackupCost(data.awards).unpricedIssuedCount)
    }
}
