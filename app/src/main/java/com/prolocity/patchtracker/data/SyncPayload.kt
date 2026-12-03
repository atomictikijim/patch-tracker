package com.prolocity.patchtracker.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Builds the JSON body the league reporting endpoint accepts — see `web/apps-script/README.md`
 * for the contract and for the three Apps Script constraints that shaped it.
 *
 * Deliberately built from the same [PatchAwardLineDetails] rows the `.zip` backup is written from,
 * so an uploaded session and an exported file can never disagree about what was given out.
 *
 * What is NOT in here, on purpose:
 *  - player names, phone numbers, emails — the league already has the roster, and player number
 *    plus division is enough to identify a player for reporting;
 *  - photos — megabytes with no reporting value;
 *  - prices or costs — the server prices each line at report time, so a stale phone cannot
 *    under-report spend;
 *  - the token — the body is assembled without it and [SyncClient] adds it at send time, so the
 *    body can sit on disk waiting for a retry without a secret in it.
 *
 * What IS here about identity: an optional `reporter` block naming the division rep this phone
 * belongs to (`reporterName` + `reporterDivision` from Settings). The token still decides which
 * rep's rows these are — the name only labels that rep's tab on the sheet, and the division fills
 * in awards logged without one. Both blank means the block is left out entirely, which older
 * deployments already handle.
 */
object SyncPayload {

    const val SCHEMA = 1

    fun build(
        session: Session,
        lines: List<PatchAwardLineDetails>,
        syncId: String,
        appVersionName: String,
        appVersionCode: Int,
        reporterName: String = "",
        reporterDivision: String = "",
        exportedAt: LocalDate = LocalDate.now()
    ): String {
        // One award entry per patch-award event, the same grouping the backup uses. Sorted by event
        // id so the same session always serializes identically (helpful when diffing two uploads).
        val awards = JSONArray()
        lines.groupBy { it.eventId }.toSortedMap().forEach { (_, group) ->
            val first = group.first()
            awards.put(
                JSONObject().apply {
                    put("playerNumber", first.playerNumber.trim())
                    put("division", first.division.trim())
                    put("dateEarned", first.dateEarned.toString())
                    put(
                        "patches",
                        JSONArray().apply {
                            group.forEach { line ->
                                put(
                                    JSONObject().apply {
                                        put("name", line.patchName)
                                        put("awardedAtTime", line.awardedAtTime)
                                        put("fulfilledDate", line.fulfilledDate?.toString() ?: JSONObject.NULL)
                                        put("optedForRaffle", line.optedForRaffle)
                                    }
                                )
                            }
                        }
                    )
                }
            )
        }

        return JSONObject().apply {
            put("schema", SCHEMA)
            put("syncId", syncId)
            put("platform", "android")
            put("appVersionName", appVersionName)
            put("appVersionCode", appVersionCode)
            val trimmedName = reporterName.trim()
            val trimmedDivision = reporterDivision.trim()
            if (trimmedName.isNotEmpty() || trimmedDivision.isNotEmpty()) {
                put(
                    "reporter",
                    JSONObject().apply {
                        put("name", trimmedName)
                        put("division", trimmedDivision)
                    }
                )
            }
            put(
                "session",
                JSONObject().apply {
                    put("name", session.name)
                    put("createdDate", session.createdDate.toString())
                    put("exportedAt", exportedAt.toString())
                }
            )
            put("awards", awards)
        }.toString()
    }
}
