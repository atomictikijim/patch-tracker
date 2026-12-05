import SwiftUI
import SwiftData
import UniformTypeIdentifiers

/// Wraps a prepared `.zip` payload so `SessionBackup.makeZipData` output can be handed to
/// `.fileExporter` as a `FileDocument`. Read side is unused (backups are opened via
/// `.fileImporter`, not this exporter) but is required to conform.
struct ZipDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.zip] }
    static var writableContentTypes: [UTType] { [.zip] }

    let data: Data

    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws {
        data = configuration.file.regularFileContents ?? Data()
    }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

/// Session management: rename, set current, clear awards, export/finalize (with owed-patch
/// carry-forward into the current session), sync to the league report, and delete. Ported from
/// the Android `SessionDetailScreen`.
struct SessionDetailView: View {
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    let session: Session
    @Query(sort: \Session.createdDate, order: .reverse) private var allSessions: [Session]

    @State private var showingRename = false
    @State private var renameText = ""
    @State private var showingClearConfirm = false
    @State private var showingDeleteConfirm = false
    @State private var showingCantDeleteCurrent = false
    @State private var showingMustFinalizeFirst = false
    @State private var showingExportBlocked = false
    @State private var showingDivisionWarning = false
    @State private var exportDocument: ZipDocument?
    @State private var showingExporter = false
    @State private var hasPendingUpload = false
    @State private var uploadedBefore = false
    @State private var isSyncing = false
    @State private var syncMessage: String?

    // Exporting carries this session's still-owed patches into the app's current session. That
    // needs a *different* current session to move them into — if this session is itself the
    // current one, export is blocked until another session is started/set as current.
    private var carryTarget: Session? {
        allSessions.first { $0.isCurrent && $0.persistentModelID != session.persistentModelID }
    }

    private var awardCount: Int { session.events.count }

    private var syncConfigured: Bool { SyncSettings.isConfigured }

    private var sessionLines: [PatchAwardLine] { session.events.flatMap(\.lines) }

    /// What the League Report section offers: an open session can be synced (the body is built
    /// live at the tap), and a finalized one only while its prepared body is waiting.
    private var gate: SyncGateState {
        SyncGate.of(
            finalized: session.isFinalized,
            lineCount: sessionLines.count,
            uploadedBefore: uploadedBefore,
            anyUnsynced: sessionLines.contains { $0.syncedAt == nil },
            hasPendingUpload: hasPendingUpload
        )
    }

    /// "Reporting as Dana · 012" — who the sheet will label this rep's tab with. Nil when the
    /// reporter fields are blank, because then the league owner's name for the token is used.
    /// Everything about the declared identity that would make the endpoint reject the whole upload.
    private var reporterProblems: [String] {
        [
            SyncPayload.reporterNameProblem(SyncSettings.reporterName),
            SyncPayload.playerNumberProblem(SyncSettings.reporterPlayerNumber),
            SyncPayload.divisionsProblem(SyncSettings.reporterDivisions)
        ].compactMap { $0 }
    }

    private var reporterLabel: String? {
        let number = SyncSettings.reporterPlayerNumber
        // Same label the sheet's tab gets: "Dana (#12345) · 012".
        let name = (SyncSettings.reporterName + (number.isEmpty ? "" : " (#\(number))"))
            .trimmingCharacters(in: .whitespaces)
        let parts = [name, SyncSettings.reporterDivisions.joined(separator: ", ")]
            .filter { !$0.isEmpty }
        return parts.isEmpty ? nil : "Reporting as " + parts.joined(separator: " · ")
    }

