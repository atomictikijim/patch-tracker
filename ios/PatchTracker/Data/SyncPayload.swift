import Foundation

/// One patch line in the league-report wire format. Field names are the contract with
/// `web/apps-script/Code.gs` and match the Android client's `SyncPayload` exactly.
struct SyncPatch: Codable, Equatable {
    let name: String
    let awardedAtTime: Bool
    let fulfilledDate: String?
    let optedForRaffle: Bool
    /// The rep's "$1 collected" mark for a repeat patch. Always sent, like the Android client — a
    /// phone that predates it sends no key and the sheet records false.
    let feePaid: Bool

    init(
        name: String,
        awardedAtTime: Bool,
        fulfilledDate: String?,
        optedForRaffle: Bool,
        feePaid: Bool = false
    ) {
        self.name = name
        self.awardedAtTime = awardedAtTime
        self.fulfilledDate = fulfilledDate
        self.optedForRaffle = optedForRaffle
        self.feePaid = feePaid
    }

    private enum CodingKeys: String, CodingKey {
        case name, awardedAtTime, fulfilledDate, optedForRaffle, feePaid
    }

    /// Written out by hand so a nil date serializes as an explicit `null` instead of being
    /// omitted. The endpoint treats a missing key and `null` identically, but the Android client
    /// sends `null`, and keeping the two platforms byte-comparable is worth the six lines.
    func encode(to encoder: Encoder) throws {
        var container = encoder.container(keyedBy: CodingKeys.self)
        try container.encode(name, forKey: .name)
        try container.encode(awardedAtTime, forKey: .awardedAtTime)
        if let fulfilledDate {
            try container.encode(fulfilledDate, forKey: .fulfilledDate)
        } else {
            try container.encodeNil(forKey: .fulfilledDate)
        }
        try container.encode(optedForRaffle, forKey: .optedForRaffle)
        try container.encode(feePaid, forKey: .feePaid)
    }
}

/// One award entry (a player earning one or more patches on a date, in a division), flattened for
/// upload. `playerNumber`/`division` are trimmed, matching the Android payload.
struct SyncAward: Codable, Equatable {
    let playerNumber: String
    let division: String
    let dateEarned: String
    let patches: [SyncPatch]
}

struct SyncSessionInfo: Codable, Equatable {
    let name: String
    let createdDate: String
    let exportedAt: String
}

/// Who the phone says is reporting: the rep's name and the divisions they report for. Optional in
/// the body — a phone that never filled them in sends nothing and the sheet uses the name the league
/// owner set for that token. The name only labels that rep's own tab; the token still decides whose
/// rows these are, so a wrong name here cannot write into someone else's tab.
struct SyncReporter: Codable, Equatable {
    let name: String
    /// The rep's 5-digit roster player number — reps are players, and it is unique league-wide.
    let playerNumber: String
    /// The declared divisions, collapsed and in the order typed; nil when none is declared.
    let divisions: [String]?
    /// An older deployment fills a rep's awards from this one field, so it is sent only when
    /// exactly one division is declared — never alongside two or more.
    let division: String?
}

/// The whole upload body. Deliberately carries no player names, phone numbers, emails, photos or
/// prices: the league already has the roster, player number plus division identify a player for
/// reporting, and the server prices each line at report time so a stale phone cannot
/// under-report spend. The token is added by `SyncClient` at send time, never stored here.
struct SyncPayloadBody: Codable, Equatable {
    let schema: Int
    let syncId: String
    let platform: String
    let appVersionName: String
    let appVersionCode: Int
    let reporter: SyncReporter?
    let session: SyncSessionInfo
    let awards: [SyncAward]
}

/// Builds the JSON body the league reporting endpoint accepts — the iOS counterpart of the
/// Android `SyncPayload`, and the same contract (see `web/apps-script/README.md`).
enum SyncPayload {
    /// Bumped in lockstep with the Android client and `SUPPORTED_SCHEMA` in `Code.gs`.
    static let schema = 1
    static let platform = "ios"

