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
    private static let reporterPlayerNumberKey = "league_report_reporter_player_number"
    private static let reporterDivisionsKey = "league_report_reporter_divisions"
    // Only read, to carry an upgraded phone's single declared division over.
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

    /// The rep's own 5-digit roster player number. Reps are players too, and that number is unique
    /// league-wide, so it is the identity the sheet can rely on where a typed name cannot be.
    static var reporterPlayerNumber: String {
        get { UserDefaults.standard.string(forKey: reporterPlayerNumberKey) ?? "" }
        set {
            UserDefaults.standard.set(
                newValue.trimmingCharacters(in: .whitespacesAndNewlines),
                forKey: reporterPlayerNumberKey
            )
        }
    }

    /// The divisions this phone reports for, in the order the rep entered them: one token covers
    /// a rep who reports for several divisions (up to `SyncPayload.maxDivisions`), exactly like the
    /// Android settings. Stored comma-joined under its own key, so a phone upgraded from the
    /// single-division build keeps the division it used to declare (read from the old key below).
    static var reporterDivisions: [String] {
        get {
            let stored = UserDefaults.standard.string(forKey: reporterDivisionsKey) ?? ""
            let entered = stored
                .split(separator: ",")
                .map { $0.trimmingCharacters(in: .whitespaces) }
                .filter { !$0.isEmpty }
            if !entered.isEmpty { return entered }
            let legacy = (UserDefaults.standard.string(forKey: reporterDivisionKey) ?? "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            return legacy.isEmpty ? [] : [legacy]
        }
        set {
            let cleaned = newValue
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
            UserDefaults.standard.set(cleaned.joined(separator: ","), forKey: reporterDivisionsKey)
        }
    }

    /// Both are required before a session can be synced; with either missing everything stays on
    /// the device.
    static var isConfigured: Bool {
        !endpointURL.isEmpty && !token.isEmpty
    }
}
