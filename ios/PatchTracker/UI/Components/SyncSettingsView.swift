import SwiftData
import SwiftUI

/// A top-bar gear that opens the League Reporting settings sheet, following the
/// `AboutAction`/`HelpAction` convention. Lives on the Sessions tab, since that is where a
/// finished session is sent from.
struct SyncSettingsAction: View {
    @State private var showingSettings = false

    var body: some View {
        Button {
            showingSettings = true
        } label: {
            Image(systemName: "gearshape")
        }
        .accessibilityLabel("League reporting settings")
        .sheet(isPresented: $showingSettings) {
            SyncSettingsView()
        }
    }
}

/// The Report URL and this device's token. Mirrors the Android Settings dialog's "League
/// Reporting" section, minus the SD-card option that only exists on Android.
struct SyncSettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var context
    @State private var endpointURL = SyncSettings.endpointURL
    @State private var token = SyncSettings.token
    @State private var reporterName = SyncSettings.reporterName
    @State private var reporterPlayerNumber = SyncSettings.reporterPlayerNumber
    @State private var reporterDivisions = SyncSettings.reporterDivisions.joined(separator: ", ")
    @State private var restoring = false
    @State private var restoreMessage: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("https://script.google.com/macros/s/…/exec", text: $endpointURL)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .accessibilityIdentifier("reportURLField")
                    SecureField("This device's token", text: $token)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .accessibilityIdentifier("reportTokenField")
                } header: {
                    Text("League Reporting")
                } footer: {
                    Text("Both come from the league owner. The token identifies this phone to the " +
                         "league report — one per rep, never a shared one. Leave both blank to keep " +
                         "everything on this device.")
                }

                Section {
                    TextField("12345", text: $reporterPlayerNumber)
                        .keyboardType(.numberPad)
                        .onChange(of: reporterPlayerNumber) { _, new in
                            reporterPlayerNumber = String(new.filter(\.isNumber).prefix(SyncPayload.playerNumberLength))
                        }
                    TextField("Dana", text: $reporterName)
                        .textContentType(.name)
                        .accessibilityIdentifier("reporterNameField")
                    TextField("012, 034", text: $reporterDivisions)
                        .keyboardType(.numbersAndPunctuation)
                        .autocorrectionDisabled()
                        .accessibilityIdentifier("reporterDivisionsField")
                        .onChange(of: reporterDivisions) { _, new in
                            reporterDivisions = String(
                                new.filter { $0.isNumber || $0 == "," || $0 == " " }.prefix(60)
                            )
                        }
                } header: {
                    Text("Who is reporting")
                } footer: {
                    Text("Your player number, name and divisions tell the league report which " +
                         "rep this phone is reporting for, so your patches land on your own tab " +
                         "(like \"Dana (#12345) · 012, 034\"). Reps are players too, so that " +
                         "5-digit number is the identity the league can rely on. List up to 10 " +
                         "divisions, separated by commas; if you list exactly one it fills in awards " +
                         "logged without one, and with several an award logged without a division " +
                         "stays division-less rather than being guessed. Leave the name blank to use " +
                         "the one the league owner set for your token.")
                }

                Section {
                    Button {
                        Task { await restore() }
                    } label: {
                        HStack(spacing: 8) {
                            if restoring {
                                ProgressView().controlSize(.small)
                                Text("Restoring…")
                            } else {
                                Text("Restore from the league report")
                            }
                        }
                    }
                    .disabled(!SyncSettings.isConfigured || restoring)
                    .accessibilityIdentifier("restoreButton")

                    if let restoreMessage {
                        Text(restoreMessage)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                } header: {
                    Text("Restore")
                } footer: {
                    Text("Pulls back the sessions this token has on the league report — what " +
                         "was last synced, so anything logged after that is gone with the old " +
                         "phone. It only adds sessions this phone does not already have, and never " +
                         "replaces or deletes one. A replacement phone needs the same rep's token: " +
                         "ask the owner to run reissueRepToken for you, not addRep.")
                }
            }
            .navigationTitle("League Reporting")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        SyncSettings.endpointURL = endpointURL
                        SyncSettings.token = token
                        SyncSettings.reporterName = reporterName
                        SyncSettings.reporterPlayerNumber = reporterPlayerNumber
                        SyncSettings.reporterDivisions = reporterDivisions
                            .split(separator: ",").map { String($0).trimmingCharacters(in: .whitespaces) }
                        dismiss()
                    }
                }
            }
        }
    }

    // MARK: - Restore

    private func restore() async {
        restoring = true
        restoreMessage = nil
        defer { restoring = false }

        let result = await SyncClient(endpointURL: SyncSettings.endpointURL)
            .pull(token: SyncSettings.token)
        switch result {
        case .ok(let json):
            guard let plan = RestorePlan.of(json: json, existingSyncIds: existingSyncIds()) else {
                restoreMessage = "The league report's answer could not be read — ask the owner to " +
                    "check the deployment."
                return
            }
            guard !plan.sessions.isEmpty else {
                // The identity comes back even when every session is already here, so a fully
                // restored phone does not keep blank fields.
                apply(plan.identity)
                if plan.skipped > 0 {
                    restoreMessage = "Nothing new to restore: " +
                        "\(plan.skipped) \(plan.skipped == 1 ? "session was" : "sessions were") " +
                        "already on this phone."
                } else {
                    restoreMessage = "Nothing to restore: the league report has no sessions for " +
                        "this token. If this is a replacement phone, the owner must run " +
                        "reissueRepToken for you first."
                }
                return
            }
            SessionRestore.apply(plan, context: context)
            apply(plan.identity)
            restoreMessage = summary(plan)
        case .reportTooOld:
            restoreMessage = "The league report is older than this app — ask the owner to update " +
                "the deployment."
        case .rejected(let error, _):
            restoreMessage = "The league report rejected this restore (\(error))."
        case .unreachable(let message):
            restoreMessage = "Couldn't reach the league report: \(message)"
        }
    }

    private func existingSyncIds() -> Set<String> {
        let sessions = (try? context.fetch(FetchDescriptor<Session>())) ?? []
        return Set(sessions.compactMap(\.syncId))
    }

    /// Fills only the blanks: a name, number or list the rep has already typed on this phone is
    /// theirs, never overwritten by what the sheet remembers.
    private func apply(_ identity: RestoredIdentity) {
        if reporterName.isEmpty, !identity.name.isEmpty {
            reporterName = identity.name
            SyncSettings.reporterName = identity.name
        }
        if reporterPlayerNumber.isEmpty, !identity.playerNumber.isEmpty {
            reporterPlayerNumber = identity.playerNumber
            SyncSettings.reporterPlayerNumber = identity.playerNumber
        }
        if reporterDivisions.isEmpty, !identity.divisions.isEmpty,
           SyncPayload.divisionsProblem(identity.divisions) == nil {
            reporterDivisions = identity.divisions.joined(separator: ", ")
            SyncSettings.reporterDivisions = identity.divisions
        }
    }

    private func summary(_ plan: RestorePlanResult) -> String {
        let sessions = plan.sessions.count
        let awards = plan.sessions.reduce(0) { $0 + $1.awards.count }
        let lines = plan.sessions.reduce(0) { total, session in
            total + session.awards.reduce(0) { $0 + $1.lines.count }
        }
        var message = "Restored \(sessions) \(sessions == 1 ? "session" : "sessions"), " +
            "\(awards) \(awards == 1 ? "award" : "awards"), " +
            "\(lines) \(lines == 1 ? "patch line" : "patch lines")."
        if plan.skipped > 0 {
            message += " \(plan.skipped) \(plan.skipped == 1 ? "session was" : "sessions were") " +
                "already on this phone."
        }
        return message
    }
}
