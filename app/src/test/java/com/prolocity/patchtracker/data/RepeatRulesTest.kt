package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// The $1 repeat fee changes which cards a rep may record as awarded, and the list and the award form
// must agree about which card is a repeat. The rule lives here so a JVM test can pin it, rather than
// inline in Compose where nothing can.
class RepeatRulesTest {

    private fun line(
        id: Long,
        player: Long = 7,
        patch: Long = 9,
        session: Long = 3,
        division: String = "012",
        dateEarned: LocalDate = LocalDate.of(2026, 12, 1),
        eventId: Long = id,
        carried: Boolean = false
    ) = PatchAwardLineDetails(
        lineId = id,
        eventId = eventId,
        playerId = player,
        playerName = "Dana",
        playerNumber = "12345",
        sessionId = session,
        sessionName = "Fall 2026",
        sessionCreatedDate = if (carried) dateEarned.plusDays(1) else dateEarned.minusDays(5),
        sessionFinalized = false,
        division = division,
        dateEarned = dateEarned,
        photoPath = null,
        patchTypeId = patch,
        patchName = "Mini Slam",
        patchIconKey = null,
        patchBadgeText = null,
        patchImagePath = null,
        awardedAtTime = true,
        fulfilledDate = null,
        optedForRaffle = false,
        syncedAt = null,
        repeatFeePaid = false
    )

    private fun draft(
        player: Long? = 7,
        session: Long? = 3,
        division: String? = "012",
        patch: Long? = 9,
        dateEarned: LocalDate = LocalDate.of(2026, 12, 1)
    ) = RepeatRules.DraftLineKey(player, session, division, patch, dateEarned)

    @Test
    fun theFirstAwardOfAPatchIsFreeAndLaterOnesAreRepeats() {
        val first = line(1, dateEarned = LocalDate.of(2026, 12, 1))
        val second = line(2, dateEarned = LocalDate.of(2026, 12, 2))
        val laterEvent = line(3, dateEarned = LocalDate.of(2026, 12, 2), eventId = 9)
        val differentPatch = line(4, patch = 10)
        val otherDivision = line(5, division = "034")
        assertEquals(
            setOf(2L, 3L),
            RepeatRules.repeatLineIds(listOf(first, second, laterEvent, differentPatch, otherDivision))
        )
    }

    @Test
    fun aCarriedOwedLineIsNeverARepeat() {
        val first = line(1)
        val carried = line(2, dateEarned = LocalDate.of(2026, 11, 1), carried = true)
        assertEquals(emptySet<Long>(), RepeatRules.repeatLineIds(listOf(first, carried)))
    }

    @Test
    fun aSecondIdenticalDraftCardIsARepeatAndTheFirstIsNot() {
        assertEquals(
            setOf(1),
            RepeatRules.draftRepeatIndices(emptyList(), listOf(draft(), draft()), editedEventId = null)
        )
    }

    @Test
    fun aDraftMatchingASavedLineIsARepeatAndADifferentPatchIsNot() {
        val saved = line(1)
        val same = draft(dateEarned = LocalDate.of(2026, 12, 2))
        val different = draft(patch = 10, dateEarned = LocalDate.of(2026, 12, 2))
        assertEquals(
            setOf(0),
            RepeatRules.draftRepeatIndices(listOf(saved), listOf(same, different), editedEventId = null)
        )
    }

    @Test
    fun editingAnEventsOwnFirstAwardIsNotARepeat() {
        // Editing an entry re-inserts its own lines on save, so they are not "other" awards: only a
        // second card of the same patch is a repeat.
        val own = line(1, eventId = 5)
        assertEquals(
            emptySet<Int>(),
            RepeatRules.draftRepeatIndices(
                listOf(own),
                listOf(draft(dateEarned = LocalDate.of(2026, 12, 2))),
                editedEventId = 5
            )
        )
    }

    @Test
    fun aSavedLineOnTheDraftsDateCountsBeforeTheDraftAndAnEarlierDraftCountsToo() {
        val savedSameDate = line(1, dateEarned = LocalDate.of(2026, 12, 1))
        assertEquals(
            setOf(0),
            RepeatRules.draftRepeatIndices(
                listOf(savedSameDate),
                listOf(draft(dateEarned = LocalDate.of(2026, 12, 1))),
                editedEventId = null
            )
        )
        assertEquals(
            setOf(1),
            RepeatRules.draftRepeatIndices(
                emptyList(),
                listOf(draft(), draft(dateEarned = LocalDate.of(2026, 12, 3))),
                editedEventId = null
            )
        )
    }

