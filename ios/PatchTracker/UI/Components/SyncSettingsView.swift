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
    @State private var endpointURL = SyncSettings.endpointURL
    @State private var token = SyncSettings.token
    @State private var reporterName = SyncSettings.reporterName
    @State private var reporterPlayerNumber = SyncSettings.reporterPlayerNumber
    @State private var reporterDivisions = SyncSettings.reporterDivisions.joined(separator: ", ")

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("https://script.google.com/macros/s/…/exec", text: $endpointURL)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("This device's token", text: $token)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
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
}
