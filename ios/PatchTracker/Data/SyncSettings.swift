import Foundation

/// League reporting settings: the Apps Script Web App's `/exec` URL and this device's token, both
/// supplied by the league owner. iOS has no equivalent of the Android Settings hub (the SD-card
/// option there is Android-only), so this is a small `UserDefaults`-backed store with its own
/// sheet, opened from the gear on the Sessions tab.
///
/// The token is stored in `UserDefaults` and nowhere else — it never enters the upload body on
/// disk (see `PendingSync`), a log, or a backup the rep shares.
enum SyncSettings {
    private static let endpointKey = "league_report_url"
    private static let tokenKey = "league_report_token"
    private static let reporterNameKey = "league_report_reporter_name"
    private static let reporterDivisionKey = "league_report_reporter_division"

    static var endpointURL: String {
        get { UserDefaults.standard.string(forKey: endpointKey) ?? "" }
        set {
            UserDefaults.standard.set(
                newValue.trimmingCharacters(in: .whitespacesAndNewlines),
                forKey: endpointKey
            )
        }
    }

    static var token: String {
        get { UserDefaults.standard.string(forKey: tokenKey) ?? "" }
        set {
            UserDefaults.standard.set(
                newValue.trimmingCharacters(in: .whitespacesAndNewlines),
                forKey: tokenKey
            )
        }
    }

    /// Who this phone reports as: the rep's name and their division. The token already identifies
    /// the device to the sheet; these let that rep's tab be labelled ("Dana · 012") and fill in an
    /// award logged without a division. Both optional — blank falls back to the name the league
    /// owner set for the token.
    static var reporterName: String {
        get { UserDefaults.standard.string(forKey: reporterNameKey) ?? "" }
        set {
            UserDefaults.standard.set(
                newValue.trimmingCharacters(in: .whitespacesAndNewlines),
                forKey: reporterNameKey
            )
        }
    }

    static var reporterDivision: String {
        get { UserDefaults.standard.string(forKey: reporterDivisionKey) ?? "" }
        set {
            UserDefaults.standard.set(
                newValue.trimmingCharacters(in: .whitespacesAndNewlines),
                forKey: reporterDivisionKey
            )
        }
    }

    /// Both are required before a session can be synced; with either missing everything stays on
    /// the device.
    static var isConfigured: Bool {
        !endpointURL.isEmpty && !token.isEmpty
    }
}
