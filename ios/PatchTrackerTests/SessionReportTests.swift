import XCTest
@testable import PatchTracker

/// Covers the iOS session cost summary (2026-12-03), which mirrors the Android
/// `SessionReport.kt`: per-status counting, unpriced-never-free, the cents formatting and the
/// price field's parser. `SessionReport.swift` and `PatchLineStatus.swift` are Foundation-only on
/// purpose, so this logic can also be exercised outside Xcode (see NOTES.md 2026-12-03).
final class SessionReportTests: XCTestCase {
    private func entry(_ status: PatchLineStatus, _ unitCostCents: Int?) -> SessionCostEntry {
        SessionCostEntry(status: status, unitCostCents: unitCostCents)
    }

    func testSummaryCountsEachStatusOnce() {
        let summary = summarizeSessionCost([
            entry(.awarded, 500),
            entry(.awarded, 700),
            entry(.owed, 500),
            entry(.raffle, 900)
        ])
        XCTAssertEqual(summary.issuedCount, 2)
        XCTAssertEqual(summary.issuedCostCents, 1200)
        XCTAssertEqual(summary.unpricedIssuedCount, 0)
        XCTAssertEqual(summary.owedCount, 1)
        XCTAssertEqual(summary.raffleCount, 1)
    }

    func testUnpricedIssuedIsCountedButNotCosted() {
        let summary = summarizeSessionCost([
            entry(.awarded, nil),
            entry(.awarded, 500)
        ])
        XCTAssertEqual(summary.issuedCount, 2)
        XCTAssertEqual(summary.unpricedIssuedCount, 1)
        XCTAssertEqual(summary.issuedCostCents, 500)
    }

    func testOwedAndRaffleAreNeverCostedEvenWhenPriced() {
        let summary = summarizeSessionCost([
            entry(.owed, 2500),
            entry(.raffle, 2500)
        ])
        XCTAssertEqual(summary.issuedCostCents, 0)
        XCTAssertEqual(summary.owedCount, 1)
        XCTAssertEqual(summary.raffleCount, 1)
    }

    func testEmptySessionCostsNothing() {
        XCTAssertEqual(summarizeSessionCost([]), SessionCostSummary())
    }

    func testLineStatusDerivation() {
        XCTAssertEqual(patchLineStatus(awardedAtTime: true, fulfilledDate: nil, optedForRaffle: false), .awarded)
        XCTAssertEqual(patchLineStatus(awardedAtTime: false, fulfilledDate: Date(), optedForRaffle: false), .awarded)
        XCTAssertEqual(patchLineStatus(awardedAtTime: false, fulfilledDate: nil, optedForRaffle: false), .owed)
        // A raffle opt outranks both the handed-over flag and a later fulfilment date.
        XCTAssertEqual(patchLineStatus(awardedAtTime: true, fulfilledDate: Date(), optedForRaffle: true), .raffle)
    }

    func testFormatCentsAlwaysUsesTwoDecimals() {
        XCTAssertEqual(formatCents(0), "$0.00")
        XCTAssertEqual(formatCents(5), "$0.05")
        XCTAssertEqual(formatCents(50), "$0.50")
        XCTAssertEqual(formatCents(1250), "$12.50")
        XCTAssertEqual(formatCents(-1250), "-$12.50")
    }

    func testParsePriceCentsAcceptsDollarsAndCents() {
        XCTAssertEqual(parsePriceCents("5"), 500)
        XCTAssertEqual(parsePriceCents("5.0"), 500)
        XCTAssertEqual(parsePriceCents("5.00"), 500)
        XCTAssertEqual(parsePriceCents("$5.00"), 500)
        XCTAssertEqual(parsePriceCents(" $12.5 "), 1250)
        XCTAssertEqual(parsePriceCents(".5"), 50)
        XCTAssertEqual(parsePriceCents("0"), 0)
    }

    func testParsePriceCentsRejectsTypos() {
        XCTAssertNil(parsePriceCents("5.0.0"))
        XCTAssertNil(parsePriceCents("5.000"))
        XCTAssertNil(parsePriceCents("12345678"))
        XCTAssertNil(parsePriceCents("abc"))
        XCTAssertNil(parsePriceCents("5,00"))
        XCTAssertNil(parsePriceCents("-5"))
    }

    func testBlankPriceTextIsValidButUnparsable() {
        XCTAssertTrue(isValidPriceText(""))
        XCTAssertTrue(isValidPriceText("   "))
        XCTAssertNil(parsePriceCents(""))
        XCTAssertFalse(isValidPriceText("5.0.0"))
        XCTAssertTrue(isValidPriceText("5.00"))
    }
}
