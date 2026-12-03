import Foundation

// Session costing. Mirrors the Android `SessionReport.kt` definitions, which follow the league
// report's own definitions (WEB_REPORTING_PLAN.md, "Report definitions"), so a total quoted off
// the iPhone and the same total on Android cannot disagree:
//
//   issued  = !optedForRaffle && (awardedAtTime || fulfilledDate != nil)
//   owed    = !optedForRaffle && !awardedAtTime && fulfilledDate == nil   (outstanding liability)
//   raffle  = optedForRaffle -> no physical patch, never costed
//
// An issued line whose patch type has no price is counted in `unpricedIssuedCount` and left out
// of the money total, never costed at zero: a missing price has to stay visible as a task.

/// What a session's lines add up to. Mirrors the Android `SessionCostSummary`.
struct SessionCostSummary: Equatable {
    var issuedCount = 0
    var issuedCostCents = 0
    var unpricedIssuedCount = 0
    var owedCount = 0
    var raffleCount = 0
}

/// One line's cost input: its status and its patch type's price (`nil` when that type has no
/// price set). Kept separate from the SwiftData models so the totals are pure, testable logic.
struct SessionCostEntry: Equatable {
    let status: PatchLineStatus
    let unitCostCents: Int?

    init(status: PatchLineStatus, unitCostCents: Int?) {
        self.status = status
        self.unitCostCents = unitCostCents
    }
}

func summarizeSessionCost(_ entries: [SessionCostEntry]) -> SessionCostSummary {
    var summary = SessionCostSummary()
    for entry in entries {
        switch entry.status {
        case .awarded:
            summary.issuedCount += 1
            if let unitCostCents = entry.unitCostCents {
                summary.issuedCostCents += unitCostCents
            } else {
                summary.unpricedIssuedCount += 1
            }
        case .owed:
            summary.owedCount += 1
        case .raffle:
            summary.raffleCount += 1
        }
    }
    return summary
}

/// "$12.50" — always two decimals, built from integer cents so no floating-point rounding ever
/// reaches a report. Mirrors the Android `formatCents`.
func formatCents(_ cents: Int) -> String {
    let sign = cents < 0 ? "-" : ""
    let absolute = abs(cents)
    let fraction = absolute % 100
    let fractionText = fraction < 10 ? "0\(fraction)" : "\(fraction)"
    return "\(sign)$\(absolute / 100).\(fractionText)"
}

/// Parses the price field ("5", "5.0", "5.00", "$5.00") into integer cents. A blank field is a
/// valid "no price set" and also returns nil, so callers must check `isValidPriceText` to tell an
/// empty field from a typo such as "5.0.0". Mirrors the Android `parsePriceCents`.
func parsePriceCents(_ text: String) -> Int? {
    var cleaned = text.trimmingCharacters(in: .whitespaces)
    if cleaned.hasPrefix("$") {
        cleaned.removeFirst()
        cleaned = cleaned.trimmingCharacters(in: .whitespaces)
    }
    if cleaned.isEmpty || cleaned == "." { return nil }
    guard cleaned.allSatisfy({ $0.isASCII && ($0.isNumber || $0 == ".") }) else { return nil }
    guard cleaned.filter({ $0 == "." }).count <= 1 else { return nil }
    let parts = cleaned.split(separator: ".", omittingEmptySubsequences: false)
    let whole = String(parts[0])
    let fraction = parts.count > 1 ? String(parts[1]) : ""
    if whole.count > 7 || fraction.count > 2 { return nil }
    let dollars: Int
    if whole.isEmpty {
        dollars = 0
    } else if let parsed = Int(whole) {
        dollars = parsed
    } else {
        return nil
    }
    let cents: Int
    switch fraction.count {
    case 0:
        cents = 0
    case 1:
        guard let parsed = Int(fraction) else { return nil }
        cents = parsed * 10
    default:
        guard let parsed = Int(fraction) else { return nil }
        cents = parsed
    }
    return dollars * 100 + cents
}

func isValidPriceText(_ text: String) -> Bool {
    text.trimmingCharacters(in: .whitespaces).isEmpty || parsePriceCents(text) != nil
}
