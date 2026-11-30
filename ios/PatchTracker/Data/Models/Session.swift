import Foundation
import SwiftData

/// A round of league play. The app always has exactly one `isCurrent` session, and new patch
/// awards default to it. `isFinalized` is set once the session has been exported to a backup —
/// a finalized session's awards are locked, and only a finalized, non-current session can be
/// deleted.
@Model
final class Session {
    var name: String
    var createdDate: Date
    var isCurrent: Bool
    var isFinalized: Bool

    /// The reporting endpoint's idempotency key for this session: generated once, on first
    /// export, and kept so a retried upload replaces this device's rows on the sheet instead of
    /// appending a second copy. Nil until the session is first exported with reporting in mind.
    /// Optional rather than "" so SwiftData's lightweight migration can add the column to an
    /// existing store; the same reasoning as the Android `MIGRATION_13_14` nullable column.
    var syncId: String?

    @Relationship(deleteRule: .cascade, inverse: \PatchAwardEvent.session)
    var events: [PatchAwardEvent] = []

    init(
        name: String,
        createdDate: Date,
        isCurrent: Bool = false,
        isFinalized: Bool = false,
        syncId: String? = nil
    ) {
        self.name = name
        self.createdDate = createdDate
        self.isCurrent = isCurrent
        self.isFinalized = isFinalized
        self.syncId = syncId
    }
}
