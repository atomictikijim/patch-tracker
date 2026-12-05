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
 * belongs to — their 5-digit roster player number (reps are players, and that number is unique
 * league-wide), the name to label the tab with, and the divisions they report for (one token, up
 * to [MAX_DIVISIONS]). The token still decides which rep's rows these are; all blank means the
 * block is left out entirely, which older deployments already handle.
 */
object SyncPayload {

    const val SCHEMA = 1

    /** The sheet's `reporter.playerNumber` is exactly this many digits, or blank. */
    const val PLAYER_NUMBER_LENGTH = 5

    /** Each entry of the sheet's `reporter.divisions` is exactly this many digits. */
    const val DIVISION_LENGTH = 3

    /** The endpoint refuses more declared divisions than this (`too_many_divisions`, `max: 10`). */
    const val MAX_DIVISIONS = 10

    /** The sheet trims `reporter.name` and rejects anything longer than this many characters. */
    const val REPORTER_NAME_MAX_LENGTH = 40

    /**
     * Why the rep's declared player number cannot be sent, or null when it can.
     *
     * The endpoint rejects the **whole upload** — every award line with it — when
     * `reporter.playerNumber` is not 5 digits, so the phone says so before sending rather than
     * letting a rep lose a session's upload to a typo. Blank is fine: it means "no number", and the
     * sheet then falls back to the token's own name.
     */
    fun playerNumberProblem(playerNumber: String): String? {
        val trimmed = playerNumber.trim()
        val looksRight = trimmed.length == PLAYER_NUMBER_LENGTH && trimmed.all { it.isDigit() }
        if (trimmed.isEmpty() || looksRight) return null
        return "Your player number in Settings must be 5 digits (or blank) — the league report " +
            "would reject this upload."
    }

    /**
     * Why the divisions the rep declares cannot be sent, or null when they can.
     *
     * Same deal as [playerNumberProblem]: every entry must be 3 digits and there can be at most
     * [MAX_DIVISIONS], and anything else rejects the entire upload, so it is worth saying here
     * where the rep can still fix it. Blank is fine — the award lines carry their own divisions
     * and the sheet uses those.
     */
    fun divisionsProblem(divisions: List<String>): String? {
        val entered = divisions.map { it.trim() }.filter { it.isNotEmpty() }
        if (entered.any { it.length != DIVISION_LENGTH || it.any { c -> !c.isDigit() } }) {
            return "Each division in Settings must be 3 digits (or blank) — the league report " +
                "would reject this upload."
        }
        if (entered.size > MAX_DIVISIONS) {
            return "Up to $MAX_DIVISIONS divisions can be listed in Settings — the league report " +
                "would reject this upload."
        }
        return null
    }

    /**
     * The awards in this session that carry no division, as the lines a before-export warning
     * shows: `<player> · <patch(es)> · <date earned>`. Exporting finalizes the session, so this is
     * the last moment those divisions can be filled in — but it is a warning, never a gate.
     */
    fun undivisionedAwards(lines: List<PatchAwardLineDetails>): List<String> =
        lines.groupBy { it.eventId }.toSortedMap().values
            .filter { group -> group.first().division.trim().isEmpty() }
            .map { group ->
                val first = group.first()
                "${first.playerName} · ${group.map { it.patchName }.sorted().joinToString(", ")} · " +
                    first.dateEarned
            }

    /**
     * Why the rep's declared name cannot be sent, or null when it can.
     *
     * The endpoint trims `reporter.name` and rejects the **whole upload** — every award line with
     * it — when what is left is longer than [REPORTER_NAME_MAX_LENGTH], so the phone says so before
     * sending rather than letting a long name silently block a session's upload. Blank is fine: the
     * sheet then falls back to the name the league owner set on the token.
     */
    fun reporterNameProblem(reporterName: String): String? {
        val trimmed = reporterName.trim()
        if (trimmed.length <= REPORTER_NAME_MAX_LENGTH) return null
        return "Your name in Settings must be $REPORTER_NAME_MAX_LENGTH characters or fewer — " +
            "the league report would reject this upload."
    }

    fun build(
        session: Session,
        lines: List<PatchAwardLineDetails>,
        syncId: String,
        appVersionName: String,
        appVersionCode: Int,
        reporterName: String = "",
        reporterPlayerNumber: String = "",
        reporterDivisions: List<String> = emptyList(),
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
                                        // The rep's "$1 collected" mark for a repeat patch. A phone
                                        // that predates it sends no key, and the sheet records false.
                                        put("feePaid", line.repeatFeePaid)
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
            val trimmedNumber = reporterPlayerNumber.trim()
            val sentDivisions = reporterDivisions.map { it.trim() }.filter { it.isNotEmpty() }
            if (trimmedName.isNotEmpty() || trimmedNumber.isNotEmpty() || sentDivisions.isNotEmpty()) {
                put(
                    "reporter",
                    JSONObject().apply {
                        put("name", trimmedName)
                        put("playerNumber", trimmedNumber)
                        if (sentDivisions.isNotEmpty()) {
                            put("divisions", JSONArray().apply { sentDivisions.forEach { put(it) } })
                        }
                        // An older deployment fills a rep's awards from this one field, so it is sent
                        // only when unambiguous — never alongside two or more declarations.
                        if (sentDivisions.size == 1) put("division", sentDivisions.first())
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
