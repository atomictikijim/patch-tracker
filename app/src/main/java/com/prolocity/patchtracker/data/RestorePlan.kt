package com.prolocity.patchtracker.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** One patch line to rebuild, exactly as the sheet recorded it. */
data class RestoredLine(
    val patchName: String,
    val awardedAtTime: Boolean,
    val fulfilledDate: LocalDate?,
    val optedForRaffle: Boolean,
    // The rep's $1 for this repeat, as the sheet recorded it. A line with no key comes back
    // paid: a report written before the fee deployment recorded repeats without a fee decision.
    val repeatFeePaid: Boolean = true
)

/** One "award patches to a player" entry, rebuilt from the lines that share its key. */
data class RestoredAward(
    val playerNumber: String,
    val division: String,
    val dateEarned: LocalDate,
    val lines: List<RestoredLine>
)

/** One session to rebuild, with its awards sorted by date and player number. */
data class RestoredSession(
    val syncId: String,
    val name: String,
    val createdDate: LocalDate,
    val awards: List<RestoredAward>
)

/** Who the replacement phone reports as; written only into the fields that are blank. */
data class RestoredIdentity(
    val name: String,
    val playerNumber: String,
    val divisions: List<String>
)

/**
 * What a pull is worth on this phone: [sessions] oldest first (so the last one can become the
 * current session), [identity], and how many of the sheet's sessions this phone already had.
 */
data class RestorePlanResult(
    val sessions: List<RestoredSession>,
    val identity: RestoredIdentity,
    val skipped: Int
)

/**
 * Turns a pull's body into what the phone should insert, adding nothing else.
 *
 * The rules are the spec's, and they are pure so they can be pinned by a JVM test without a
 * database or a network:
 *  - a session in [existingSyncIds] is skipped untouched and counted in `skipped`;
 *  - a session with no lines is skipped (there is nothing to rebuild);
 *  - an owed line that finalizing carried into the next session appears in both sessions' rows, so
 *    the older copy is dropped and only the newer one is kept;
 *  - lines group into one award per (player number, date earned, division);
 *  - sessions come back oldest first.
 */
object RestorePlan {

    fun of(json: String, existingSyncIds: Set<String>): RestorePlanResult? {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            return null
        }

        val identity = RestoredIdentity(
            name = root.optString("reporterName").trim(),
            playerNumber = root.optString("reporterPlayerNumber").trim(),
            divisions = stringList(root.optJSONArray("reporterDivisions"))
        )

        val sessions = (root.optJSONArray("sessions") ?: JSONArray()).objects()
            .mapNotNull { session ->
                val syncId = session.optString("syncId").trim()
                val createdDate = date(session.optString("createdDate")) ?: return@mapNotNull null
                if (syncId.isEmpty()) return@mapNotNull null
                RestorableSession(
                    syncId = syncId,
                    name = session.optString("name").trim(),
                    createdDate = createdDate
                )
            }
            .sortedByDescending { it.createdDate }

        val linesBySyncId = (root.optJSONArray("lines") ?: JSONArray()).objects()
            .groupBy { it.optString("syncId").trim() }

        val seenOwed = mutableSetOf<String>()
        var skipped = 0
        val restored = mutableListOf<RestoredSession>()

        sessions.forEach { session ->
            val lines = linesBySyncId[session.syncId].orEmpty()
            val owedInSession = lines.filter { it.isOwed() }.mapTo(mutableSetOf()) { it.owedKey() }

            if (session.syncId in existingSyncIds) {
                // Still on this phone, so its owed lines already live there and an older copy in
                // an earlier session must still be dropped below.
                seenOwed += owedInSession
                skipped++
                return@forEach
            }

            // A line with no real date earned cannot be rebuilt, so it is dropped rather than
            // crashing the whole restore on the one bad row.
            val keptLines = lines.filter { line ->
                if (line.dateEarned() == null) return@filter false
                val keep = !line.isOwed() || line.owedKey() !in seenOwed
                if (line.isOwed()) seenOwed += line.owedKey()
                keep
            }

            val awards = keptLines
                .groupBy { it.awardKey() }
                .entries
                .sortedBy { it.key }
                .map { (_, group) ->
                    val first = group.first()
                    RestoredAward(
                        playerNumber = first.playerNumber(),
                        division = first.optString("division").trim(),
                        dateEarned = first.dateEarned()!!,
                        lines = group
                            .map { RestoredLine(
                                patchName = it.optString("patchName").trim(),
                                awardedAtTime = it.optBoolean("awardedAtTime", false),
                                fulfilledDate = date(it.optString("fulfilledDate")),
                                optedForRaffle = it.optBoolean("optedForRaffle", false),
                                repeatFeePaid = it.optBoolean("feePaid", true)
                            ) }
                            .sortedBy { it.patchName }
                    )
                }
                .filter { it.lines.isNotEmpty() }

            if (awards.isNotEmpty()) {
                restored += RestoredSession(
                    syncId = session.syncId,
                    name = session.name,
                    createdDate = session.createdDate,
                    awards = awards
                )
            }
        }

        return RestorePlanResult(
            sessions = restored.sortedBy { it.createdDate },
            identity = identity,
            skipped = skipped
        )
    }

    private class RestorableSession(val syncId: String, val name: String, val createdDate: LocalDate)

    private fun JSONObject.playerNumber() = optString("playerNumber").trim()

    private fun JSONObject.dateEarned(): LocalDate? = date(optString("dateEarned"))

    private fun JSONObject.awardKey() =
        "${playerNumber()}|${optString("dateEarned").trim()}|${optString("division").trim()}"

    private fun JSONObject.isOwed(): Boolean =
        !optBoolean("awardedAtTime", false) &&
            optString("fulfilledDate").isBlank() &&
            !optBoolean("optedForRaffle", false)

    private fun JSONObject.owedKey() = "${playerNumber()}|${optString("dateEarned").trim()}|" +
        optString("patchName").trim()

    private fun JSONArray.objects(): List<JSONObject> =
        (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray.strings(): List<String> =
        (0 until length()).mapNotNull { optString(it).trim().takeIf { value -> value.isNotEmpty() } }

    private fun stringList(array: JSONArray?): List<String> = array?.strings() ?: emptyList()

    private fun date(raw: String): LocalDate? = try {
        if (raw.isBlank()) null else LocalDate.parse(raw.trim())
    } catch (e: DateTimeParseException) {
        null
    }
}
