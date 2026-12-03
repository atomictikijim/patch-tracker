package com.prolocity.patchtracker.data

// Session costing and the CSV cost report. Both follow the league report's own definitions
// (WEB_REPORTING_PLAN.md, "Report definitions") so a number quoted off the phone and a number on
// the owner's spreadsheet cannot disagree:
//
//   issued  = !optedForRaffle && (awardedAtTime || fulfilledDate != null)
//   owed    = !optedForRaffle && !awardedAtTime && fulfilledDate == null   (outstanding liability)
//   raffle  = optedForRaffle -> no physical patch, never costed
//
// An issued line whose patch type has no price is counted in `unpricedIssuedCount` and left out of
// the money total, never costed at zero: a missing price has to stay visible as a task.
data class SessionCostSummary(
    val issuedCount: Int = 0,
    val issuedCostCents: Int = 0,
    val unpricedIssuedCount: Int = 0,
    val owedCount: Int = 0,
    val raffleCount: Int = 0
)

fun summarizeSessionCost(lines: List<PatchAwardLineDetails>): SessionCostSummary =
    summarize(lines.map { it.status to it.patchUnitCostCents })

// Used when a reopened backup's totals are needed: it holds prices but no summary of its own.
fun summarizeBackupCost(awards: List<SessionBackupAward>): SessionCostSummary =
    summarize(awards.flatMap { award -> award.patches.map { it.status to it.unitCostCents } })

private fun summarize(entries: List<Pair<PatchLineStatus, Int?>>): SessionCostSummary {
    var issued = 0
    var cost = 0
    var unpriced = 0
    var owed = 0
    var raffle = 0
    entries.forEach { (status, unitCostCents) ->
        when (status) {
            PatchLineStatus.AWARDED -> {
                issued++
                if (unitCostCents == null) unpriced++ else cost += unitCostCents
            }
            PatchLineStatus.OWED -> owed++
            PatchLineStatus.RAFFLE -> raffle++
        }
    }
    return SessionCostSummary(issued, cost, unpriced, owed, raffle)
}

// "$12.50" — always two decimals, built from integer cents so no floating-point rounding ever
// reaches a report.
fun formatCents(cents: Int): String {
    val sign = if (cents < 0) "-" else ""
    val abs = if (cents < 0) -cents else cents
    return sign + "$" + (abs / 100) + "." + (abs % 100).toString().padStart(2, '0')
}

// Parses the price field ("5", "5.0", "5.00", "$5.00") into integer cents. A blank field is a
// valid "no price set" and also returns null, so callers must check [isValidPriceText] to tell an
// empty field from a typo such as "5.0.0".
fun parsePriceCents(text: String): Int? {
    val cleaned = text.trim().removePrefix("$").trim()
    if (cleaned.isEmpty() || cleaned == ".") return null
    if (!cleaned.all { it.isDigit() || it == '.' }) return null
    if (cleaned.count { it == '.' } > 1) return null
    val whole = cleaned.substringBefore('.')
    val fraction = cleaned.substringAfter('.', "")
    if (whole.length > 7 || fraction.length > 2) return null
    val dollars = if (whole.isEmpty()) 0 else whole.toIntOrNull() ?: return null
    val cents = when (fraction.length) {
        0 -> 0
        1 -> fraction.toInt() * 10
        else -> fraction.toInt()
    }
    return dollars * 100 + cents
}

fun isValidPriceText(text: String): Boolean = text.isBlank() || parsePriceCents(text) != null

// One row per patch line, in the backup's award order, with the columns an accountant pivots on:
// who, which division, which patch, what state it is in, and what it cost. Only an issued line
// carries a line cost — an owed patch has not been handed over and a raffle line means no patch was
// given at all, so neither is spend. CRLF + RFC 4180 quoting so the file opens in Excel, Numbers
// and Sheets without an import step.
fun buildSessionCsv(data: SessionBackupData): String {
    val rows = mutableListOf(
        listOf(
            "Session", "Created", "Exported", "Date earned", "Division", "Player", "Player number",
            "Patch", "Status", "Fulfilled", "Raffle", "Unit cost", "Line cost"
        )
    )
    data.awards.forEach { award ->
        award.patches.forEach { patch ->
            val status = when (patch.status) {
                PatchLineStatus.AWARDED -> "Issued"
                PatchLineStatus.OWED -> "Owed"
                PatchLineStatus.RAFFLE -> "Raffle"
            }
            val unitCost = patch.unitCostCents?.let { formatCents(it) } ?: ""
            rows.add(
                listOf(
                    data.sessionName,
                    data.createdDate.toString(),
                    data.exportedAt.toString(),
                    award.dateEarned.toString(),
                    award.division,
                    award.playerName,
                    award.playerNumber,
                    patch.name,
                    status,
                    patch.fulfilledDate?.toString() ?: "",
                    if (patch.optedForRaffle) "yes" else "no",
                    unitCost,
                    if (patch.status == PatchLineStatus.AWARDED) unitCost else ""
                )
            )
        }
    }
    return rows.joinToString("\r\n") { row -> row.joinToString(",") { csvCell(it) } } + "\r\n"
}

private fun csvCell(value: String): String =
    if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
        "\"" + value.replace("\"", "\"\"") + "\""
    } else {
        value
    }
