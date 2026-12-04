import Foundation

/// What the session screen's League Report section shows for this session — the iOS twin of the
/// Android `SyncGateState`, so both phones answer the same table.
enum SyncGateState: Equatable {
    /// No section at all: an open session with nothing logged and no successful upload behind it.
    case hidden
    /// The section with Sync disabled and "Nothing to sync": a finalized session whose prepared
    /// upload body is gone (it was never exported with reporting set up, or it was uploaded).
    case nothingToSync
    /// Sync is available.
    case ready
}

/// Whether the League Report section offers Sync, decided only by the session's own state.
///
/// The configuration check and the identity problems stay in the view: they disable Sync rather
/// than hide the section, because the rep has to see what to fix. "Uploaded before" is
/// `SessionSyncState`'s marker, written only after the endpoint accepted an upload — never
/// `session.syncId`, which is set before the request goes out.
enum SyncGate {
    static func of(
        finalized: Bool,
        lineCount: Int,
        uploadedBefore: Bool,
        hasPendingUpload: Bool
    ) -> SyncGateState {
        if finalized {
            return hasPendingUpload ? .ready : .nothingToSync
        }
        if lineCount > 0 || uploadedBefore { return .ready }
        return .hidden
    }
}
