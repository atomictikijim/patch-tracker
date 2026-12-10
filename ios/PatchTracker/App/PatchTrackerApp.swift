import SwiftUI
import SwiftData

@main
struct PatchTrackerApp: App {
    let container: ModelContainer

    init() {
        do {
            container = try ModelContainer(
                for: Player.self, PatchType.self, Team.self, TeamMember.self,
                Session.self, PatchAwardEvent.self, PatchAwardLine.self
            )
        } catch {
            fatalError("Failed to create the SwiftData ModelContainer: \(error)")
        }
        // Restore the default patch catalog on every launch (self-heals, never duplicates).
        Seeder.seedDefaultPatchTypes(container.mainContext)
        #if DEBUG
        // UI tests need a finalized session with a waiting upload before they can look at the
        // League Report section. Only Debug builds honour the flag, and only when a test passes
        // it in, so a rep's launch never grows this session.
        if ProcessInfo.processInfo.arguments.contains("--uitest-reset-league-reporting") {
            Seeder.resetLeagueReportingForUITests()
        }
        if ProcessInfo.processInfo.arguments.contains("--uitest-seed-finalized-session") {
            Seeder.seedFinalizedSessionForUITests(container.mainContext)
        }
        // The new-rep guide's pictures: made-up players, team and session, plus a blank League
        // Reporting page so no real link or token can appear in a screenshot.
        if ProcessInfo.processInfo.arguments.contains("--uitest-reset-guide-reporting") {
            Seeder.resetLeagueReportingForGuideShots()
        }
        if ProcessInfo.processInfo.arguments.contains("--uitest-seed-guide-data") {
            Seeder.seedGuideDataForUITests(container.mainContext)
        }
        #endif
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
        .modelContainer(container)
    }
}