    @Test
    fun anUnpaidRepeatCannotBeMarkedAwardedAndARaffleIsExempt() {
        assertFalse(RepeatRules.mayMarkAwarded(repeat = true, repeatFeePaid = false))
        assertTrue(RepeatRules.mayMarkAwarded(repeat = true, repeatFeePaid = true))
        assertTrue(RepeatRules.mayMarkAwarded(repeat = false, repeatFeePaid = false))
    }

    @Test
    fun aRepeatTakenInsteadOfTheRaffleShowsNoFee() {
        // The player who takes the raffle instead of the patch is receiving nothing, so there is no $1.
        assertFalse(RepeatRules.feeShown(repeat = true, raffleInsteadOfPatch = true))
        assertTrue(RepeatRules.feeShown(repeat = true, raffleInsteadOfPatch = false))
        assertFalse(RepeatRules.feeShown(repeat = false, raffleInsteadOfPatch = false))
    }

    @Test
    fun anAwardedRepeatThatAlsoEnteredTheRaffleStillOwesItsFee() {
        // The raffle is an add-on: taking the patch as well means the repeat's $1 is still due.
        val takenAndRaffled = RepeatRules.feeShown(repeat = true, raffleInsteadOfPatch = false)
        assertTrue(takenAndRaffled)
        assertFalse(RepeatRules.mayMarkAwarded(takenAndRaffled, repeatFeePaid = false))
        assertTrue(RepeatRules.shouldOfferCollect(repeat = true, repeatFeePaid = false, raffleInsteadOfPatch = false))
    }

    @Test
    fun twoBlankDraftCardsAreNeverRepeats() {
        assertEquals(
            emptySet<Int>(),
            RepeatRules.draftRepeatIndices(
                emptyList(),
                listOf(draft(patch = null), draft(patch = null)),
                editedEventId = null
            )
        )
    }

    @Test
    fun aCarriedOwedSavedLineNeverMakesADraftARepeat() {
        val carried = line(1, dateEarned = LocalDate.of(2026, 11, 1), carried = true)
        assertEquals(
            emptySet<Int>(),
            RepeatRules.draftRepeatIndices(
                listOf(carried),
                listOf(draft(dateEarned = LocalDate.of(2026, 12, 2))),
                editedEventId = null
            )
        )
    }

    @Test
    fun aSavedLineInAnotherDivisionNeverMakesADraftARepeat() {
        val otherDivision = line(1, division = "034")
        assertEquals(
            emptySet<Int>(),
            RepeatRules.draftRepeatIndices(
                listOf(otherDivision),
                listOf(draft()),
                editedEventId = null
            )
        )
    }

    @Test
    fun anUnpaidRepeatOffersCollectEvenWhenItIsAwardedAndAPaidOrRaffleOneDoesNot() {
        // An awarded repeat whose $1 is uncollected must be settlable from the list, and a raffle repeat
        // owes no fee at all.
        assertTrue(RepeatRules.shouldOfferCollect(repeat = true, repeatFeePaid = false, raffleInsteadOfPatch = false))
        assertFalse(RepeatRules.shouldOfferCollect(repeat = true, repeatFeePaid = true, raffleInsteadOfPatch = false))
        assertFalse(RepeatRules.shouldOfferCollect(repeat = true, repeatFeePaid = false, raffleInsteadOfPatch = true))
        assertFalse(RepeatRules.shouldOfferCollect(repeat = false, repeatFeePaid = false, raffleInsteadOfPatch = false))
    }

    @Test
    fun aPaidRepeatShowsTheQuietPaidMarkAndARaffleOrFirstOneDoesNot() {
        assertTrue(RepeatRules.showsPaidMark(repeat = true, repeatFeePaid = true, raffleInsteadOfPatch = false))
        assertFalse(RepeatRules.showsPaidMark(repeat = true, repeatFeePaid = false, raffleInsteadOfPatch = false))
        assertFalse(RepeatRules.showsPaidMark(repeat = true, repeatFeePaid = true, raffleInsteadOfPatch = true))
        assertFalse(RepeatRules.showsPaidMark(repeat = false, repeatFeePaid = true, raffleInsteadOfPatch = false))
    }

    @Test
    fun anAwardedUnpaidRepeatCannotBeSavedWhileARaffleOrPaidRepeatCan() {
        // The save re-checks the same rule the picker enforces, so unticking the fee after picking
        // Awarded cannot store an awarded unpaid repeat.
        assertFalse(RepeatRules.mayMarkAwarded(RepeatRules.feeShown(true, raffleInsteadOfPatch = false), repeatFeePaid = false))
        assertTrue(RepeatRules.mayMarkAwarded(RepeatRules.feeShown(true, raffleInsteadOfPatch = false), repeatFeePaid = true))
        assertTrue(RepeatRules.mayMarkAwarded(RepeatRules.feeShown(true, raffleInsteadOfPatch = true), repeatFeePaid = false))
    }
}
