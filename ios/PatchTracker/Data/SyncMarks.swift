import Foundation
import SwiftData

/// Deleting an event in an open session must unmark that session's **remaining** lines: the event's
/// own lines cascade away with it, and without this a fully-synced session would read "Nothing to
/// sync" while the sheet keeps the rows the rep deleted. The single owner of that rule, called by
/// both delete paths (`PatchListView` and `PatchEditView`).
enum SyncMarks {
    static func eventsToUnmark(except event: PatchAwardEvent) -> [PatchAwardEvent] {
        (event.session?.events ?? []).filter { $0.persistentModelID != event.persistentModelID }
    }

    /// Clears the marks and saves, so the next Sync rewrites the session and the deleted rows go.
    static func markSessionUnsynced(except event: PatchAwardEvent, in context: ModelContext) {
        for other in eventsToUnmark(except: event) {
            for line in other.lines {
                line.syncedAt = nil
            }
        }
        try? context.save()
    }
}
