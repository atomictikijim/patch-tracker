import Foundation
import SwiftData

/// Re-inserts any missing default patch types on every launch, so the standard APA catalog
/// self-heals without ever duplicating or clobbering league-added custom patches. Mirrors the
/// Android `AppDatabase.onOpen` seeding (insert-if-absent by unique name).
enum Seeder {
    static func seedDefaultPatchTypes(_ context: ModelContext) {
        let existing = (try? context.fetch(FetchDescriptor<PatchType>())) ?? []

        // The whole step — renames and icon-key fixes in place, then the missing seeds — lives on
        // `DefaultPatchTypes.applyCatalogFixes`, so its order is unit-tested against a plain fake
        // (`SeederRenameTests`/`SeederIconFixTests`) without a ModelContainer — see NOTES.md 2026-07-18
        // and 2026-12-05. Renames run before the seed list is compared, so a store that still holds
        // `9-Ball 20-0 Shutout` comes out as `20-0` and never gains a second `20-0` row; a rename also
        // keeps the row's identity, so every award already recorded against it follows the new name.
        let fixes = DefaultPatchTypes.applyCatalogFixes(to: existing)
        for seed in fixes.missingSeeds {
            context.insert(PatchType(name: seed.name, iconKey: seed.iconKey, badgeText: seed.badgeText))
        }
        if fixes.changedAnything {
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
