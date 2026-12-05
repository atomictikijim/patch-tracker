import Foundation
import SwiftData

/// The repeat-patch $1 fee rule the award form and the Patches list share. A repeat is a patch a
/// player already earned earlier in the same session and division: the first is free, every later one
/// costs the player $1, and a repeat cannot be marked awarded until the rep records that the $1 was
/// collected. The list's computation moved here so the form can never disagree with it.
enum RepeatRules {
    static let feeRequired = "Collect the $1 before awarding this patch."

    /// Key that defines a repeat award: same player + patch type + session + division. The earliest
    /// line per key is the first award; every later one is a repeat. Division is part of the key so
    /// the same patch in a different division counts as a fresh first award.
    struct RepeatKey: Hashable {
        let player: PersistentIdentifier?
        let patch: PersistentIdentifier?
        let session: PersistentIdentifier?
        let division: String
    }

    /// One unsaved patch card in the award form. `patch` is nil until a patch type is picked.
    struct DraftLineKey {
        let player: PersistentIdentifier?
        let session: PersistentIdentifier?
        let division: String
        let patch: PersistentIdentifier?
        let dateEarned: Date
    }

    private static func key(of line: PatchAwardLine) -> RepeatKey {
        RepeatKey(
            player: line.event?.player?.persistentModelID,
            patch: line.patchType?.persistentModelID,
            session: line.event?.session?.persistentModelID,
            division: line.event?.division ?? ""
        )
    }

    private static func key(of draft: DraftLineKey) -> RepeatKey {
        RepeatKey(
            player: draft.player,
            patch: draft.patch,
            session: draft.session,
            division: draft.division
        )
    }

    /// An owed patch carried in from a prior session: it was earned then, not in the session it now
    /// lives in, so it neither flags as a repeat nor makes a draft a repeat.
    private static func isCarriedOver(_ line: PatchAwardLine) -> Bool {
        guard let event = line.event, let session = event.session else { return false }
        return event.dateEarned < session.createdDate
    }

    /// The repeats among `lines`: every line after the first of its key, ordered by its event's earned
    /// date with the input order breaking ties (the list hands in its date-sorted events, then their
    /// lines in order).
    static func repeatLineIDs(in lines: [PatchAwardLine]) -> Set<PersistentIdentifier> {
        let ordered = lines.filter { !isCarriedOver($0) }.enumerated()
            .sorted { a, b in
                let left = a.element.event?.dateEarned ?? .distantPast
                let right = b.element.event?.dateEarned ?? .distantPast
                if left != right { return left < right }
                return a.offset < b.offset
            }
            .map(\.element)
        let grouped = Dictionary(grouping: ordered, by: key(of:))
        var result = Set<PersistentIdentifier>()
        for (_, group) in grouped { result.formUnion(group.dropFirst().map(\.persistentModelID)) }
        return result
    }

    /// The indices of `drafts` (in form order) that are repeats against the saved `saved` lines.
    /// `editedEventID` is the event being edited: its own saved lines are ignored, because the form
    /// re-inserts them on save, so they are not "other" awards. A draft is a repeat when an earlier
    /// entry — an earlier draft, or a saved line that does not sort after it (a saved line on the same
    /// earned date counts first) — shares its key.
    static func draftRepeatIndices(
        saved: [PatchAwardLine],
        drafts: [DraftLineKey],
        editedEventID: PersistentIdentifier?
    ) -> Set<Int> {
        let savedByKey = Dictionary(
            grouping: saved.filter { $0.event?.persistentModelID != editedEventID && !isCarriedOver($0) },
            by: key(of:)
        )
        var seen = Set<RepeatKey>()
        var repeats = Set<Int>()
        for (index, draft) in drafts.enumerated() {
            // A card with no patch picked yet is never a repeat of another blank card.
            guard draft.patch != nil else { continue }
            let draftKey = key(of: draft)
            let matchesSaved = (savedByKey[draftKey] ?? []).contains { line in
                (line.event?.dateEarned ?? .distantPast) <= draft.dateEarned
            }
            if seen.contains(draftKey) || matchesSaved { repeats.insert(index) }
            seen.insert(draftKey)
        }
        return repeats
    }

    /// Whether a repeat may be marked awarded: only once the $1 is collected. A first award always may.
    static func mayMarkAwarded(isRepeat: Bool, repeatFeePaid: Bool) -> Bool {
        !isRepeat || repeatFeePaid
    }

    /// Whether the repeat's $1 belongs on this card at all: only when the patch is actually taken. A
    /// player who took the raffle *instead of* the patch receives nothing, so that repeat is free —
    /// but entering the raffle as well as taking the patch does not waive the fee.
    static func feeShown(isRepeat: Bool, raffleInsteadOfPatch: Bool) -> Bool {
        isRepeat && !raffleInsteadOfPatch
    }

    /// Whether the list offers **Collect $1** on this line: an unpaid repeat that owes the fee. An
    /// outstanding line is not required — an awarded repeat whose $1 is uncollected must be settlable
    /// from the list too.
    static func shouldOfferCollect(isRepeat: Bool, repeatFeePaid: Bool, raffleInsteadOfPatch: Bool) -> Bool {
        feeShown(isRepeat: isRepeat, raffleInsteadOfPatch: raffleInsteadOfPatch) && !repeatFeePaid
    }

    /// Whether the list shows the quiet **Paid** mark: a repeat whose $1 was collected.
    static func showsPaidMark(isRepeat: Bool, repeatFeePaid: Bool, raffleInsteadOfPatch: Bool) -> Bool {
        feeShown(isRepeat: isRepeat, raffleInsteadOfPatch: raffleInsteadOfPatch) && repeatFeePaid
    }
}
