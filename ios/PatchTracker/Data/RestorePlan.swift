import Foundation

/// One patch line a restore would add.
struct RestoredLine: Equatable {
    let patchName: String
    let awardedAtTime: Bool
    let fulfilledDate: Date?
    let optedForRaffle: Bool
    /// True when the rep recorded the $1 a repeat patch costs. A report written before the
    /// fee deployment has no such field, and every repeat it recorded was recorded without a
    /// fee decision, so a missing value counts as **paid** — a restored repeat can still be
    /// awarded. Meaningless on a first award (that one is free).
    var repeatFeePaid: Bool = true
}

/// One award entry (a player earning patches on a day, in a division) a restore would add.
struct RestoredAward: Equatable {
    let playerNumber: String
    let division: String
    let dateEarned: Date
    let lines: [RestoredLine]
}

/// One session a restore would add.
struct RestoredSession: Equatable {
    let syncId: String
    let name: String
    let createdDate: Date
    let awards: [RestoredAward]
}

/// Who the sheet says the rep is — written into Settings only where the phone is blank.
struct RestoredIdentity: Equatable {
    let name: String
    let playerNumber: String
    let divisions: [String]
}

struct RestorePlanResult: Equatable {
    let sessions: [RestoredSession]
    let identity: RestoredIdentity
    /// Sessions the phone already has, left untouched.
    let skipped: Int
}

/// Turns a pull's answer into what a restore would add — the iOS counterpart of the Android
/// `RestorePlan`.
///
/// Pure: no SwiftData, no `ModelContext`, so every rule below can be tested without a store.
/// `SessionRestore` is the only thing that inserts the result.
enum RestorePlan {
    /// Nil only when the answer is not JSON at all; a valid answer with nothing to restore is an
    /// empty `sessions` list.
    ///
    /// Add-only, by the spec's rules: a session whose `syncId` is in `existingSyncIds` is skipped
    /// and counted, a session with no lines is skipped, and an owed line that another session's
    /// rows repeat (finalizing carried it forward) is kept only in the newer one.
    static func of(json: Data, existingSyncIds: Set<String>) -> RestorePlanResult? {
        guard let object = (try? JSONSerialization.jsonObject(with: json)) as? [String: Any],
              let rawSessions = object["sessions"] as? [[String: Any]],
              let rawLines = object["lines"] as? [[String: Any]] else {
            return nil
        }
        let identity = RestoredIdentity(
            name: object["reporterName"] as? String ?? "",
            playerNumber: object["reporterPlayerNumber"] as? String ?? "",
            divisions: object["reporterDivisions"] as? [String] ?? []
        )

        var linesBySyncId: [String: [[String: Any]]] = [:]
        for line in rawLines {
            linesBySyncId[line["syncId"] as? String ?? "", default: []].append(line)
        }

        var skipped = 0
        var candidates: [(syncId: String, name: String, createdDate: Date, lines: [[String: Any]])] = []
        for raw in rawSessions {
            let syncId = raw["syncId"] as? String ?? ""
            guard !syncId.isEmpty else { continue }
            if existingSyncIds.contains(syncId) {
                skipped += 1
                continue
            }
            guard let createdDate = DateOnly.fromIso(raw["createdDate"] as? String ?? "") else {
                continue
            }
            let lines = linesBySyncId[syncId] ?? []
            guard !lines.isEmpty else { continue }
            candidates.append((syncId, raw["name"] as? String ?? "", createdDate, lines))
        }

        // Finalizing carries still-owed patches into the next session, and the sheet keeps the
        // old session's rows as they were — so the same owed line appears in both. Walk newest
        // first and drop an older copy, the rule finalizing applies.
        var owedInNewer = Set<String>()
        var keptLines: [String: [[String: Any]]] = [:]
        for candidate in candidates.sorted(by: { $0.createdDate > $1.createdDate }) {
            var kept: [[String: Any]] = []
            for line in candidate.lines {
                if isOwed(line), owedInNewer.contains(owedKey(line)) { continue }
                kept.append(line)
            }
            for line in kept where isOwed(line) {
                owedInNewer.insert(owedKey(line))
            }
            keptLines[candidate.syncId] = kept
        }

        let sessions = candidates
            .sorted { $0.createdDate < $1.createdDate }
            .compactMap { candidate -> RestoredSession? in
                let awards = awards(from: keptLines[candidate.syncId] ?? [])
                guard !awards.isEmpty else { return nil }
                return RestoredSession(
                    syncId: candidate.syncId,
                    name: candidate.name,
                    createdDate: candidate.createdDate,
                    awards: awards
                )
            }
        return RestorePlanResult(sessions: sessions, identity: identity, skipped: skipped)
    }

    /// Still owed: never handed over at the time, and never fulfilled since. A raffle-opted line
    /// is not owed (there is no patch handover pending), the same rule the app uses.
    private static func isOwed(_ line: [String: Any]) -> Bool {
        (line["awardedAtTime"] as? Bool ?? false) == false
            && (line["fulfilledDate"] as? String ?? "").isEmpty
            && (line["optedForRaffle"] as? Bool ?? false) == false
    }

    private static func owedKey(_ line: [String: Any]) -> String {
        "\(line["playerNumber"] as? String ?? "")|\(line["dateEarned"] as? String ?? "")|" +
            "\(line["patchName"] as? String ?? "")"
    }

    /// Groups lines into one award per player, day and division, sorted the way the upload sorts
    /// them so the same pull always restores the same rows.
    private static func awards(from lines: [[String: Any]]) -> [RestoredAward] {
        var grouped: [String: [[String: Any]]] = [:]
        for line in lines {
            let key = "\(line["playerNumber"] as? String ?? "")|\(line["dateEarned"] as? String ?? "")|" +
                "\(line["division"] as? String ?? "")"
            grouped[key, default: []].append(line)
        }
        return grouped.values.compactMap { group -> RestoredAward? in
            guard let first = group.first,
                  let dateEarned = DateOnly.fromIso(first["dateEarned"] as? String ?? "") else {
                return nil
            }
            let patches = group.compactMap { line -> RestoredLine? in
                let name = (line["patchName"] as? String ?? "").trimmingCharacters(in: .whitespaces)
                guard !name.isEmpty else { return nil }
                let fulfilled = (line["fulfilledDate"] as? String ?? "")
                    .trimmingCharacters(in: .whitespaces)
                return RestoredLine(
                    patchName: name,
                    awardedAtTime: line["awardedAtTime"] as? Bool ?? false,
                    fulfilledDate: fulfilled.isEmpty ? nil : DateOnly.fromIso(fulfilled),
                    optedForRaffle: line["optedForRaffle"] as? Bool ?? false,
                    repeatFeePaid: line["feePaid"] as? Bool ?? true
                )
            }
            .sorted { $0.patchName < $1.patchName }
            guard !patches.isEmpty else { return nil }
            return RestoredAward(
                playerNumber: first["playerNumber"] as? String ?? "",
                division: first["division"] as? String ?? "",
                dateEarned: dateEarned,
                lines: patches
            )
        }
        .sorted { lhs, rhs in
            if lhs.dateEarned != rhs.dateEarned { return lhs.dateEarned < rhs.dateEarned }
            if lhs.playerNumber != rhs.playerNumber { return lhs.playerNumber < rhs.playerNumber }
            return lhs.division < rhs.division
        }
    }
}