    /// The sheet's `reporter.playerNumber` is exactly this many digits, or blank.
    static let playerNumberLength = 5

    /// Each entry of the sheet's `reporter.divisions` is exactly this many digits.
    static let divisionLength = 3

    /// The endpoint refuses more declared divisions than this (`too_many_divisions`, `max: 10`).
    static let maxDivisions = 10

    /// The sheet trims `reporter.name` and rejects anything longer than this many characters.
    static let reporterNameMaxLength = 40

    /// Why the rep's declared player number cannot be sent, or nil when it can.
    ///
    /// The endpoint rejects the **whole upload** — every award line with it — when
    /// `reporter.playerNumber` is not 5 digits, so the phone says so before sending rather than
    /// letting a rep lose a session's upload to a typo. Blank is fine: it means "no number", and the
    /// sheet then falls back to the token's own name.
    static func playerNumberProblem(_ playerNumber: String) -> String? {
        let trimmed = playerNumber.trimmingCharacters(in: .whitespaces)
        let looksRight = trimmed.count == playerNumberLength && trimmed.allSatisfy(\.isNumber)
        if trimmed.isEmpty || looksRight { return nil }
        return "Your player number in League Reporting must be 5 digits (or blank) — the league " +
            "report would reject this upload."
    }

    /// Why the divisions the rep declares cannot be sent, or nil when they can.
    ///
    /// Same deal as `playerNumberProblem`: every entry must be 3 digits and there can be at most
    /// `maxDivisions`, and anything else rejects the entire upload, so it is worth saying here where
    /// the rep can still fix it. Blank is fine — the award lines carry their own divisions and the
    /// sheet uses those.
    static func divisionsProblem(_ divisions: [String]) -> String? {
        let entered = divisions
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        if entered.contains(where: { $0.count != divisionLength || !$0.allSatisfy(\.isNumber) }) {
            return "Each division in League Reporting must be 3 digits (or blank) — the league " +
                "report would reject this upload."
        }
        if entered.count > maxDivisions {
            return "Up to \(maxDivisions) divisions can be listed in League Reporting — the " +
                "league report would reject this upload."
        }
        return nil
    }

    /// The awards in this session that carry no division, as the lines a before-export warning
    /// shows: `<player number> · <patch(es)> · <date earned>`. Exporting finalizes the session, so
    /// this is the last moment those divisions can be filled in — but it is a warning, never a gate.
    static func undivisionedAwards(_ awards: [SyncAward]) -> [String] {
        awards
            .filter { $0.division.trimmingCharacters(in: .whitespaces).isEmpty }
            .map { award in
                let patches = award.patches.map(\.name).sorted().joined(separator: ", ")
                return "\(award.playerNumber) · \(patches) · \(award.dateEarned)"
            }
    }

    /// Why the rep's declared name cannot be sent, or nil when it can.
    ///
    /// The endpoint trims `reporter.name` and rejects the **whole upload** — every award line with
    /// it — when what is left is longer than `reporterNameMaxLength`, so the phone says so before
    /// sending rather than letting a long name silently block a session's upload. Blank is fine: the
    /// sheet then falls back to the name the league owner set on the token.
    static func reporterNameProblem(_ reporterName: String) -> String? {
        let trimmed = reporterName.trimmingCharacters(in: .whitespaces)
        if trimmed.count <= reporterNameMaxLength { return nil }
        return "Your name in League Reporting must be \(reporterNameMaxLength) characters or " +
            "fewer — the league report would reject this upload."
    }

