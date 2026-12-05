import SwiftUI
import SwiftData
import UIKit

private enum StatusFilter: String, CaseIterable, Identifiable {
    case all = "All", awarded = "Awarded", owed = "Owed", raffle = "Raffle"
    var id: String { rawValue }
}

/// One award entry (event) plus the subset of its lines that pass the status filter.
private struct DisplayGroup: Identifiable {
    let event: PatchAwardEvent
    let lines: [PatchAwardLine]
    var id: PersistentIdentifier { event.persistentModelID }
}

private enum PatchEditTarget: Identifiable {
    case new
    case existing(PatchAwardEvent)
    var id: String {
        switch self {
        case .new: return "new"
        case .existing(let e): return String(describing: e.persistentModelID)
        }
    }
}

private struct ShareSheetTarget: Identifiable {
    let id = UUID()
    let items: [Any]
}

/// The main Patches screen: the award list grouped one row per event, with interdependent
/// Session/Division/Date/Player filters, Awarded/Owed status filtering, the gold "Repeat" flag,
/// per-line Mark Fulfilled, swipe-to-delete, and a selection-mode share (long-press or the
/// checklist button) that copies a summary to the clipboard and shares it — with any award
/// photos attached — through the system share sheet.
struct PatchListView: View {
    @Environment(\.modelContext) private var context
    @Query(sort: [SortDescriptor(\PatchAwardEvent.dateEarned, order: .reverse)])
    private var events: [PatchAwardEvent]
    @Query private var sessions: [Session]
    @Query private var teams: [Team]

    @State private var status: StatusFilter = .all
    @State private var sessionFilter: PersistentIdentifier?
    @State private var sessionTouched = false
    @State private var divisionFilter: String?
    @State private var playerFilter: PersistentIdentifier?
    @State private var dateFilter: Date?
    @State private var editTarget: PatchEditTarget?
    @State private var pendingDelete: PatchAwardEvent?
    @State private var isSelecting = false
    @State private var selectedEventIDs: Set<PersistentIdentifier> = []
    @State private var shareTarget: ShareSheetTarget?
    @State private var showCopiedToast = false
    @State private var pendingShareEvents: [PatchAwardEvent]?
    @State private var pendingShareText = ""
    @State private var feeMessage: String?

    var body: some View {
        VStack(spacing: 0) {
            if !events.isEmpty { filterBar }
            content
        }
        .navigationTitle("Patch Tracker")
        .toolbar {
            if isSelecting {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { exitSelection() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button { prepareShare() } label: { Image(systemName: "square.and.arrow.up") }
                        .disabled(selectedEventIDs.isEmpty)
                        .accessibilityLabel("Share selected awards")
                }
            } else {
                ToolbarItem(placement: .primaryAction) {
                    Button { editTarget = .new } label: { Image(systemName: "plus") }
                        .accessibilityLabel("Add patch award")
                }
                ToolbarItem(placement: .primaryAction) {
                    Button { isSelecting = true } label: { Image(systemName: "checklist") }
                        .disabled(events.isEmpty)
                        .accessibilityLabel("Select awards to share")
                }
                ToolbarItem(placement: .primaryAction) {
                    HelpAction(title: "Patches")
                }
                ToolbarItem(placement: .primaryAction) {
                    AboutAction()
                }
            }
        }
        .sheet(item: $editTarget) { target in
            switch target {
            case .new: PatchEditView(event: nil)
            case .existing(let event): PatchEditView(event: event)
            }
        }
        .sheet(item: $shareTarget) { target in ShareSheet(items: target.items) }
        .sheet(isPresented: Binding(
            get: { pendingShareEvents != nil },
            set: { if !$0 { pendingShareEvents = nil } }
        )) {
            ShareSummaryEditView(text: $pendingShareText) {
                if let events = pendingShareEvents {
                    performShare(events, text: pendingShareText)
                }
                pendingShareEvents = nil
            }
        }
        .alert(
            "Delete patch award?",
            isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
            presenting: pendingDelete
        ) { event in
            Button("Delete", role: .destructive) { delete(event) }
            Button("Cancel", role: .cancel) { pendingDelete = nil }
        } message: { event in
            Text("This removes every patch in this award entry for \(event.player?.name ?? "this player").")
        }
        .alert(
            "Patch fee",
            isPresented: Binding(get: { feeMessage != nil }, set: { if !$0 { feeMessage = nil } })
        ) {
            Button("OK", role: .cancel) { feeMessage = nil }
        } message: {
            Text(feeMessage ?? "")
        }
        .onAppear { if !sessionTouched { sessionFilter = currentSessionID } }
        .onChange(of: currentSessionID) { _, new in if !sessionTouched { sessionFilter = new } }
        .onChange(of: sessionFilter) { _, _ in
            // Division/Player/Date options are session-scoped, so clear them when the session changes.
            divisionFilter = nil; playerFilter = nil; dateFilter = nil
        }
        .overlay(alignment: .bottom) {
            if showCopiedToast {
                Text("Summary copied — paste it as your caption.")
                    .font(.footnote)
                    .padding(.horizontal, 12).padding(.vertical, 8)
                    .background(.thinMaterial, in: Capsule())
                    .padding(.bottom, 24)
                    .transition(.opacity)
            }
        }
    }

