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

    /// Both are required before a session can be synced; with either missing everything stays on
    /// the device.
    static var isConfigured: Bool {
        !endpointURL.isEmpty && !token.isEmpty
    }
}