    var body: some View {
        List {
            Section {
                Text("Created \(session.createdDate.leagueFormatted())")
                Text(awardCount == 1 ? "1 patch award entry" : "\(awardCount) patch award entries")
                if session.isFinalized {
                    Text("Finalized — exported and locked from further changes")
                        .foregroundStyle(Color.accentColor)
                }
            }

            Section {
                if !session.isCurrent && !session.isFinalized {
                    Button("Set as Current") { setCurrent() }
                }

                if !session.isFinalized {
                    Text("Exporting locks this session. Patches still owed carry over to the current session; patches already awarded are cleared.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }

                Button("Export Backup") { beginExport() }

                Button("Clear Patches for This Session", role: .destructive) {
                    showingClearConfirm = true
                }
                .disabled(awardCount == 0)
            }

            // An open session can be synced too: the body is built from its awards at the tap,
            // and syncing never finalizes it. The section leaves the finalized-only guard so the
            // identity line and the problems below are seen before any tap.
            if gate != .hidden {
                Section {
                    Button {
                        Task { await syncNow() }
                    } label: {
                        HStack(spacing: 8) {
                            if isSyncing {
                                ProgressView().controlSize(.small)
                                Text("Uploading…")
                            } else {
                                Text(gate == .ready ? "Sync now" : "Nothing to sync")
                            }
                        }
                    }
                    // A bad name, number or division rejects the whole upload server-side, so it is
                    // here, before the rep presses Sync.
                    .disabled(gate != .ready || isSyncing || !syncConfigured || !reporterProblems.isEmpty)
                    .accessibilityIdentifier("syncNowButton")

                    if let reporterLabel {
                        Text(reporterLabel)
                            .font(.footnote)
                            .foregroundStyle(Color.accentColor)
                    }

                    ForEach(reporterProblems, id: \.self) { problem in
                        Text(problem)
                            .font(.footnote)
                            .foregroundStyle(.red)
                    }

                    if let syncMessage {
                        Text(syncMessage)
                            .font(.footnote)
                    }
                } header: {
                    Text("League Report")
                } footer: {
                    Text(syncFooter)
                }
            }
        }
        .navigationTitle(session.name)
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { refreshPendingUpload() }
        .toolbar {
            if !session.isFinalized {
                ToolbarItem(placement: .primaryAction) {
                    Button {
                        renameText = session.name
                        showingRename = true
                    } label: { Image(systemName: "pencil") }
                        .accessibilityLabel("Rename session")
                }
            }
            ToolbarItem(placement: .destructiveAction) {
                Button(role: .destructive) { handleDeleteTap() } label: {
                    Image(systemName: "trash")
                }
                .accessibilityLabel("Delete session")
            }
        }
        .alert("Rename Session", isPresented: $showingRename) {
            TextField("Session name", text: $renameText)
            Button("Save") { rename() }
            Button("Cancel", role: .cancel) {}
        }
        .alert("Clear this session's patches?", isPresented: $showingClearConfirm) {
            Button("Clear", role: .destructive) { clearAwards() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This deletes every patch award entry in this session. Export a backup first if you want to keep a copy. This cannot be undone.")
        }
        .alert("Delete session?", isPresented: $showingDeleteConfirm) {
            Button("Delete", role: .destructive) { deleteSession() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This deletes the session and any remaining patch award entries in it. This cannot be undone.")
        }
        .alert("Can't delete the current session", isPresented: $showingCantDeleteCurrent) {
            Button("OK") {}
        } message: {
            Text("Set a different session as current first, then delete this one.")
        }
        .alert("Export this session first", isPresented: $showingMustFinalizeFirst) {
            Button("OK") {}
        } message: {
            Text("A session must be exported (finalizing it) before it can be deleted.")
        }
        .alert("Start the next session first", isPresented: $showingExportBlocked) {
            Button("OK") {}
        } message: {
            Text("This is the current session, so there's nowhere to carry its still-owed patches. Start a new session (or set another as current) first, then export this one.")
        }
        .alert("Export this session?", isPresented: $showingDivisionWarning) {
            Button("Export anyway") { presentExporter() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text(divisionWarningMessage)
        }
        .fileExporter(
            isPresented: $showingExporter,
            document: exportDocument,
            contentType: .zip,
            defaultFilename: "PatchTracker_\(session.name)_\(DateOnly.isoString(DateOnly.today()))"
        ) { result in
            if case .success = result { prepareUploadThenFinalize() }
            exportDocument = nil
        }
    }

    // MARK: - Actions

    private func setCurrent() {
        for other in allSessions { other.isCurrent = (other.persistentModelID == session.persistentModelID) }
        try? context.save()
    }

    private func rename() {
        let trimmed = renameText.trimmingCharacters(in: .whitespaces)
        if !trimmed.isEmpty {
            session.name = trimmed
            try? context.save()
        }
    }

    private func clearAwards() {
        for event in session.events { context.delete(event) }
        try? context.save()
    }

    private func beginExport() {
        guard session.isFinalized || carryTarget != nil else {
            showingExportBlocked = true
            return
        }
        // A warning, never a gate: the backup is the rep's, even with a blank division.
        if !session.isFinalized,
           !SyncPayload.undivisionedAwards(SyncPayload.awards(for: session)).isEmpty {
            showingDivisionWarning = true
            return
        }
        presentExporter()
    }

    private func presentExporter() {
        let data = SessionBackup.buildData(for: session)
        guard let zipData = try? SessionBackup.makeZipData(for: data) else { return }
        exportDocument = ZipDocument(data: zipData)
        showingExporter = true
    }

    /// What the before-export warning lists: the count and every `number · patch · date` line.
    private var divisionWarningMessage: String {
        let missing = SyncPayload.undivisionedAwards(SyncPayload.awards(for: session))
        let heading = missing.count == 1
            ? "1 award has no division"
            : "\(missing.count) awards have no division"
        return heading +
            ". Exporting finalizes and locks this session, so this is the last chance to add one.\n\n" +
            missing.map { "• \($0)" }.joined(separator: "\n")
    }

    /// Keeps the league upload body for when the rep taps Sync now, then finalizes.
    ///
    /// The body has to be built *here*, before `finalizeAfterExport` runs: finalizing deletes this
    /// session's awarded lines (only the still-owed ones carry into the next session), so the
    /// award events read below are the last complete copy. Only the first export writes it —
    /// re-exporting an already-finalized session would otherwise replace a waiting upload with the
    /// few carried-over lines that remain.
    private func prepareUploadThenFinalize() {
        let syncId = session.syncId ?? UUID().uuidString
        let payload = session.isFinalized ? nil : SyncPayload.build(for: session, syncId: syncId)

        finalizeAfterExport()

        if let payload {
            session.syncId = syncId
            try? context.save()
            PendingSync.save(payload, syncId: syncId)
            refreshPendingUpload()
        }
    }

    /// The backup already holds the full record (owed + awarded); now clear the awarded lines and
    /// carry the owed ones into the current session, then lock this session. Unlike the Android
    /// finalize call (fire-and-forget from a ViewModel `Job`), `SessionFinalize.apply` is a plain
    /// synchronous SwiftData mutation, so the orphan-photo scan below can safely run right after
    /// it returns with no equivalent `.join()` needed.
    private func finalizeAfterExport() {
        SessionFinalize.apply(session: session, target: carryTarget, context: context)
        let referenced = Set((try? context.fetch(FetchDescriptor<PatchAwardEvent>()))?.compactMap(\.photoPath) ?? [])
        PhotoStorage.cleanUpOrphanedAwardPhotos(referencedFileNames: referenced)
    }

    private func refreshPendingUpload() {
        uploadedBefore = SessionSyncState.hasUploaded(sessionId: session.syncId ?? "")
        guard let syncId = session.syncId else {
            hasPendingUpload = false
            return
        }
        hasPendingUpload = PendingSync.exists(syncId: syncId)
    }

    private var syncFooter: String {
        if !syncConfigured {
            return "Add the league's report URL and your token under League Reporting (the gear on the Sessions tab) first."
        }
        if !session.isFinalized {
            return "Sends this session's patch lines as they stand now. Syncing doesn't finalize " +
                "anything — exporting still locks the session and sends the final copy. Safe to " +
                "retry: a repeat replaces this session's rows instead of adding a second copy."
        }
        if hasPendingUpload {
            return "Sends this session's patch lines to the league report. Safe to retry — a repeat replaces this session instead of adding a second copy."
        }
        // Also covers a session finalized before reporting existed, which has no waiting body —
        // so this must not claim it was uploaded.
        return "Nothing left to send for this session: it has already been uploaded, or it was finalized before reporting was set up."
    }

    /// Uploads a finalized session's waiting body, or builds an open session's body live at the
    /// tap. A finalized session's body is cleared only on success, so a failed attempt can be
    /// retried; an open session's is never stored, because nothing has been deleted and a retry
    /// simply rebuilds from the current awards.
    @MainActor
    private func syncNow() async {
        if !session.isFinalized {
            await syncLive()
            return
        }
        guard let syncId = session.syncId, let payload = PendingSync.load(syncId: syncId) else {
            hasPendingUpload = false
            syncMessage = "Nothing left to upload for this session."
            return
        }

        isSyncing = true
        syncMessage = nil

        let result = await SyncClient(endpointURL: SyncSettings.endpointURL)
            .upload(payload: payload, token: SyncSettings.token)

        switch result {
        case .uploaded(let lineCount, let unpriced):
            PendingSync.clear(syncId: syncId)
            hasPendingUpload = false
            var message: String
            if lineCount == 1 {
                message = "Uploaded 1 patch line."
            } else {
                message = "Uploaded \(lineCount) patch lines."
            }
            if !unpriced.isEmpty {
                message += " No price set yet for: \(unpriced.joined(separator: ", "))."
            }
            syncMessage = message
        case .rejected(let error, _):
            syncMessage = "The league report rejected this upload (\(error))."
        case .unreachable(let message):
            syncMessage = "Couldn't reach the league report: \(message)"
        }

        isSyncing = false
    }

    /// Builds an open session's body from its awards right now and uploads it. The `syncId` is
    /// saved before the request, so the later export reuses it and replaces these rows instead of
    /// appending a second copy.
    @MainActor
    private func syncLive() async {
        let syncId = session.syncId ?? UUID().uuidString

        isSyncing = true
        syncMessage = nil

        if session.syncId == nil {
            session.syncId = syncId
            try? context.save()
        }

        guard let payload = SyncPayload.build(for: session, syncId: syncId) else {
            syncMessage = "This session's awards could not be prepared for upload."
            isSyncing = false
            return
        }

        let result = await SyncClient(endpointURL: SyncSettings.endpointURL)
            .upload(payload: payload, token: SyncSettings.token)

        switch result {
        case .uploaded(let lineCount, let unpriced):
            SessionSyncState.markUploaded(sessionId: syncId)
            // The lines this body carried now count as sent, so a repeat tap with nothing edited
            // sends nothing. Only a successful upload marks them — a failed attempt leaves them
            // unsynced so the next tap sends again.
            let sent = Date.now
            for line in sessionLines { line.syncedAt = sent }
            try? context.save()
            uploadedBefore = true
            var message: String
            if lineCount == 1 {
                message = "Uploaded 1 patch line so far."
            } else {
                message = "Uploaded \(lineCount) patch lines so far."
            }
            if !unpriced.isEmpty {
                message += " No price set yet for: \(unpriced.joined(separator: ", "))."
            }
            syncMessage = message
        case .rejected(let error, _):
            syncMessage = "The league report rejected this upload (\(error))."
        case .unreachable(let message):
            syncMessage = "Couldn't reach the league report: \(message)"
        }

        isSyncing = false
    }

    private func handleDeleteTap() {
        if session.isCurrent {
            showingCantDeleteCurrent = true
        } else if !session.isFinalized {
            showingMustFinalizeFirst = true
        } else {
            showingDeleteConfirm = true
        }
    }

    private func deleteSession() {
        if let syncId = session.syncId {
            PendingSync.clear(syncId: syncId)
            SessionSyncState.clear(sessionId: syncId)
        }
        context.delete(session)
        try? context.save()
        dismiss()
    }
}
