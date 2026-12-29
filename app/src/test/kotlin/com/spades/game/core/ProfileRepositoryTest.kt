package com.spades.game.core

import com.spades.game.core.profile.ActiveSession
import com.spades.game.core.profile.AuthProvider
import com.spades.game.core.profile.AuthResult
import com.spades.game.core.profile.InMemoryProfileRepository
import com.spades.game.core.profile.MatchResultRecord
import com.spades.game.core.profile.PartnerRoundObservation
import com.spades.game.core.profile.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryTest {

    @Test
    fun createProfile_enforcesValidUsernameAnd4DigitPin() {
        val repo = InMemoryProfileRepository()

        assertTrue(repo.createLocalProfile("A", "1234") is AuthResult.Failure)
        assertTrue(repo.createLocalProfile("Alex", "123") is AuthResult.Failure)
        assertTrue(repo.createLocalProfile("Alex", "abcd") is AuthResult.Failure)

        val created = repo.createLocalProfile("Alex", "1234")
        assertTrue(created is AuthResult.Success)
        val profile = (created as AuthResult.Success).profile
        assertEquals(AuthProvider.LOCAL_PIN, profile.authProvider)
        assertTrue(PinHasher.verifyPin("1234", profile.pinSalt, profile.pinHash))
        assertFalse(PinHasher.verifyPin("9999", profile.pinSalt, profile.pinHash))

        // Duplicate username (case-insensitive) fails
        assertTrue(repo.createLocalProfile("alex", "5678") is AuthResult.Failure)
    }

    @Test
    fun signInLocal_requiresMatching4DigitPin() {
        val repo = InMemoryProfileRepository()
        val profile = (repo.createLocalProfile("Hollahard", "4321") as AuthResult.Success).profile
        repo.signOutToGuest()
        assertTrue(repo.getActiveSession() is ActiveSession.Guest)

        val badLogin = repo.signInLocal(profile.id, "0000")
        assertTrue(badLogin is AuthResult.Failure)
        assertTrue(repo.getActiveSession() is ActiveSession.Guest)

        val goodLogin = repo.signInLocal(profile.id, "4321")
        assertTrue(goodLogin is AuthResult.Success)
        assertEquals("Hollahard", repo.getActiveSession().displayName)
    }

    @Test
    fun recordMatchResult_updatesProfileStatsOnlyWhenSignedIn() {
        val repo = InMemoryProfileRepository()

        // Guest games should not record profile stats
        repo.playAsGuest("GuestHero")
        assertNull(repo.recordMatchResult(MatchResultRecord(won = true, teamScore = 510, roundsPlayed = 5)))

        // Signed-in profile tracks wins, losses, streaks, and special feats
        repo.createLocalProfile("Champ", "2468")
        repo.recordMatchResult(
            MatchResultRecord(won = true, teamScore = 520, roundsPlayed = 6, nilAttempted = 1, nilMade = 1, tramClaims = 1)
        )
        repo.recordMatchResult(
            MatchResultRecord(won = true, teamScore = 540, roundsPlayed = 5, moonShotsMade = 1, bagsAccumulated = 4)
        )
        val afterLoss = repo.recordMatchResult(
            MatchResultRecord(won = false, teamScore = 410, roundsPlayed = 7, nilAttempted = 1, nilMade = 0)
        )!!

        val s = afterLoss.stats
        assertEquals(3, s.gamesPlayed)
        assertEquals(2, s.gamesWon)
        assertEquals(1, s.gamesLost)
        assertEquals(66, s.winRatePercent)
        assertEquals(0, s.currentWinStreak)
        assertEquals(2, s.bestWinStreak)
        assertEquals(540, s.highestMatchScore)
        assertEquals(18, s.roundsPlayed)
        assertEquals(2, s.nilBidsAttempted)
        assertEquals(1, s.nilBidsMade)
        assertEquals(1, s.moonShotsMade)
        assertEquals(1, s.tramClaims)
        assertEquals(4, s.totalBags)
    }

    @Test
    fun updatePartnerModel_adaptsSignedInOnly_andDeleteProfileWipesCompletely() {
        val repo = InMemoryProfileRepository()

        // Guest games must not record adaptive model observations
        repo.playAsGuest("GuestRunner")
        assertNull(repo.updatePartnerModel(PartnerRoundObservation(regularBid = 3, tricksWon = 5)))

        val created = (repo.createLocalProfile("Learner", "5566") as AuthResult.Success).profile
        assertEquals(0, created.partnerModel.roundsObserved)

        val afterUnderbidRound = repo.updatePartnerModel(
            PartnerRoundObservation(
                regularBid = 2,
                tricksWon = 4,
                bidNil = true,
                nilFailed = true,
                totalLeads = 4,
                aggressiveLeads = 3,
                spadeLeads = 2
            )
        )!!
        assertEquals(1, afterUnderbidRound.partnerModel.roundsObserved)
        assertEquals(0, afterUnderbidRound.partnerModel.matchesObserved)
        assertFalse(afterUnderbidRound.partnerModel.isActive)
        assertEquals(0, afterUnderbidRound.partnerModel.syncPercent)
        assertTrue(afterUnderbidRound.partnerModel.trickDeltaEma > 1.5)
        assertTrue(afterUnderbidRound.partnerModel.nilRiskEma > 0.55)
        assertTrue(afterUnderbidRound.partnerModel.aggressiveLeadEma > 0.5)

        // Wrong PIN does not delete
        assertFalse(repo.deleteProfile(created.id, "0000"))
        assertEquals(1, repo.listProfiles().size)

        // Correct PIN removes profile, stats, and learned AI model, returning session to Guest
        assertTrue(repo.deleteProfile(created.id, "5566"))
        assertTrue(repo.listProfiles().isEmpty())
        assertTrue(repo.getActiveSession() is ActiveSession.Guest)
    }
}
