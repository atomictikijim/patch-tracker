import Foundation
import SwiftData

/// Re-inserts any missing default patch types on every launch, so the standard APA catalog
/// self-heals without ever duplicating or clobbering league-added custom patches. Mirrors the
/// Android `AppDatabase.onOpen` seeding (insert-if-absent by unique name).
enum Seeder {
    static func seedDefaultPatchTypes(_ context: ModelContext) {
        let existing = (try? context.fetch(FetchDescriptor<PatchType>())) ?? []

        // Built-in renames move the row in place, so the patch type keeps its identity and every award
        // already recorded against it follows the new name. A row already holding the new name is left
        // alone rather than colliding with the unique-name constraint.
        var renamed = false
        for (oldName, newName) in DefaultPatchTypes.renames {
            guard !existing.contains(where: { $0.name == newName }) else { continue }
            for type in existing where type.name == oldName {
                type.name = newName
                renamed = true
            }
        }

        // Icon-key fixes move in place for the same reason: the new key only reaches a fresh
        // install through the seed list, so without this an upgraded store keeps the old icon.
        var iconFixed = false
        for fix in DefaultPatchTypes.iconFixes {
            for type in existing where type.name == fix.name && type.iconKey == fix.from {
                type.iconKey = fix.to
                iconFixed = true
            }
        }

        let existingNames = Set(existing.map { $0.name })
        var inserted = false
        for seed in DefaultPatchTypes.seeds where !existingNames.contains(seed.name) {
            context.insert(PatchType(name: seed.name, iconKey: seed.iconKey, badgeText: seed.badgeText))
            inserted = true
        }
        if inserted || renamed || iconFixed {
            try? context.save()
        }
    }

    #if DEBUG
    /// Clears the reporter identity a previous UI-test run left behind, so each test starts from
    /// blank fields. Only Debug builds honour the flag, and only when a test passes it in. The
    /// URL and token stay out of it: they arrive as launch arguments, and those shadow anything
    /// saved while the app runs, so a seeded identity is not something a test can then change.
    static func resetLeagueReportingForUITests() {
        SyncSettings.reporterName = ""
        SyncSettings.reporterPlayerNumber = ""
        SyncSettings.reporterDivisions = []
    }

    /// One already-finalized session with a waiting upload body, so `ReporterNameUITests` can
    /// reach the League Report section without driving the file exporter. Idempotent, and only
    /// ever called when a UI test passes `--uitest-seed-finalized-session` at launch.
    static func seedFinalizedSessionForUITests(_ context: ModelContext) {
        let syncId = "uitest-finalized-session"
        // The waiting body comes first: a later run finds the session already there and returns
        // below, and the test must still find an upload waiting for it.
        // Only its existence matters to the screen; Sync is never pressed, so nothing is sent.
        PendingSync.save("{\"schema\":1}", syncId: syncId)

        let existing = (try? context.fetch(FetchDescriptor<Session>())) ?? []
        guard !existing.contains(where: { $0.syncId == syncId }) else { return }

        context.insert(
            Session(
                name: "UI Test Session",
                createdDate: DateOnly.today(),
                isFinalized: true,
                syncId: syncId
            )
        )
        try? context.save()
    }
    #endif
}
