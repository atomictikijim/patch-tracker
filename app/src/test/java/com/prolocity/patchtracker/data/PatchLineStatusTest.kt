package com.prolocity.patchtracker.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

// The Mini Mania raffle is an add-on: the same patch line can be handed over AND raffled. Only the
// player who took the raffle instead of the patch gets the raffle status, which is what makes the line
// resolved (cleared on finalize) rather than carried forward as owed.
class PatchLineStatusTest {

    private val day = LocalDate.of(2026, 12, 5)

    @Test
    fun aPatchTakenAndRaffledIsStillAwarded() {
        assertEquals(
            PatchLineStatus.AWARDED,
            patchLineStatus(awardedAtTime = true, fulfilledDate = null, optedForRaffle = true)
        )
    }

    @Test
    fun aPatchFulfilledLaterAndRaffledIsAwarded() {
        assertEquals(
            PatchLineStatus.AWARDED,
            patchLineStatus(awardedAtTime = false, fulfilledDate = day, optedForRaffle = true)
        )
    }

    @Test
    fun theRaffleInsteadOfThePatchIsTheRaffleStatusAndIsNotOutstanding() {
        val status = patchLineStatus(awardedAtTime = false, fulfilledDate = null, optedForRaffle = true)
        assertEquals(PatchLineStatus.RAFFLE, status)
        val line = PatchAwardLine(eventId = 1, patchTypeId = 2, awardedAtTime = false, optedForRaffle = true)
        assertEquals(PatchLineStatus.RAFFLE, line.status)
        assertEquals(false, line.isOutstanding)
    }

    @Test
    fun anUntouchedPatchIsStillOwedAndARaffleMarkOnItIsNotOne() {
        val plain = PatchAwardLine(eventId = 1, patchTypeId = 2, awardedAtTime = false)
        assertEquals(PatchLineStatus.OWED, plain.status)
        assertEquals(true, plain.isOutstanding)
        // The awarded line that also entered the raffle is not outstanding either.
        val awardedAndRaffled = PatchAwardLine(eventId = 1, patchTypeId = 2, awardedAtTime = true, optedForRaffle = true)
        assertEquals(false, awardedAndRaffled.isOutstanding)
    }
}
