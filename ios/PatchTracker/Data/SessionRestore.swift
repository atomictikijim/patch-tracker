import Foundation
import SwiftData

/// Inserts a restore's sessions into the store — the only SwiftData part of a restore.
///
/// Add-only: a session the phone already has never reaches this (`RestorePlan` skipped it), so
/// nothing local is replaced, merged into or deleted. A player the sheet has never named comes
/// back named by its roster number, never an invented name; a patch type comes back by name, and
/// an unknown one becomes an ordinary custom type.
@MainActor
enum SessionRestore {
    /// Applies the plan and saves once, returning how many sessions it added.
    @discardableResult
    static func apply(_ plan: RestorePlanResult, context: ModelContext) -> Int {
        guard !plan.sessions.isEmpty else { return 0 }

        let existingPlayers = (try? context.fetch(FetchDescriptor<Player>())) ?? []
        var playersByNumber = [String: Player]()
        for player in existingPlayers {
            playersByNumber[player.playerNumber] = player
        }
        var typesByName = [String: PatchType]()
        for type in (try? context.fetch(FetchDescriptor<PatchType>())) ?? [] {
            typesByName[type.name.lowercased()] = type
        }
        let hasCurrent = ((try? context.fetch(FetchDescriptor<Session>())) ?? []).contains {
            $0.isCurrent
        }

        var inserted = 0
        for (index, restored) in plan.sessions.enumerated() {
            let session = Session(
                name: restored.name,
                createdDate: restored.createdDate,
                // The newest restored session becomes current only when the phone has none: a
                // rep who already started a session after the loss keeps it current.
                isCurrent: !hasCurrent && index == plan.sessions.count - 1,
                syncId: restored.syncId
            )
            context.insert(session)
            inserted += 1

            for award in restored.awards {
                let player: Player
                if let existing = playersByNumber[award.playerNumber] {
                    player = existing
                } else {
                    let created = Player(name: award.playerNumber, playerNumber: award.playerNumber)
                    context.insert(created)
                    playersByNumber[award.playerNumber] = created
                    player = created
                }

                let event = PatchAwardEvent(
                    division: award.division,
                    dateEarned: award.dateEarned,
                    player: player,
                    session: session
                )
                context.insert(event)

                for line in award.lines {
                    let type: PatchType
                    if let existing = typesByName[line.patchName.lowercased()] {
                        type = existing
                    } else {
                        let created = PatchType(name: line.patchName)
                        context.insert(created)
                        typesByName[line.patchName.lowercased()] = created
                        type = created
                    }
                    context.insert(PatchAwardLine(
                        awardedAtTime: line.awardedAtTime,
                        fulfilledDate: line.fulfilledDate,
                        optedForRaffle: line.optedForRaffle,
                        // `syncedAt` stays nil: a restored line is unsynced, so the replacement
                        // phone can send the session again.
                        syncedAt: nil,
                        repeatFeePaid: line.repeatFeePaid,
                        event: event,
                        patchType: type
                    ))
                }
            }
        }
        try? context.save()
        return inserted
    }
}
