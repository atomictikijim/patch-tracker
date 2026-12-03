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
    @State private var exportDocument: ZipDocument?
    @State private var showingExporter = false
    @State private var hasPendingUpload = false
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

    // Same definitions as the Android `SessionReport.kt`: issued = awarded or since-fulfilled and
    // not raffled; an owed patch is not spend until it is handed over; an unpriced issued patch is
    // counted and named rather than costed at $0.00.
    private var cost: SessionCostSummary {
        summarizeSessionCost(
            // `patchType?.unitCostCents` is a double optional, so flatten it to `Int?`.
            sessionLines.map { SessionCostEntry(status: $0.status, unitCostCents: $0.patchType?.unitCostCents ?? nil) }
        )
    }

    private var issuedLabel: String {
        cost.issuedCount == 1 ? "1 patch" : "\(cost.issuedCount) patches"
    }

    private var unpricedNote: String {
        cost.unpricedIssuedCount == 1
            ? "1 issued patch has no price set and is left out of the total — set prices in Patch Types."
            : "\(cost.unpricedIssuedCount) issued patches have no price set and are left out of the total — set prices in Patch Types."
    }

    private var owedNote: String {
        cost.owedCount == 1
            ? "1 patch still owed — not counted until it is handed over."
            : "\(cost.owedCount) patches still owed — not counted until they are handed over."
    }

    private var raffleNote: String {
        cost.raffleCount == 1
            ? "1 raffle entry — no patch, no cost."
            : "\(cost.raffleCount) raffle entries — no patch, no cost."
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
                if !sessionLines.isEmpty {
                    Text("Issued \(issuedLabel) · \(formatCents(cost.issuedCostCents))")
                    if cost.unpricedIssuedCount > 0 {
                        Text(unpricedNote).font(.footnote).foregroundStyle(.secondary)
                    }
                    if cost.owedCount > 0 {
                        Text(owedNote).font(.footnote).foregroundStyle(.secondary)
                    }
                    if cost.raffleCount > 0 {
                        Text(raffleNote).font(.footnote).foregroundStyle(.secondary)
                    }
                }
            } header: {
                Text("Cost")
            } footer: {
                if !sessionLines.isEmpty {
                    Text("Prices are set per patch type in Patch Types, and are the current price — not the price on the day a patch was earned.")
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

            if session.isFinalized {
                Section {
                    Button {
                        Task { await syncNow() }
                    } label: {
                        HStack(spacing: 8) {
                            if isSyncing {
                                ProgressView().controlSize(.small)
                                Text("Uploading…")
                            } else {
                                Text(hasPendingUpload ? "Sync now" : "Nothing to sync")
                            }
                        }
                    }
                    .disabled(!hasPendingUpload || isSyncing || !syncConfigured)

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
        let data = SessionBackup.buildData(for: session)
        guard let zipData = try? SessionBackup.makeZipData(for: data) else { return }
        exportDocument = ZipDocument(data: zipData)
        showingExporter = true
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
        if hasPendingUpload {
            return "Sends this session's patch lines to the league report. Safe to retry — a repeat replaces this session instead of adding a second copy."
        }
        // Also covers a session finalized before reporting existed, which has no waiting body —
        // so this must not claim it was uploaded.
        return "Nothing left to send for this session: it has already been uploaded, or it was finalized before reporting was set up."
    }

    /// Uploads the waiting body and clears it only on success, so a failed attempt can be retried.
    @MainActor
    private func syncNow() async {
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
        if let syncId = session.syncId { PendingSync.clear(syncId: syncId) }
        context.delete(session)
        try? context.save()
        dismiss()
    }
}
