package com.spades.game.core.ai

import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Trick
import com.spades.game.core.profile.PartnerPlaystyleModel

data class AiPlayContext(
    val myPosition: PlayerPosition,
    val bids: Map<PlayerPosition, Bid>,
    val tricksWon: Map<PlayerPosition, Int>,
    val spadesBroken: Boolean,
    val completedTricks: List<Trick> = emptyList(),
    val gameMode: GameMode = GameMode.STANDARD,
    val difficulty: AiDifficulty = AiDifficulty.HARD,
    val partnerModel: PartnerPlaystyleModel? = null,
    val jokerMode: JokerMode = JokerMode.NONE,
    val teamCumulativeBags: Int = 0
) {
    val partnerPosition: PlayerPosition get() = myPosition.partner
    val myBid: Bid? get() = bids[myPosition]
    val partnerBid: Bid? get() = if (gameMode.isCutthroat) null else bids[partnerPosition]

    val isMyBidNil: Boolean
        get() = myBid is Bid.Nil || myBid is Bid.BlindNil

    val isPartnerNil: Boolean
        get() = !gameMode.isCutthroat && (partnerBid is Bid.Nil || partnerBid is Bid.BlindNil)

    val isPartnerBlindNil: Boolean
        get() = !gameMode.isCutthroat && partnerBid is Bid.BlindNil

    val myTricksWon: Int get() = tricksWon[myPosition] ?: 0
    val partnerTricksWon: Int get() = if (gameMode.isCutthroat) 0 else (tricksWon[partnerPosition] ?: 0)
    val teamTricksWon: Int get() = myTricksWon + partnerTricksWon

    val teamContractBid: Int
        get() {
            var total = 0
            val b1 = myBid
            if (b1 is Bid.Regular) total += b1.tricks
            if (!gameMode.isCutthroat) {
                val b2 = partnerBid
                if (b2 is Bid.Regular) total += b2.tricks
            }
            return total
        }

    val isTeamContractMet: Boolean
        get() = teamContractBid > 0 && teamTricksWon >= teamContractBid

    val teamContractRemaining: Int
        get() = (teamContractBid - teamTricksWon).coerceAtLeast(0)
}

interface SpadesAi {
    /**
     * Decides the bid for the given [hand] and position.
     */
    fun decideBid(
        hand: List<Card>,
        position: PlayerPosition,
        existingBids: Map<PlayerPosition, Bid>,
        gameMode: GameMode = GameMode.STANDARD,
        partnerModel: PartnerPlaystyleModel? = null,
        jokerMode: JokerMode = JokerMode.NONE
    ): Bid

    /**
     * Chooses the best card to play from [legalCards] according to game strategy.
     */
    fun selectPlay(
        hand: List<Card>,
        trick: Trick,
        legalCards: List<Card>,
        context: AiPlayContext
    ): Card
}
