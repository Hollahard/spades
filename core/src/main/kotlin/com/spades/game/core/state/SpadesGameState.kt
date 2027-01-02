package com.spades.game.core.state

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.model.Bid
import com.spades.game.core.model.BotNameProvider
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Team
import com.spades.game.core.model.Trick
import com.spades.game.core.profile.PartnerPlaystyleModel
import com.spades.game.core.rules.PlayerRoundScore
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.rules.TeamRoundScore

enum class GamePhase {
    DEALING,
    BIDDING,
    PLAYING,
    ROUND_ENDED,
    GAME_OVER
}

enum class MatchPlayMode(val displayName: String) {
    SOLO_AI("Solo vs Bots"),
    LOCAL_MULTIPLAYER("Local Multiplayer"),
    ONLINE_MULTIPLAYER("Online Multiplayer");

    val isMultiplayer: Boolean get() = this != SOLO_AI
}

data class SpadesGameState(
    val gameMode: GameMode = GameMode.STANDARD,
    val jokerMode: JokerMode = JokerMode.NONE,
    val cutthroatBagLimit: Int = ScoreCalculator.BAG_PENALTY_THRESHOLD,
    val aiDifficulty: AiDifficulty = AiDifficulty.HARD,
    val targetWinningScore: Int = ScoreCalculator.WINNING_SCORE,
    val matchPlayMode: MatchPlayMode = MatchPlayMode.SOLO_AI,
    val turnTimerEnabledInSolo: Boolean = false,
    val turnTimerDurationSeconds: Int = 18,
    val biddingTimerDurationSeconds: Int = 33,
    val allowNil: Boolean = true,
    val allowBlindNil: Boolean = true,
    val bagPenaltyEnabled: Boolean = true,
    val firstHandBostonEnabled: Boolean = true,
    val roundNumber: Int = 1,
    val phase: GamePhase = GamePhase.DEALING,
    val dealer: PlayerPosition = PlayerPosition.WEST,
    val currentTurn: PlayerPosition = PlayerPosition.SOUTH,
    val hands: Map<PlayerPosition, List<Card>> = emptyMap(),
    val bids: Map<PlayerPosition, Bid> = emptyMap(),
    val currentTrick: Trick = Trick(1),
    val completedTricks: List<Trick> = emptyList(),
    val tricksWon: Map<PlayerPosition, Int> = PlayerPosition.entries.associateWith { 0 },
    val spadesBroken: Boolean = false,
    val teamScores: Map<Team, Int> = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
    val cumulativeBags: Map<Team, Int> = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
    val roundSummary: Map<Team, TeamRoundScore>? = null,
    val winningTeam: Team? = null,
    val playerScores: Map<PlayerPosition, Int> = PlayerPosition.entries.associateWith { 0 },
    val playerBags: Map<PlayerPosition, Int> = PlayerPosition.entries.associateWith { 0 },
    val cutthroatRoundSummary: Map<PlayerPosition, PlayerRoundScore>? = null,
    val winningPlayer: PlayerPosition? = null,
    val isFirstHandBoston: Boolean = false,
    val partnerModel: PartnerPlaystyleModel? = null,
    val hiddenHandCounts: Map<PlayerPosition, Int> = emptyMap(),
    val playerNames: Map<PlayerPosition, String> = mapOf(
        PlayerPosition.SOUTH to "You",
        PlayerPosition.NORTH to "Partner",
        PlayerPosition.WEST to "Left",
        PlayerPosition.EAST to "Right"
    )
) {
    val isCutthroat: Boolean get() = gameMode.isCutthroat
    val isBiddingComplete: Boolean get() = bids.size == 4
    val humanHand: List<Card> get() = hands[PlayerPosition.SOUTH] ?: emptyList()
    val isTurnTimerEffective: Boolean get() = matchPlayMode.isMultiplayer || turnTimerEnabledInSolo
    val activeTurnTimerSeconds: Int
        get() = if (phase == GamePhase.BIDDING) biddingTimerDurationSeconds else turnTimerDurationSeconds

    fun rawNameFor(position: PlayerPosition): String =
        playerNames[position] ?: position.displayName

    fun badgeNameFor(position: PlayerPosition): String =
        BotNameProvider.formatBadgeName(position, rawNameFor(position))

    fun cardCountFor(position: PlayerPosition): Int {
        val explicit = hands[position]?.size
        if (explicit != null && explicit > 0) return explicit
        return hiddenHandCounts[position] ?: 0
    }

    fun teamBidSummary(team: Team): String {
        val teamBids = team.members.mapNotNull { bids[it] }
        if (teamBids.isEmpty()) return "Bid: —"

        val regularTotal = teamBids.filterIsInstance<Bid.Regular>().sumOf { it.tricks }
        val nilCount = teamBids.count { it is Bid.Nil }
        val blindNilCount = teamBids.count { it is Bid.BlindNil }

        val parts = mutableListOf<String>()
        if (regularTotal > 0) parts += regularTotal.toString()
        if (nilCount > 0) parts += if (nilCount == 1) "Nil" else "${nilCount}×Nil"
        if (blindNilCount > 0) parts += if (blindNilCount == 1) "B.Nil" else "${blindNilCount}×B.Nil"

        val summary = parts.joinToString(" + ").ifEmpty { "0" }
        val suffix = if (teamBids.size < 2) " + ?" else ""
        return "Bid: $summary$suffix"
    }
}
