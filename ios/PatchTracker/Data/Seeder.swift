import Foundation
import SwiftData

/// Re-inserts any missing default patch types on every launch, so the standard APA catalog
/// self-heals without ever duplicating or clobbering league-added custom patches. Mirrors the
/// Android `AppDatabase.onOpen` seeding (insert-if-absent by unique name).
enum Seeder {
    static func seedDefaultPatchTypes(_ context: ModelContext) {
        let existing = (try? context.fetch(FetchDescriptor<PatchType>())) ?? []
        let existingNames = Set(existing.map { $0.name })

        var inserted = false
        for seed in DefaultPatchTypes.seeds where !existingNames.contains(seed.name) {
            context.insert(PatchType(name: seed.name, iconKey: seed.iconKey, badgeText: seed.badgeText))
            inserted = true
        }
        if inserted {
            try? context.save()
        }
    }

    #if DEBUG
    /// One already-finalized session with a waiting upload body, so `ReporterNameUITests` can
    /// reach the League Report section without driving the file exporter. Idempotent, and only
    /// ever called when a UI test passes `--uitest-seed-finalized-session` at launch.
    static func seedFinalizedSessionForUITests(_ context: ModelContext) {
        let syncId = "uitest-finalized-session"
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
        // Only its existence matters to the screen; Sync is never pressed, so nothing is sent.
        PendingSync.save("{\"schema\":1}", syncId: syncId)
    }
    #endif
}
