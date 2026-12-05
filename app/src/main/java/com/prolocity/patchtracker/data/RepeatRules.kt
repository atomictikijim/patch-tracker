package com.prolocity.patchtracker.data

import java.time.LocalDate

/**
 * The repeat-patch fee rule the award form and the Patches list share.
 *
 * A repeat is a patch a player already earned earlier in the same session and division: the earliest
 * line per (player, patch type, session, division) is the free first award, and every later one costs
 * the player $1. [repeatLineIds] is the list's existing computation, moved here so the list and the
 * form can never disagree; [draftRepeatIndices] applies the same rule to the unsaved cards of the
 * award form.
 *
 * Owed patches carried in from a prior session are excluded from the list's rule: they were earned
 * then, not in the session they now live in.
 */
object RepeatRules {
    const val FEE_REQUIRED = "Collect the $1 before awarding this patch."

    /** One unsaved patch card in the award form. [patchTypeId] is null until a patch is picked. */
    data class DraftLineKey(
        val playerId: Long?,
        val sessionId: Long?,
        val division: String?,
        val patchTypeId: Long?,
        val dateEarned: LocalDate
    )

    private data class Key(
        val playerId: Long,
        val patchTypeId: Long,
        val sessionId: Long,
        val division: String
    )

    private fun keyOf(line: PatchAwardLineDetails) =
        Key(line.playerId, line.patchTypeId, line.sessionId, line.division)

    private fun keyOf(draft: DraftLineKey) =
        Key(
            playerId = draft.playerId ?: -1,
            patchTypeId = draft.patchTypeId ?: -1,
            sessionId = draft.sessionId ?: -1,
            division = draft.division.orEmpty()
        )

    /** The ids of [lines] that are repeats: every line after the first of its key. */
    fun repeatLineIds(lines: List<PatchAwardLineDetails>): Set<Long> =
        lines
            .filterNot { it.isCarriedOver }
            .groupBy(::keyOf)
            .flatMap { (_, group) ->
                group
                    .sortedWith(compareBy({ it.dateEarned }, { it.eventId }, { it.lineId }))
                    .drop(1)
                    .map { it.lineId }
            }
            .toSet()

    /**
     * Whether the repeat's $1 belongs on this card at all: only when the patch is actually taken. A
     * player who took the raffle *instead of* the patch receives nothing, so that repeat is free — but
     * entering the raffle as well as taking the patch does not waive the fee.
     */
    fun feeShown(repeat: Boolean, raffleInsteadOfPatch: Boolean): Boolean = repeat && !raffleInsteadOfPatch

    /**
     * The indices of [drafts] (in form order) that are repeats against the saved [saved] lines.
     *
     * The event being edited is passed as [editedEventId] and its own saved lines are ignored: the
     * form re-inserts them on save, so they are not "other" awards. A draft is a repeat when an
     * earlier entry — an earlier draft, or a saved line that does not sort after it — shares its key.
     * A saved line on the draft's own earned date counts before the draft, since a draft sorts after
     * every saved line tied on the date; tied drafts count in form order.
     */
    fun draftRepeatIndices(
        saved: List<PatchAwardLineDetails>,
        drafts: List<DraftLineKey>,
        editedEventId: Long?
    ): Set<Int> {
        val savedByKey = saved
            .filterNot { it.isCarriedOver || it.eventId == editedEventId }
            .groupBy(::keyOf)
        val seen = mutableSetOf<Key>()
        val repeats = mutableSetOf<Int>()
        drafts.forEachIndexed { index, draft ->
            // A card with no patch picked yet is never a repeat of another blank card.
            if (draft.patchTypeId == null) return@forEachIndexed
            val key = keyOf(draft)
            val matchesSaved = savedByKey[key].orEmpty().any { it.dateEarned <= draft.dateEarned }
            if (key in seen || matchesSaved) repeats += index
            seen += key
        }
        return repeats
    }

    /** Whether a repeat may be marked awarded: only once the $1 is collected. A first award always may. */
    fun mayMarkAwarded(repeat: Boolean, repeatFeePaid: Boolean): Boolean = !repeat || repeatFeePaid

    /**
     * Whether the list offers **Collect $1** on this line: an unpaid repeat that owes the fee. An
     * outstanding line is not required — an awarded repeat whose $1 is uncollected must be settlable
     * from the list too.
     */
    fun shouldOfferCollect(repeat: Boolean, repeatFeePaid: Boolean, raffleInsteadOfPatch: Boolean): Boolean =
        feeShown(repeat, raffleInsteadOfPatch) && !repeatFeePaid

    /** Whether the list shows the quiet **Paid** mark: a repeat whose $1 was collected. */
    fun showsPaidMark(repeat: Boolean, repeatFeePaid: Boolean, raffleInsteadOfPatch: Boolean): Boolean =
        feeShown(repeat, raffleInsteadOfPatch) && repeatFeePaid
}
