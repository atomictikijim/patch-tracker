import Foundation
import SwiftData

/// Re-inserts any missing default patch types on every launch, so the standard APA catalog
/// self-heals without ever duplicating or clobbering league-added custom patches. Mirrors the
/// Android `AppDatabase.onOpen` seeding (insert-if-absent by unique name).
enum Seeder {
    /// The whole catalog step — fetch, renames and icon-key fixes in place, then the missing seeds and one
    /// save — is `DefaultPatchTypes.applyCatalogFixes(in:)`, called from here in a single line. Deliberately
    /// nothing else: with no sequence of its own, `Seeder` cannot reorder the step or compute a seed set behind
    /// the rename-before-seed ordering rule's back. See NOTES.md 2026-07-18 and 2026-12-05.
    static func seedDefaultPatchTypes(_ context: ModelContext) {
        DefaultPatchTypes.applyCatalogFixes(in: context)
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

    /// A blank League Reporting page for the new-rep guide's pictures: no link, no token and no
    /// identity, so a screenshot of that page can never carry a real key. Only Debug builds honour
    /// the flag, and only when a UI test passes it in.
    static func resetLeagueReportingForGuideShots() {
        SyncSettings.endpointURL = ""
        SyncSettings.token = ""
        SyncSettings.reporterName = ""
        SyncSettings.reporterPlayerNumber = ""
        SyncSettings.reporterDivisions = []
    }

    /// Made-up league data for the new-rep guide's pictures: three players, one team and one
    /// session with three awards, one of them still owed. Every name, number and division here is
    /// a placeholder, and this only ever lands in a simulator's store because the UI test passes
    /// `--uitest-seed-guide-data`. Idempotent on the session name, so a second run adds nothing.
    static func seedGuideDataForUITests(_ context: ModelContext) {
        let sessionName = "Fall 2026"
        let sessions = (try? context.fetch(FetchDescriptor<Session>())) ?? []
        guard !sessions.contains(where: { $0.name == sessionName }) else { return }

        var players: [String: Player] = [:]
        for (name, number) in [("Dana", "11111"), ("Sam", "22222"), ("Jamie", "33333")] {
            let player = Player(name: name, playerNumber: number)
            context.insert(player)
            players[number] = player
        }

        let team = Team(name: "Sharks", division: "012")
        context.insert(team)
        if let dana = players["11111"] {
            context.insert(TeamMember(position: 0, team: team, player: dana))
        }
        if let sam = players["22222"] {
            context.insert(TeamMember(position: 1, team: team, player: sam))
        }

        // The current session, not finalized: the guide records into a session and sends it.
        let session = Session(name: sessionName, createdDate: DateOnly.today(), isCurrent: true)
        context.insert(session)

        var typesByName: [String: PatchType] = [:]
        for type in (try? context.fetch(FetchDescriptor<PatchType>())) ?? [] {
            typesByName[type.name.lowercased()] = type
        }

        // One awarded line, one owed line the guide's "hand it over later" step can tap, and a
        // second awarded line so the list shows more than one row.
        func award(player: Player?, division: String, patch: String, awarded: Bool) {
            let event = PatchAwardEvent(
                division: division,
                dateEarned: DateOnly.today(),
                player: player,
                session: session
            )
            context.insert(event)
            guard let type = typesByName[patch.lowercased()] else { return }
            context.insert(
                PatchAwardLine(awardedAtTime: awarded, event: event, patchType: type)
            )
        }
        award(player: players["11111"], division: "012", patch: "8-Ball on the Break", awarded: true)
        award(player: players["22222"], division: "012", patch: "8-Ball Mini Slam", awarded: false)
        award(player: players["33333"], division: "", patch: "9-Ball on the Snap", awarded: true)

        try? context.save()
    }
    #endif
}
