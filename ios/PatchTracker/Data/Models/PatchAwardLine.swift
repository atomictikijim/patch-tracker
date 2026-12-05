import Foundation
import SwiftData

/// A single patch on an award entry, tracked independently. `awardedAtTime` is true if the
/// patch was physically handed over when earned; `fulfilledDate` is set once an initially-owed
/// patch is later handed over; `optedForRaffle` is true if the player entered the Mini Mania raffle
/// for this patch. The raffle is an add-on: it can stand in place of the patch (nothing handed over)
/// or ride along with a patch that was handed over. `status`/`isOutstanding` derive the
/// Awarded/Owed/Raffle badge from these three fields.
@Model
final class PatchAwardLine {
    var awardedAtTime: Bool
    var fulfilledDate: Date?
    var optedForRaffle: Bool = false
    /// The last successful before-finalize upload that sent this line. Nil until then, and cleared by
    /// any edit to the line (or to its event's division or date earned) — see `SyncGate`. Added to an
    /// existing store by SwiftData's lightweight migration.
    var syncedAt: Date?
    /// True when the rep recorded that the player paid the $1 a repeat patch costs. Meaningless on a
    /// first award of a patch type in a session and division: that one is free.
    var repeatFeePaid: Bool = false

    var event: PatchAwardEvent?
    var patchType: PatchType?

    init(
        awardedAtTime: Bool,
        fulfilledDate: Date? = nil,
        optedForRaffle: Bool = false,
        syncedAt: Date? = nil,
        repeatFeePaid: Bool = false,
        event: PatchAwardEvent?,
        patchType: PatchType?
    ) {
        self.awardedAtTime = awardedAtTime
        self.fulfilledDate = fulfilledDate
        self.optedForRaffle = optedForRaffle
        self.syncedAt = syncedAt
        self.repeatFeePaid = repeatFeePaid
        self.event = event
        self.patchType = patchType
    }

    var status: PatchLineStatus {
        patchLineStatus(awardedAtTime: awardedAtTime, fulfilledDate: fulfilledDate, optedForRaffle: optedForRaffle)
    }

    /// Owed and not yet handed over. Mirrors the Android `PatchAwardLine.isOutstanding`. A
    /// raffle-opted line is never outstanding — there's no patch handover pending.
    var isOutstanding: Bool { status == .owed }
}
