package com.spades.game.core.state

import com.spades.game.core.profile.ActiveSession

/**
 * Serializable snapshot of an active match (in BIDDING, PLAYING, or ROUND_ENDED)
 * so mid-hand state survives accidental app closure or OS process death.
 */
data class SavedMatchSnapshot(
    val sessionOwnerId: String?,
    val gameState: SpadesGameState,
    val hasRevealedHandForBidding: Boolean = false,
    val gameSpeedName: String = "SLOW",
    val matchNilAttempted: Int = 0,
    val matchNilMade: Int = 0,
    val matchMoonShots: Int = 0,
    val matchTramClaims: Int = 0,
    val matchBagsAccumulated: Int = 0,
    val lastCapturedRound: Int = 0,
    val matchRecorded: Boolean = false,
    val savedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun belongsTo(session: ActiveSession): Boolean {
        return when (session) {
            is ActiveSession.SignedIn -> sessionOwnerId == session.profile.id
            is ActiveSession.Guest -> sessionOwnerId == null
        }
    }

    val isResumable: Boolean
        get() = gameState.phase == GamePhase.BIDDING ||
            gameState.phase == GamePhase.PLAYING ||
            gameState.phase == GamePhase.ROUND_ENDED
}

/**
 * Persistence contract for saving and restoring interrupted Spades matches.
 */
interface MatchStateRepository {
    fun saveMatch(snapshot: SavedMatchSnapshot)
    fun loadMatchForSession(session: ActiveSession): SavedMatchSnapshot?
    fun clearMatchForSession(session: ActiveSession)
    fun clearAllMatches()
}

/**
 * Pure Kotlin in-memory implementation of [MatchStateRepository] for unit tests.
 */
class InMemoryMatchStateRepository : MatchStateRepository {
    private val savedByOwnerKey = mutableMapOf<String, SavedMatchSnapshot>()

    override fun saveMatch(snapshot: SavedMatchSnapshot) {
        if (!snapshot.isResumable) {
            savedByOwnerKey.remove(ownerKey(snapshot.sessionOwnerId))
            return
        }
        savedByOwnerKey[ownerKey(snapshot.sessionOwnerId)] = snapshot
    }

    override fun loadMatchForSession(session: ActiveSession): SavedMatchSnapshot? {
        val ownerId = (session as? ActiveSession.SignedIn)?.profile?.id
        return savedByOwnerKey[ownerKey(ownerId)]?.takeIf { it.isResumable }
    }

    override fun clearMatchForSession(session: ActiveSession) {
        val ownerId = (session as? ActiveSession.SignedIn)?.profile?.id
        savedByOwnerKey.remove(ownerKey(ownerId))
    }

    override fun clearAllMatches() {
        savedByOwnerKey.clear()
    }

    private fun ownerKey(ownerId: String?): String = ownerId ?: "__GUEST__"
}
