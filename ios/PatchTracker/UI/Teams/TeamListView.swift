import SwiftUI
import SwiftData
import UniformTypeIdentifiers

/// Teams and rosters, filterable by division. Rows push to the team detail; the toolbar "+" opens
/// the add form, and the import button reads a CSV of teams (name, 3-digit division, up to 8
/// player-number columns) via `CsvImporter.importTeams`.
struct TeamListView: View {
    @Environment(\.modelContext) private var context
    @Query(sort: \Team.name) private var teams: [Team]
    @State private var divisionFilter: String?
    @State private var showingAdd = false
    @State private var showingImporter = false
    @State private var importSummary: ImportSummary?
    // Set only when the file changes the roster of a team already in the app. Nothing is written
    // until the alert's Replace button is tapped.
    @State private var pendingPreview: TeamImportPreview?

    private var divisionOptions: [FilterOption<String>] {
        var divs = teams.map { $0.division }
        if let divisionFilter { divs.append(divisionFilter) }
        return Array(Set(divs)).sorted().map {
            FilterOption(value: $0, text: $0.isEmpty ? "No division" : "Division \($0)")
        }
    }

    private var visibleTeams: [Team] {
        teams.filter { divisionFilter == nil || $0.division == divisionFilter }
    }

    var body: some View {
        Group {
            if teams.isEmpty {
                ContentUnavailableView(
                    "No Teams",
                    systemImage: "person.3",
                    description: Text("Tap + to add one.")
                )
            } else {
                VStack(spacing: 0) {
                    FilterMenu(
                        title: "Division",
                        allLabel: "All Divisions",
                        options: divisionOptions,
                        selection: $divisionFilter
                    )
                    .padding(.horizontal, 16).padding(.vertical, 8)

                    if visibleTeams.isEmpty {
                        ContentUnavailableView(
                            "No teams in this division",
                            systemImage: "person.3"
                        )
                    } else {
                        List(visibleTeams) { team in
                            NavigationLink(value: team) {
                                HStack(spacing: 12) {
                                    InitialsAvatar(name: team.name)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(team.name).fontWeight(.bold)
                                        Text("Division \(team.division) · \(team.members.count)/\(MAX_TEAM_PLAYERS) players")
                                            .font(.subheadline).foregroundStyle(.secondary)
                                    }
                                }
                                .accessibilityElement(children: .combine)
                            }
                        }
                    }
                }
            }
        }
        .navigationTitle("Teams")
        .navigationDestination(for: Team.self) { TeamDetailView(team: $0) }
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button { showingAdd = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("Add team")
            }
            ToolbarItem(placement: .primaryAction) {
                Button { showingImporter = true } label: { Image(systemName: "square.and.arrow.down") }
                    .accessibilityLabel("Import teams from CSV")
            }
            ToolbarItem(placement: .primaryAction) {
                HelpAction(title: "Teams")
            }
            ToolbarItem(placement: .primaryAction) {
                AboutAction()
            }
        }
        .sheet(isPresented: $showingAdd) { TeamEditView(team: nil) }
        .fileImporter(
            isPresented: $showingImporter,
            allowedContentTypes: [.commaSeparatedText, .plainText]
        ) { result in
            guard case .success(let url) = result else { return }
            guard url.startAccessingSecurityScopedResource() else { return }
            defer { url.stopAccessingSecurityScopedResource() }
            guard let text = try? String(contentsOf: url, encoding: .utf8) else { return }
            let store = SwiftDataCsvImportStore(context: context)
            let preview = CsvImporter.previewTeams(text, store: store)
            if preview.changes.isEmpty {
                importSummary = CsvImporter.applyTeams(preview, store: store)
            } else {
                pendingPreview = preview
            }
        }
        .alert(
            "Replace Team Rosters?",
            isPresented: Binding(get: { pendingPreview != nil }, set: { if !$0 { pendingPreview = nil } }),
            presenting: pendingPreview
        ) { preview in
            Button("Cancel", role: .cancel) { pendingPreview = nil }
            Button("Replace", role: .destructive) {
                pendingPreview = nil
                importSummary = CsvImporter.applyTeams(
                    preview,
                    store: SwiftDataCsvImportStore(context: context)
                )
            }
        } message: { preview in
            Text(replaceRosterMessage(preview))
        }
        .sheet(
            isPresented: Binding(get: { importSummary != nil }, set: { if !$0 { importSummary = nil } })
        ) {
            if let importSummary {
                CsvImportResultView(title: "Team Import", noun: "team", summary: importSummary)
            }
        }
    }
}

/// Text for the "replace rosters" alert: one line per existing team whose roster differs, then what
/// the buttons do. Long lists are cut off because an alert body does not scroll.
private func replaceRosterMessage(_ preview: TeamImportPreview) -> String {
    let count = preview.changes.count
    let head = count == 1
        ? "1 team in this file is already in the app with a different roster:"
        : "\(count) teams in this file are already in the app with a different roster:"
    let shown = preview.changes.prefix(12).map {
        "• Division \($0.division) · \($0.name): \($0.currentCount) → \($0.memberNumbers.count) players"
    }
    var lines = [head] + shown
    if count > shown.count { lines.append("…and \(count - shown.count) more.") }
    lines.append("")
    lines.append("Replace overwrites each roster above with the file's list.")
    if !preview.newTeams.isEmpty {
        lines.append("\(preview.newTeams.count) new \(preview.newTeams.count == 1 ? "team" : "teams") will also be added.")
    }
    lines.append("Cancel changes nothing.")
    return lines.joined(separator: "\n")
}