    // MARK: - Sections

    private var filterBar: some View {
        VStack(spacing: 8) {
            FilterMenu(
                title: "Session", allLabel: "All Sessions",
                options: sessionOptions, selection: $sessionFilter
            )
            HStack(spacing: 8) {
                FilterMenu(title: "Division", options: divisionOptions, selection: $divisionFilter)
                FilterMenu(title: "Date Earned", options: dateOptions, selection: $dateFilter)
            }
            FilterMenu(title: "Player", options: playerOptions, selection: $playerFilter)
            Picker("Status", selection: $status) {
                ForEach(StatusFilter.allCases) { Text($0.rawValue).tag($0) }
            }
            .pickerStyle(.segmented)
        }
        .padding(.horizontal, 16).padding(.vertical, 8)
    }

    @ViewBuilder
    private var content: some View {
        if events.isEmpty {
            ContentUnavailableView(
                "No Patches",
                systemImage: "star",
                description: Text("No patches logged yet. Tap + to add one.")
            )
        } else if displayGroups.isEmpty {
            ContentUnavailableView(
                "No Matches",
                systemImage: "line.3.horizontal.decrease.circle",
                description: Text("No patches match this filter.")
            )
        } else {
            List(displayGroups) { group in
                eventRow(group)
                    .contentShape(Rectangle())
                    .onTapGesture {
                        if isSelecting {
                            toggleSelection(group.event)
                        } else {
                            editTarget = .existing(group.event)
                        }
                    }
                    .onLongPressGesture {
                        if !isSelecting {
                            isSelecting = true
                            selectedEventIDs = [group.event.persistentModelID]
                        }
                    }
                    .swipeActions(edge: .trailing) {
                        if !isSelecting && !(group.event.session?.isFinalized ?? false) {
                            Button(role: .destructive) { pendingDelete = group.event } label: {
                                Label("Delete", systemImage: "trash")
                            }
                        }
                    }
            }
            .listStyle(.plain)
        }
    }

