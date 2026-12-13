import SwiftUI
import SwiftData
import UniformTypeIdentifiers

/// The league roster — a searchable list of players. Rows push to the player detail; the toolbar
/// "+" opens the add form, the import button reads a CSV of players (name + 5-digit unique
/// number, optional phone/email) via `CsvImporter.importPlayers`, and the trash button clears the
/// whole roster at the end of a season (their patch records go with them, as a single delete does).
struct PlayerListView: View {
    @Environment(\.modelContext) private var context
    @Query(sort: \Player.name) private var players: [Player]
    @State private var showingAdd = false
    @State private var showingImporter = false
    @State private var showingClearAllConfirm = false
    @State private var importSummary: ImportSummary?

    var body: some View {
        Group {
            if players.isEmpty {
                ContentUnavailableView(
                    "No Players",
                    systemImage: "person.2",
                    description: Text("Tap + to add your roster.")
                )
            } else {
                List(players) { player in
                    NavigationLink(value: player) {
                        HStack(spacing: 12) {
                            InitialsAvatar(name: player.name)
                            Text(player.name).fontWeight(.bold)
                            Spacer()
                            Text("#\(player.playerNumber)").foregroundStyle(.secondary)
                        }
                        .accessibilityElement(children: .combine)
                    }
                }
            }
        }
        .navigationTitle("Players")
        .navigationDestination(for: Player.self) { PlayerDetailView(player: $0) }
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button { showingAdd = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("Add player")
            }
            ToolbarItem(placement: .primaryAction) {
                Button { showingImporter = true } label: { Image(systemName: "square.and.arrow.down") }
                    .accessibilityLabel("Import players from CSV")
            }
            // The end-of-season reset. Disabled rather than hidden, so the bar does not reflow.
            ToolbarItem(placement: .destructiveAction) {
                Button(role: .destructive) { showingClearAllConfirm = true } label: {
                    Image(systemName: "trash")
                }
                .accessibilityLabel("Delete all players")
                .disabled(players.isEmpty)
            }
            ToolbarItem(placement: .primaryAction) {
                HelpAction(title: "Players")
            }
            ToolbarItem(placement: .primaryAction) {
                AboutAction()
            }
        }
        .sheet(isPresented: $showingAdd) { PlayerEditView(player: nil) }
        .alert("Delete all players?", isPresented: $showingClearAllConfirm) {
            Button("Delete", role: .destructive) { clearAll() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text(players.count == 1
                 ? "This deletes the player and every patch record for that player. Patch types and sessions stay. This cannot be undone."
                 : "This deletes all \(players.count) players and every patch record for them. Teams lose those players. Patch types and sessions stay. This cannot be undone.")
        }
        .fileImporter(
            isPresented: $showingImporter,
            allowedContentTypes: [.commaSeparatedText, .plainText]
        ) { result in
            guard case .success(let url) = result else { return }
            guard url.startAccessingSecurityScopedResource() else { return }
            defer { url.stopAccessingSecurityScopedResource() }
            guard let text = try? String(contentsOf: url, encoding: .utf8) else { return }
            importSummary = CsvImporter.importPlayers(text, context: context)
        }
        .sheet(
            isPresented: Binding(get: { importSummary != nil }, set: { if !$0 { importSummary = nil } })
        ) {
            if let importSummary {
                CsvImportResultView(title: "Player Import", noun: "player", summary: importSummary)
            }
        }
    }

    /// Deletes every player. Their award events and team memberships cascade with them, exactly as a
    /// single player's delete does, and the award photos they referenced are now unreachable, so the
    /// same orphan scan the session export runs clears them.
    private func clearAll() {
        for player in players { context.delete(player) }
        try? context.save()
        let referenced = Set((try? context.fetch(FetchDescriptor<PatchAwardEvent>()))?.compactMap(\.photoPath) ?? [])
        PhotoStorage.cleanUpOrphanedAwardPhotos(referencedFileNames: referenced)
    }
}
