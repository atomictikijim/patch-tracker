import Foundation

/// The three mutually-exclusive states a patch line can be in, derived from its raw fields by
/// `patchLineStatus`. Mirrors the Android `PatchLineStatus` enum. Kept Foundation-only (rather
/// than beside the SwiftData `PatchAwardLine`) so the session costing in `SessionReport.swift`
/// can be built and exercised without a SwiftData container — see NOTES.md 2026-12-03.
enum PatchLineStatus: Hashable {
    case awarded, owed, raffle
}

/// Pure derivation shared by the live SwiftData model, the backup wire format, the
/// display-ready resolved backup and the cost summary — mirrors the Android free function
/// `patchLineStatus`.
func patchLineStatus(awardedAtTime: Bool, fulfilledDate: Date?, optedForRaffle: Bool) -> PatchLineStatus {
    if optedForRaffle { return .raffle }
    if awardedAtTime || fulfilledDate != nil { return .awarded }
    return .owed
}
