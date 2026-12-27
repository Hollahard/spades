package com.spades.game.core.ai

import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Trick
import com.spades.game.core.profile.PartnerPlaystyleModel
import com.spades.game.core.rules.TrickResolver
import java.util.Random

class SmartHeuristicAi(
    private val random: Random = Random()
) : SpadesAi {

    override fun decideBid(
        hand: List<Card>,
        position: PlayerPosition,
        existingBids: Map<PlayerPosition, Bid>,
        gameMode: GameMode,
        partnerModel: PartnerPlaystyleModel?,
        jokerMode: JokerMode
    ): Bid {
        val spadesCount = hand.count { it.isSpade }
        val activePartnerModel = if (!gameMode.isCutthroat) {
            partnerModel?.takeIf { position == PlayerPosition.NORTH && it.roundsObserved > 0 }
        } else null
        val activeOpponentModel = if (!gameMode.isCutthroat) {
            partnerModel?.takeIf { position.team == com.spades.game.core.model.Team.EAST_WEST && it.roundsObserved > 0 }
        } else null

        return when (gameMode) {
            GameMode.MIRROR -> {
                if (spadesCount == 0) Bid.Nil else Bid.Regular(spadesCount)
            }
            GameMode.SUICIDE -> {
                val partnerBid = existingBids[position.partner]
                when (partnerBid) {
                    is Bid.Nil, is Bid.BlindNil -> {
                        // Partner is Nil -> bot must bid standard
                        evaluateStandardBid(hand, activePartnerModel, activeOpponentModel, jokerMode)
                    }
                    is Bid.Regular -> {
                        // Partner is regular -> bot must bid Nil
                        Bid.Nil
                    }
                    null -> {
                        // Partner hasn't bid -> bot bids Nil if hand qualifies, otherwise regular
                        if (canBidNil(hand, jokerMode)) Bid.Nil else evaluateStandardBid(hand, activePartnerModel, activeOpponentModel, jokerMode)
                    }
                }
            }
            GameMode.WHIZ -> {
                if (canBidNil(hand, jokerMode) || spadesCount == 0) {
                    Bid.Nil
                } else {
                    Bid.Regular(spadesCount)
                }
            }
            GameMode.STANDARD, GameMode.CUTTHROAT -> {
                if (canBidNil(hand, jokerMode)) {
                    Bid.Nil
                } else {
                    evaluateStandardBid(hand, activePartnerModel, activeOpponentModel, jokerMode)
                }
            }
        }
    }

    private fun evaluateStandardBid(
        hand: List<Card>,
        partnerModel: PartnerPlaystyleModel? = null,
        opponentModel: PartnerPlaystyleModel? = null,
        jokerMode: JokerMode = JokerMode.NONE
    ): Bid {
        var estimatedTricks = 0.0
        val spades = hand.filter { it.isSpade }

        // 1. High cards in side suits
        for (suit in Suit.entries.filter { !it.isSpade }) {
            val suitCards = hand.filter { it.suit == suit }
            val count = suitCards.size

            if (suitCards.any { it.rank == Rank.ACE }) {
                estimatedTricks += 1.0
            }
            if (suitCards.any { it.rank == Rank.KING }) {
                estimatedTricks += if (count >= 2) 0.8 else 0.4
            }
            if (suitCards.any { it.rank == Rank.QUEEN } && count >= 3) {
                estimatedTricks += 0.4
            }

            // Ruffing potential (void or singleton with spades in hand)
            if (spades.size >= 4) {
                if (count == 0) estimatedTricks += 0.6
                else if (count == 1) estimatedTricks += 0.3
            }
        }

        // 2. Jokers & High Spades (respecting Big/Little Jokers and 3rd Joker Deuce of Spades)
        if (spades.any { it.rank == Rank.BIG_JOKER }) estimatedTricks += 1.0
        if (spades.any { it.rank == Rank.LITTLE_JOKER }) estimatedTricks += 0.95
        if (jokerMode == JokerMode.THREE_JOKERS_DEUCE && spades.any { it.rank == Rank.TWO }) {
            estimatedTricks += 0.9
            if (spades.any { it.rank == Rank.ACE }) estimatedTricks += 0.85
        } else {
            if (spades.any { it.rank == Rank.ACE }) estimatedTricks += 1.0
        }
        if (spades.any { it.rank == Rank.KING }) estimatedTricks += 0.8
        if (spades.any { it.rank == Rank.QUEEN } && spades.size >= 2) estimatedTricks += 0.6

        // 3. Length in Spades (trump control)
        if (spades.size >= 4) {
            estimatedTricks += (spades.size - 3) * 0.7
        }

        // 4. Adaptive partner calibration (North learning from signed-in South's history)
        if (partnerModel != null && partnerModel.roundsObserved > 0) {
            val confidence = partnerModel.confidence
            estimatedTricks += (partnerModel.trickDeltaEma * 0.35 * confidence).coerceIn(-1.0, 1.0)
            if (partnerModel.aggressiveLeadEma >= 0.62) {
                estimatedTricks += 0.25 * confidence
            }
        }

        // 5. Adaptive opponent counter-bidding (East/West learning from signed-in South's habits)
        if (opponentModel != null && opponentModel.roundsObserved > 0) {
            val confidence = opponentModel.confidence
            if (opponentModel.trickDeltaEma >= 0.50) {
                estimatedTricks -= 0.30 * confidence
            }
            if (opponentModel.aggressiveLeadEma >= 0.62) {
                estimatedTricks -= 0.20 * confidence
            }
        }

        val bid = kotlin.math.round(estimatedTricks).toInt().coerceIn(1, 13)
        return Bid.Regular(bid)
    }

    private fun canBidNil(hand: List<Card>, jokerMode: JokerMode = JokerMode.NONE): Boolean {
        // Never bid Nil with Jokers, Aces, Kings, or promoted 2♠
        if (hand.any { it.isJoker || it.rank == Rank.ACE || it.rank == Rank.KING }) return false
        if (jokerMode == JokerMode.THREE_JOKERS_DEUCE && hand.any { it.isSpade && it.rank == Rank.TWO }) return false

        val spades = hand.filter { it.isSpade }
        if (spades.size > 3) return false
        if (spades.any { it.trumpStrength(jokerMode) > Rank.NINE.value }) return false

        // Queens must have at least 2 lower cards in the same suit for cover
        for (suit in Suit.entries) {
            val inSuit = hand.filter { it.suit == suit }
            if (inSuit.any { it.rank == Rank.QUEEN }) {
                val lowerInSuit = inSuit.filter { it.rank.value < Rank.QUEEN.value }
                if (lowerInSuit.size < 2) return false
            }
        }

        return true
    }

    override fun selectPlay(
        hand: List<Card>,
        trick: Trick,
        legalCards: List<Card>,
        context: AiPlayContext
    ): Card {
        require(legalCards.isNotEmpty()) { "AI has no legal cards to play" }
        if (legalCards.size == 1) return legalCards.first()

        // Hardwood Spades difficulty mechanic:
        // Easy: 45% optimal; Medium: 75% optimal; Hard: 100% optimal.
        // Never allow random plays to throw away a Nil contract when an NPC explicitly bid Nil.
        if (context.difficulty != AiDifficulty.HARD && !context.isMyBidNil) {
            val roll = random.nextDouble()
            if (roll > context.difficulty.optimalPlayProbability) {
                // Pick a random legal card representing suboptimal/human error
                return legalCards[random.nextInt(legalCards.size)]
            }
        }

        return if (trick.plays.isEmpty()) {
            selectLeadCard(hand, legalCards, context)
        } else {
            selectFollowCard(hand, trick, legalCards, context)
        }
    }

    private fun selectLeadCard(
        hand: List<Card>,
        legalCards: List<Card>,
        context: AiPlayContext
    ): Card {
        val jm = context.jokerMode
        // Scenario 0: This NPC itself bid Nil / Blind Nil -> must avoid winning any trick!
        if (context.isMyBidNil) {
            return selectNilLeadCard(legalCards, jm)
        }

        val activePartnerModel = if (!context.gameMode.isCutthroat) {
            context.partnerModel?.takeIf { context.myPosition == PlayerPosition.NORTH && it.roundsObserved > 0 }
        } else null
        val activeOpponentModel = if (!context.gameMode.isCutthroat) {
            context.partnerModel?.takeIf { context.myPosition.team == com.spades.game.core.model.Team.EAST_WEST && it.roundsObserved > 0 }
        } else null
        val southBid = context.bids[PlayerPosition.SOUTH]
        val isSouthNil = southBid is Bid.Nil || southBid is Bid.BlindNil

        // If partner bid Nil, protect partner dynamically based on learned Nil risk
        if (context.isPartnerNil) {
            val nonSpades = legalCards.filter { !it.isSpade }
            if (nonSpades.isNotEmpty()) {
                if (activePartnerModel != null && activePartnerModel.nilRiskEma >= 0.55) {
                    val safeAce = nonSpades.firstOrNull { it.rank == Rank.ACE }
                    if (safeAce != null) return safeAce
                }
                return nonSpades.minBy { it.rank.value }
            }
        }

        // Opponent counter-lead when South bid Nil: avoid cashing Aces and lead low to force South to take tricks
        if (activeOpponentModel != null && isSouthNil) {
            val nonSpades = legalCards.filter { !it.isSpade }
            if (nonSpades.isNotEmpty()) {
                return nonSpades.minBy { it.rank.value }
            }
            return legalCards.minBy { it.trumpStrength(jm) }
        }

        // If team/own contract is already reached, lead low cards to avoid sandbags
        if (context.isTeamContractMet) {
            return legalCards.minBy { it.trumpStrength(jm) }
        }

        // Opponent counter-lead against strong Spade controllers: lead Spades to draw South's trumps
        if (activeOpponentModel != null &&
            activeOpponentModel.confidence >= 0.2 &&
            activeOpponentModel.spadeControlEma >= 0.55 &&
            context.spadesBroken
        ) {
            val spades = legalCards.filter { it.isSpade }
            if (spades.isNotEmpty()) {
                return spades.minBy { it.rank.value }
            }
        }

        // Adaptive bag caution: if South consistently underbids (+bags) and only 1 trick remains, avoid cashing marginal Aces
        if (activePartnerModel != null &&
            activePartnerModel.confidence >= 0.2 &&
            activePartnerModel.trickDeltaEma >= 0.55 &&
            context.teamContractRemaining == 1
        ) {
            val nonSpades = legalCards.filter { !it.isSpade }
            if (nonSpades.isNotEmpty()) {
                return nonSpades.minBy { it.rank.value }
            }
        }

        // Standard offensive lead:
        // 1. Lead Aces in side suits for safe trick wins
        val sideAces = legalCards.filter { !it.isSpade && it.rank == Rank.ACE }
        if (sideAces.isNotEmpty()) return sideAces.first()

        // 2. Lead short side-suit to create a void for future trumping
        val nonSpades = legalCards.filter { !it.isSpade }
        if (nonSpades.isNotEmpty()) {
            val groupedBySuit = hand.filter { !it.isSpade }.groupBy { it.suit }
            val shortestSuit = groupedBySuit.minByOrNull { it.value.size }?.key
            val shortSuitCards = nonSpades.filter { it.suit == shortestSuit }
            if (shortSuitCards.isNotEmpty()) {
                return shortSuitCards.minBy { it.rank.value }
            }
            return nonSpades.minBy { it.rank.value }
        }

        // 3. Fallback: lowest legal card (spades)
        return legalCards.minBy { it.trumpStrength(jm) }
    }

    private fun selectFollowCard(
        hand: List<Card>,
        trick: Trick,
        legalCards: List<Card>,
        context: AiPlayContext
    ): Card {
        val jm = context.jokerMode
        val currentWinner = TrickResolver.resolveCurrentWinner(trick, jm)
        val isPartnerWinning = !context.gameMode.isCutthroat && currentWinner.player == context.partnerPosition

        // Scenario 0: This NPC itself bid Nil / Blind Nil -> actively avoid winning any trick!
        if (context.isMyBidNil) {
            return selectNilFollowCard(trick, legalCards, currentWinner.card, jm)
        }

        val activePartnerModel = if (!context.gameMode.isCutthroat) {
            context.partnerModel?.takeIf { context.myPosition == PlayerPosition.NORTH && it.roundsObserved > 0 }
        } else null
        val activeOpponentModel = if (!context.gameMode.isCutthroat) {
            context.partnerModel?.takeIf { context.myPosition.team == com.spades.game.core.model.Team.EAST_WEST && it.roundsObserved > 0 }
        } else null
        val southBid = context.bids[PlayerPosition.SOUTH]
        val isSouthNil = southBid is Bid.Nil || southBid is Bid.BlindNil

        // Scenario 1: Partner bid Nil
        if (context.isPartnerNil) {
            val useHeavyCover = activePartnerModel != null && activePartnerModel.nilRiskEma >= 0.55
            val winningCards = legalCards.filter { canBeat(it, currentWinner.card, trick.leadSuit!!, jm) }
            if (winningCards.isNotEmpty()) {
                return if (useHeavyCover) {
                    winningCards.maxBy { it.trumpStrength(jm) }
                } else {
                    winningCards.minBy { it.trumpStrength(jm) }
                }
            }
            return legalCards.minBy { it.trumpStrength(jm) }
        }

        // Scenario 1b: Opponent adaptive Nil-buster when South bid Nil/Blind Nil
        val leadSuit = trick.leadSuit!!
        val winningCards = legalCards.filter { canBeat(it, currentWinner.card, leadSuit, jm) }
        val losingCards = legalCards - winningCards.toSet()

        if (activeOpponentModel != null && isSouthNil) {
            if (currentWinner.player == PlayerPosition.SOUTH && losingCards.isNotEmpty()) {
                return losingCards.minBy { it.trumpStrength(jm) }
            }
            val southHasYetToPlay = trick.plays.none { it.player == PlayerPosition.SOUTH }
            if (southHasYetToPlay &&
                !currentWinner.card.isSpade &&
                currentWinner.card.rank.value < Rank.TEN.value &&
                losingCards.isNotEmpty()
            ) {
                return losingCards.minBy { it.trumpStrength(jm) }
            }
        }

        // Scenario 2: Partner is already winning the trick (and didn't bid Nil)
        if (isPartnerWinning) {
            return legalCards.minBy { it.trumpStrength(jm) }
        }

        // Scenario 3: Team/own contract is already met -> avoid sandbags!
        if (context.isTeamContractMet) {
            return legalCards.minBy { it.trumpStrength(jm) }
        }

        // Scenario 3b: Adaptive partner calibration (North vs South)
        if (activePartnerModel != null && activePartnerModel.confidence >= 0.2) {
            val partnerHasYetToPlay = trick.plays.none { it.player == context.partnerPosition }
            if (activePartnerModel.trickDeltaEma >= 0.55 &&
                context.teamContractRemaining <= 1 &&
                partnerHasYetToPlay &&
                losingCards.isNotEmpty()
            ) {
                return losingCards.minBy { it.trumpStrength(jm) }
            }

            if (activePartnerModel.trickDeltaEma <= -0.55 &&
                trick.plays.size < 3 &&
                winningCards.isNotEmpty()
            ) {
                return winningCards.filter { !it.isSpade }.maxByOrNull { it.rank.value }
                    ?: winningCards.minBy { it.trumpStrength(jm) }
            }
        }

        // Scenario 3c: Adaptive opponent counters (East/West vs South)
        if (activeOpponentModel != null && activeOpponentModel.confidence >= 0.2) {
            val southTeamRegularBid = listOf(PlayerPosition.SOUTH, PlayerPosition.NORTH)
                .mapNotNull { context.bids[it] as? Bid.Regular }
                .sumOf { it.tricks }
            val southTeamTricks = (context.tricksWon[PlayerPosition.SOUTH] ?: 0) +
                (context.tricksWon[PlayerPosition.NORTH] ?: 0)
            val southTeamMetContract = southTeamRegularBid > 0 && southTeamTricks >= southTeamRegularBid

            if (southTeamMetContract &&
                activeOpponentModel.trickDeltaEma >= 0.55 &&
                currentWinner.player.team == com.spades.game.core.model.Team.NORTH_SOUTH &&
                losingCards.isNotEmpty()
            ) {
                return losingCards.minBy { it.trumpStrength(jm) }
            }

            if (activeOpponentModel.aggressiveLeadEma < 0.45 &&
                trick.plays.size < 3 &&
                winningCards.isNotEmpty()
            ) {
                return winningCards.filter { !it.isSpade }.maxByOrNull { it.rank.value }
                    ?: winningCards.minBy { it.trumpStrength(jm) }
            }
        }

        // Scenario 4: Opponent is currently winning; try to win trick
        return if (winningCards.isNotEmpty()) {
            winningCards.minBy { it.trumpStrength(jm) }
        } else {
            legalCards.minBy { it.trumpStrength(jm) }
        }
    }

    private fun canBeat(
        candidate: Card,
        currentWinningCard: Card,
        leadSuit: Suit,
        jokerMode: JokerMode = JokerMode.NONE
    ): Boolean {
        return if (currentWinningCard.isSpade) {
            candidate.isSpade && candidate.trumpStrength(jokerMode) > currentWinningCard.trumpStrength(jokerMode)
        } else {
            if (candidate.isSpade) {
                true
            } else if (candidate.suit == leadSuit) {
                candidate.rank.value > currentWinningCard.rank.value
            } else {
                false
            }
        }
    }

    /**
     * Lead strategy when this NPC bid Nil: avoid leading Spades and play the lowest-rank
     * card available so opponents (or partner) take the trick.
     */
    private fun selectNilLeadCard(legalCards: List<Card>, jokerMode: JokerMode = JokerMode.NONE): Card {
        val nonSpades = legalCards.filter { !it.isSpade }
        val pool = nonSpades.ifEmpty { legalCards }
        return pool.minBy { it.trumpStrength(jokerMode) }
    }

    /**
     * Follow/slough strategy when this NPC bid Nil.
     */
    private fun selectNilFollowCard(
        trick: Trick,
        legalCards: List<Card>,
        currentWinningCard: Card,
        jokerMode: JokerMode = JokerMode.NONE
    ): Card {
        val leadSuit = trick.leadSuit!!
        val losingCards = legalCards.filter { !canBeat(it, currentWinningCard, leadSuit, jokerMode) }

        if (losingCards.isNotEmpty()) {
            val losingNonSpades = losingCards.filter { !it.isSpade }
            val pool = if (losingNonSpades.isNotEmpty() && currentWinningCard.isSpade.not()) {
                losingNonSpades
            } else {
                losingCards
            }
            return pool.maxBy { it.trumpStrength(jokerMode) }
        }

        return if (trick.plays.size < 3) {
            legalCards.minBy { it.trumpStrength(jokerMode) }
        } else {
            legalCards.maxBy { it.trumpStrength(jokerMode) }
        }
    }
}