    /// Pure builder, taking already-resolved values (ISO dates, trimmed identifiers) so the wire
    /// format can be unit-tested without a SwiftData `ModelContainer` — the same split as
    /// `SessionBackup.buildData`/`resolve`.
    static func makeBody(
        syncId: String,
        sessionName: String,
        createdDate: String,
        exportedAt: String,
        appVersionName: String,
        appVersionCode: Int,
        reporterName: String = "",
        reporterPlayerNumber: String = "",
        reporterDivisions: [String] = [],
        awards: [SyncAward]
    ) -> SyncPayloadBody {
        let name = reporterName.trimmingCharacters(in: .whitespaces)
        let playerNumber = reporterPlayerNumber.trimmingCharacters(in: .whitespaces)
        let divisions = reporterDivisions
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        return SyncPayloadBody(
            schema: schema,
            syncId: syncId,
            platform: platform,
            appVersionName: appVersionName,
            appVersionCode: appVersionCode,
            // Both blank means no block at all, so an unconfigured phone sends the same body it
            // always did and older deployments keep working.
            reporter: (name.isEmpty && playerNumber.isEmpty && divisions.isEmpty)
                ? nil
                : SyncReporter(
                    name: name,
                    playerNumber: playerNumber,
                    divisions: divisions.isEmpty ? nil : divisions,
                    division: divisions.count == 1 ? divisions[0] : nil
                ),
            session: SyncSessionInfo(name: sessionName, createdDate: createdDate, exportedAt: exportedAt),
            awards: awards
        )
    }

    static func encode(_ body: SyncPayloadBody) -> String? {
        guard let data = try? JSONEncoder().encode(body) else { return nil }
        return String(data: data, encoding: .utf8)
    }

    /// The upload body for a session, ready to be written to disk at export time. Built from the
    /// same live award events the `.zip` backup is written from, so an upload and an exported
    /// file can never disagree about what was given out.
    static func build(for session: Session, syncId: String, exportedAt: Date = DateOnly.today()) -> String? {
        encode(
            makeBody(
                syncId: syncId,
                sessionName: session.name,
                createdDate: DateOnly.isoString(session.createdDate),
                exportedAt: DateOnly.isoString(exportedAt),
                appVersionName: appVersionName,
                appVersionCode: appVersionCode,
                // Read at export time, with the rest of the body, so the sheet labels the tab from
                // whoever this phone said it was when the session was reported.
                reporterName: SyncSettings.reporterName,
                reporterPlayerNumber: SyncSettings.reporterPlayerNumber,
                reporterDivisions: SyncSettings.reporterDivisions,
                awards: awards(for: session)
            )
        )
    }

    /// Flattens a session's award events into the upload's award list. Sorted by date, then player
    /// number, then division — and patches by name — so the same session always serializes the
    /// same way, which keeps a retried upload's line order (and therefore the server's row keys)
    /// stable.
    static func awards(for session: Session) -> [SyncAward] {
        session.events
            .sorted { lhs, rhs in
                if lhs.dateEarned != rhs.dateEarned { return lhs.dateEarned < rhs.dateEarned }
                let left = lhs.player?.playerNumber ?? ""
                let right = rhs.player?.playerNumber ?? ""
                if left != right { return left < right }
                return lhs.division < rhs.division
            }
            .map { event in
                SyncAward(
                    playerNumber: (event.player?.playerNumber ?? "").trimmingCharacters(in: .whitespaces),
                    division: event.division.trimmingCharacters(in: .whitespaces),
                    dateEarned: DateOnly.isoString(event.dateEarned),
                    patches: event.lines
                        .sorted { ($0.patchType?.name ?? "") < ($1.patchType?.name ?? "") }
                        .compactMap { line in
                            guard let name = line.patchType?.name, !name.isEmpty else { return nil }
                            return SyncPatch(
                                name: name,
                                awardedAtTime: line.awardedAtTime,
                                fulfilledDate: line.fulfilledDate.map(DateOnly.isoString),
                                optedForRaffle: line.optedForRaffle,
                                feePaid: line.repeatFeePaid
                            )
                        }
                )
            }
            // An entry with no patch lines reports nothing; the endpoint skips those too.
            .filter { !$0.patches.isEmpty }
    }

    static var appVersionName: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0"
    }

    static var appVersionCode: Int {
        Int(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "") ?? 0
    }
}