    private func eventRow(_ group: DisplayGroup) -> some View {
        let event = group.event
        let finalized = event.session?.isFinalized ?? false
        return HStack(alignment: .top, spacing: 12) {
            if isSelecting {
                let selected = selectedEventIDs.contains(event.persistentModelID)
                Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(selected ? Color.accentColor : .secondary)
                    .padding(.top, 4)
            }
            DateBadge(date: event.dateEarned)
            VStack(alignment: .leading, spacing: 4) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("\(event.player?.name ?? "—") · #\(event.player?.playerNumber ?? "—") · \(divisionText(event.division))")
                        .font(.headline)
                    Text("Session: \(event.session?.name ?? "—")")
                        .font(.caption).foregroundStyle(.secondary)
                }
                // One VoiceOver stop for the player/division/session header, rather than three.
                .accessibilityElement(children: .combine)

                ForEach(group.lines) { line in
                    HStack(spacing: 8) {
                        PatchIcon(
                            name: line.patchType?.name ?? "",
                            iconKey: line.patchType?.iconKey,
                            badgeText: line.patchType?.badgeText,
                            imagePath: line.patchType?.imagePath,
                            size: 24
                        )
                        Text(line.patchType?.name ?? "")
                            .frame(maxWidth: .infinity, alignment: .leading)
                        let isRepeat = repeatLineIDs.contains(line.persistentModelID)
                        if isRepeat { RepeatBadge() }
                        if RepeatRules.showsPaidMark(isRepeat: isRepeat, repeatFeePaid: line.repeatFeePaid, raffleInsteadOfPatch: line.status == .raffle) {
                            PaidBadge()
                        }
                        StatusBadge(status: line.status)
                        // A line that entered the raffle and took its patch too: the status pill says
                        // Awarded, so the raffle entry gets a pill of its own.
                        if line.optedForRaffle && line.status != .raffle {
                            RaffleBadge()
                        }
                        if !finalized {
                            // Any unpaid repeat offers Collect, not only an outstanding one: an
                            // awarded repeat whose $1 is uncollected must be settlable from the list
                            // too.
                            if RepeatRules.shouldOfferCollect(isRepeat: isRepeat, repeatFeePaid: line.repeatFeePaid, raffleInsteadOfPatch: line.status == .raffle) {
                                Button("Collect $1") { collectRepeatFee(line) }
                                    .buttonStyle(.borderless)
                                    .font(.caption)
                            }
                            if line.isOutstanding {
                                Button("Mark Fulfilled") { markFulfilled(line) }
                                    .buttonStyle(.borderless)
                                    .font(.caption)
                            }
                        }
                    }
                    .padding(.top, 4)
                }
            }
            if let image = PhotoStorage.image(for: event.photoPath) {
                Image(uiImage: image)
                    .resizable().scaledToFill()
                    .frame(width: 48, height: 48)
                    .clipShape(RoundedRectangle(cornerRadius: 8))
                    .accessibilityHidden(true)
            }
        }
        .padding(.vertical, 4)
    }

    // MARK: - Derived data

    private var currentSessionID: PersistentIdentifier? {
        sessions.first { $0.isCurrent }?.persistentModelID
    }

    /// Events sorted for display: date (newest first), then division, then player name.
    private var sortedEvents: [PatchAwardEvent] {
        events.sorted { a, b in
            if a.dateEarned != b.dateEarned { return a.dateEarned > b.dateEarned }
            if a.division != b.division { return a.division < b.division }
            return (a.player?.name ?? "") < (b.player?.name ?? "")
        }
    }

    // The rule itself lives in RepeatRules so the award form can never disagree with the list about
    // which card is a repeat (and owes the $1).
    private var repeatLineIDs: Set<PersistentIdentifier> {
        RepeatRules.repeatLineIDs(in: events.flatMap { $0.lines })
    }

    private var displayGroups: [DisplayGroup] {
        sortedEvents.compactMap { event in
            guard matchesSession(event), matchesDivision(event),
                  matchesPlayer(event), matchesDate(event) else { return nil }
            let lines: [PatchAwardLine]
            switch status {
            case .all: lines = event.lines
            case .awarded: lines = event.lines.filter { $0.status == .awarded }
            case .owed: lines = event.lines.filter { $0.status == .owed }
            // The raffle filter is about the raffle, not the status: it finds every line that entered
            // the Mini Mania raffle, including the ones that took their patch as well.
            case .raffle: lines = event.lines.filter { $0.optedForRaffle }
            }
            guard !lines.isEmpty else { return nil }
            let sorted = lines.sorted { ($0.patchType?.name ?? "") < ($1.patchType?.name ?? "") }
            return DisplayGroup(event: event, lines: sorted)
        }
    }

    // Faceted options: each dropdown offers only values still present under the OTHER active
    // filters, plus its own current selection unioned back in so it stays clearable.
    private var sessionOptions: [FilterOption<PersistentIdentifier>] {
        sessions.sorted { $0.createdDate > $1.createdDate }
            .map { FilterOption(value: $0.persistentModelID, text: $0.name) }
    }

    private var divisionOptions: [FilterOption<String>] {
        var divs = sortedEvents
            .filter { matchesSession($0) && matchesPlayer($0) && matchesDate($0) && matchesStatus($0) }
            .map { $0.division }
        if let divisionFilter { divs.append(divisionFilter) }
        return Array(Set(divs)).sorted()
            .map { FilterOption(value: $0, text: $0.isEmpty ? "No division" : $0) }
    }

    private var playerOptions: [FilterOption<PersistentIdentifier>] {
        var byId: [PersistentIdentifier: Player] = [:]
        for e in sortedEvents
        where matchesSession(e) && matchesDivision(e) && matchesDate(e) && matchesStatus(e) {
            if let p = e.player { byId[p.persistentModelID] = p }
        }
        if let playerFilter, byId[playerFilter] == nil,
           let p = sortedEvents.compactMap({ $0.player }).first(where: { $0.persistentModelID == playerFilter }) {
            byId[playerFilter] = p
        }
        return byId.values
            .sorted { $0.name < $1.name }
            .map { FilterOption(value: $0.persistentModelID, text: "\($0.name) (#\($0.playerNumber))") }
    }

    private var dateOptions: [FilterOption<Date>] {
        var dates = sortedEvents
            .filter { matchesSession($0) && matchesDivision($0) && matchesPlayer($0) && matchesStatus($0) }
            .map { $0.dateEarned }
        if let dateFilter { dates.append(dateFilter) }
        return Array(Set(dates)).sorted(by: >)
            .map { FilterOption(value: $0, text: $0.leagueFormatted()) }
    }

    // MARK: - Filter predicates

    private func matchesStatus(_ e: PatchAwardEvent) -> Bool {
        switch status {
        case .all: return true
        case .awarded: return e.lines.contains { $0.status == .awarded }
        case .owed: return e.lines.contains { $0.status == .owed }
        case .raffle: return e.lines.contains { $0.optedForRaffle }
        }
    }
    private func matchesSession(_ e: PatchAwardEvent) -> Bool {
        sessionFilter == nil || e.session?.persistentModelID == sessionFilter
    }
    private func matchesDivision(_ e: PatchAwardEvent) -> Bool {
        divisionFilter == nil || e.division == divisionFilter
    }
    private func matchesPlayer(_ e: PatchAwardEvent) -> Bool {
        playerFilter == nil || e.player?.persistentModelID == playerFilter
    }
    private func matchesDate(_ e: PatchAwardEvent) -> Bool {
        dateFilter == nil || e.dateEarned == dateFilter
    }

    private func divisionText(_ division: String) -> String {
        division.isEmpty ? "No division" : "Div \(division)"
    }

    // MARK: - Actions

    private func markFulfilled(_ line: PatchAwardLine) {
        let isRepeat = repeatLineIDs.contains(line.persistentModelID)
        guard RepeatRules.mayMarkAwarded(isRepeat: isRepeat, repeatFeePaid: line.repeatFeePaid) else {
            feeMessage = RepeatRules.feeRequired
            return
        }
        line.fulfilledDate = DateOnly.today()
        // An edit clears the line's synced mark, so the next Sync sends the session again
        // instead of reporting that nothing changed.
        line.syncedAt = nil
        try? context.save()
    }

    private func collectRepeatFee(_ line: PatchAwardLine) {
        line.repeatFeePaid = true
        // Collecting the $1 is an edit too, so the session must be sent again.
        line.syncedAt = nil
        try? context.save()
    }

    private func delete(_ event: PatchAwardEvent) {
        // The session's remaining lines must be sent again, so the deleted rows leave the sheet.
        SyncMarks.markSessionUnsynced(except: event, in: context)
        context.delete(event)
        try? context.save()
        pendingDelete = nil
    }

    private func toggleSelection(_ event: PatchAwardEvent) {
        let id = event.persistentModelID
        if selectedEventIDs.contains(id) {
            selectedEventIDs.remove(id)
        } else {
            selectedEventIDs.insert(id)
        }
    }

    private func exitSelection() {
        isSelecting = false
        selectedEventIDs = []
    }

    /// The team the player is on for this award's division (one team per player per division) —
    /// nil if the award has no division or the player isn't rostered on any team in it.
    private func teamName(for player: Player?, division: String) -> String? {
        guard let player else { return nil }
        return teams.first { team in
            team.division == division && team.members.contains { $0.player?.persistentModelID == player.persistentModelID }
        }?.name
    }

    /// One line per selected event, using ALL of its lines regardless of the active status
    /// filter chip (mirrors the Android share, which shares the full award even if the visible
    /// list is currently narrowed to Owed/Awarded only).
    private func buildShareSummary(_ selectedEvents: [PatchAwardEvent]) -> String {
        let lines = selectedEvents.map { event -> String in
            // Grouped by name (preserving first-seen order) rather than deduped away, so a patch
            // awarded more than once in this same entry still shows up - collapsed onto one part
            // with a "×N" suffix instead of one part per identical patch. When there's more than
            // one line, "repeat" gets a count of its own - how many of those N lines are
            // themselves a repeat (i.e. not the player's first-ever award of this patch this
            // session) - since a duplicate-within-one-award and a genuine repeat are different
            // facts that can both be true at once: e.g. 3 of the same patch in one award, where
            // the first is this player's first award of it this session, reads "×3 (repeat ×2)".
            // A lone (non-duplicated) line just gets a plain "repeat" tag as before, matching the
            // in-list Repeat badge. "raffle" is unqualified either way - it flags the patch, not a
            // per-line count.
            var order: [String] = []
            var byName: [String: [PatchAwardLine]] = [:]
            for line in event.lines {
                guard let name = line.patchType?.name else { continue }
                if byName[name] == nil { order.append(name) }
                byName[name, default: []].append(line)
            }
            let patchParts: [String] = order.map { name in
                let linesForName = byName[name] ?? []
                let count = linesForName.count
                let repeatCount = linesForName.filter { repeatLineIDs.contains($0.persistentModelID) }.count
                // Any line that entered the raffle, whether it took the patch as well or instead of
                // it, flags the patch — the raffle is an add-on now, not a status.
                let isRaffle = linesForName.contains { $0.optedForRaffle }
                var tags: [String] = []
                if repeatCount > 0 { tags.append(count > 1 ? "repeat ×\(repeatCount)" : "repeat") }
                if isRaffle { tags.append("raffle") }
                let tagSuffix = tags.isEmpty ? "" : " (\(tags.joined(separator: ", ")))"
                let countSuffix = count > 1 ? " ×\(count)" : ""
                return "\(name)\(countSuffix)\(tagSuffix)"
            }
            let patches = patchParts.joined(separator: ", ")
            let team = teamName(for: event.player, division: event.division)
            let who: String
            if let team, !team.isEmpty {
                who = "\(event.player?.name ?? "—") (\(team))"
            } else {
                who = event.player?.name ?? "—"
            }
            return "\(who) — \(patches)"
        }
        return "Patch awards! 🎉\n\n" + lines.joined(separator: "\n")
    }

    /// Builds the auto-generated summary for the current selection and opens the editable
    /// preview sheet — the user can add to or edit the text before it's actually shared.
    private func prepareShare() {
        let selected = sortedEvents.filter { selectedEventIDs.contains($0.persistentModelID) }
        guard !selected.isEmpty else { return }

        pendingShareText = buildShareSummary(selected)
        pendingShareEvents = selected
        exitSelection()
    }

    /// Resolves a stored award photo to a URL suitable for `UIActivityViewController` — the file
    /// itself when it's already orientation-correct on disk (everything saved after
    /// `PhotoStorage.save` started baking orientation in), or a repaired temp-file copy for a
    /// photo captured before that fix (otherwise a share destination that reads raw pixels
    /// without applying `.imageOrientation` — Facebook's share extension, in particular — shows
    /// it in its sensor-native orientation regardless of how it was actually taken; see
    /// `PhotoStorage.swift`). Returns a file URL rather than a decoded `UIImage` so the share
    /// destination — an out-of-process extension — reads the image itself instead of receiving
    /// an already-decoded bitmap over the extension boundary, which is unnecessary memory
    /// pressure on a process with a much lower memory ceiling than the host app.
    private func shareableImageURL(for fileName: String) -> URL? {
        guard let fileURL = PhotoStorage.url(for: fileName),
              let image = UIImage(contentsOfFile: fileURL.path) else { return nil }
        guard image.imageOrientation != .up else { return fileURL }
        guard let data = image.normalizedOrientation().jpegData(compressionQuality: 0.9) else { return nil }
        let tempURL = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).jpg")
        do {
            try data.write(to: tempURL)
            return tempURL
        } catch {
            return nil
        }
    }

    /// Copies the (possibly edited) summary to the clipboard (some share targets drop pre-filled
    /// text on image shares) and opens the system share sheet with the text and any of the
    /// selected events' photos attached. The text is handed over via `ShareTextItemSource` rather
    /// than as a plain `String` so it can be withheld specifically from Facebook — see that
    /// type's doc comment for why (a crash in Facebook's own share extension, reported as
    /// happening the instant the Facebook icon is tapped).
    private func performShare(_ events: [PatchAwardEvent], text: String) {
        UIPasteboard.general.string = text

        var seenPhotoPaths = Set<String>()
        let imageURLs: [URL] = events.compactMap { $0.photoPath }
            .filter { !$0.isEmpty && seenPhotoPaths.insert($0).inserted }
            .compactMap { shareableImageURL(for: $0) }

        var items: [Any] = [ShareTextItemSource(text: text)]
        items.append(contentsOf: imageURLs)
        shareTarget = ShareSheetTarget(items: items)

        showCopiedToast = true
        Task {
            try? await Task.sleep(nanoseconds: 2_500_000_000)
            showCopiedToast = false
        }
    }
}
