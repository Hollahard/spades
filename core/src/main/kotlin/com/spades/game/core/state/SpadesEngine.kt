package com.spades.game.core.state

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.ai.AiPlayContext
import com.spades.game.core.ai.SmartHeuristicAi
import com.spades.game.core.ai.SpadesAi
import com.spades.game.core.model.Bid
import com.spades.game.core.model.BotNameProvider
import com.spades.game.core.model.Card
import com.spades.game.core.model.Deck
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Team
import com.spades.game.core.model.Trick
import com.spades.game.core.network.RoomHouseRules
import com.spades.game.core.profile.PartnerPlaystyleModel
import com.spades.game.core.rules.BiddingRulesValidator
import com.spades.game.core.rules.LegalPlayValidator
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.rules.TramCalculator
import com.spades.game.core.rules.TrickResolver
import kotlin.random.Random

class SpadesEngine(
    private val ai: SpadesAi = SmartHeuristicAi(),
    private val deck: Deck = Deck()
) {
    var state: SpadesGameState = SpadesGameState()
        private set

    fun setGameMode(mode: GameMode): SpadesGameState {
        state = state.copy(gameMode = mode)
        return state
    }

    fun setJokerMode(jokerMode: JokerMode): SpadesGameState {
        state = state.copy(jokerMode = jokerMode)
        return state
    }

    fun setCutthroatBagLimit(bagLimit: Int): SpadesGameState {
        val valid = if (bagLimit == 5) 5 else ScoreCalculator.BAG_PENALTY_THRESHOLD
        state = state.copy(cutthroatBagLimit = valid)
        return state
    }

    fun setAiDifficulty(difficulty: AiDifficulty): SpadesGameState {
        state = state.copy(aiDifficulty = difficulty)
        return state
    }

    fun setMatchPlayMode(playMode: MatchPlayMode): SpadesGameState {
        state = state.copy(matchPlayMode = playMode)
        return state
    }

    fun setTurnTimerEnabledInSolo(enabled: Boolean): SpadesGameState {
        state = state.copy(turnTimerEnabledInSolo = enabled)
        return state
    }

    fun setTurnTimerDurationSeconds(seconds: Int): SpadesGameState {
        val clamped = seconds.coerceIn(5, 60)
        state = state.copy(turnTimerDurationSeconds = clamped)
        return state
    }

    fun setTargetWinningScore(score: Int): SpadesGameState {
        require(score in ScoreCalculator.TARGET_SCORE_OPTIONS) {
            "Winning score must be one of ${ScoreCalculator.TARGET_SCORE_OPTIONS}"
        }
        state = state.copy(targetWinningScore = score)
        return state
    }

    fun setPartnerModel(model: PartnerPlaystyleModel?): SpadesGameState {
        state = state.copy(partnerModel = model)
        return state
    }

    fun setHouseRules(rules: RoomHouseRules): SpadesGameState {
        require(rules.targetWinningScore in ScoreCalculator.TARGET_SCORE_OPTIONS) {
            "Winning score must be one of ${ScoreCalculator.TARGET_SCORE_OPTIONS}"
        }
        state = state.copy(
            gameMode = rules.gameMode,
            jokerMode = rules.jokerMode,
            cutthroatBagLimit = if (rules.cutthroatBagLimit == 5) 5 else ScoreCalculator.BAG_PENALTY_THRESHOLD,
            targetWinningScore = rules.targetWinningScore,
            allowNil = rules.allowNil,
            allowBlindNil = rules.allowBlindNil,
            bagPenaltyEnabled = rules.bagPenaltyEnabled,
            firstHandBostonEnabled = rules.firstHandBoston
        )
        return state
    }

    fun restoreState(newState: SpadesGameState) {
        state = newState
    }

    fun setPlayerNames(names: Map<PlayerPosition, String>): SpadesGameState {
        state = state.copy(playerNames = names)
        return state
    }

    fun setStateForTesting(newState: SpadesGameState) {
        state = newState
    }

    fun startNewGame(
        gameMode: GameMode = state.gameMode,
        aiDifficulty: AiDifficulty = state.aiDifficulty,
        humanName: String = "You",
        partnerModel: PartnerPlaystyleModel? = state.partnerModel,
        random: Random = Random.Default,
        jokerMode: JokerMode = state.jokerMode
    ): SpadesGameState {
        val assignedNames = BotNameProvider.assignTableNames(humanName = humanName, random = random)
        state = SpadesGameState(
            gameMode = gameMode,
            jokerMode = jokerMode,
            cutthroatBagLimit = state.cutthroatBagLimit,
            aiDifficulty = aiDifficulty,
            targetWinningScore = state.targetWinningScore,
            matchPlayMode = state.matchPlayMode,
            turnTimerEnabledInSolo = state.turnTimerEnabledInSolo,
            turnTimerDurationSeconds = state.turnTimerDurationSeconds,
            allowNil = state.allowNil,
            allowBlindNil = state.allowBlindNil,
            bagPenaltyEnabled = state.bagPenaltyEnabled,
            firstHandBostonEnabled = state.firstHandBostonEnabled,
            partnerModel = partnerModel,
            playerNames = assignedNames
        )
        return startNewRound(isNewGame = true)
    }

    /**
     * Starts a fresh match at Round 1 while preserving the current table rules and player/bot names.
     */
    fun rematch(): SpadesGameState {
        state = SpadesGameState(
            gameMode = state.gameMode,
            jokerMode = state.jokerMode,
            cutthroatBagLimit = state.cutthroatBagLimit,
            aiDifficulty = state.aiDifficulty,
            targetWinningScore = state.targetWinningScore,
            matchPlayMode = state.matchPlayMode,
            turnTimerEnabledInSolo = state.turnTimerEnabledInSolo,
            turnTimerDurationSeconds = state.turnTimerDurationSeconds,
            allowNil = state.allowNil,
            allowBlindNil = state.allowBlindNil,
            bagPenaltyEnabled = state.bagPenaltyEnabled,
            firstHandBostonEnabled = state.firstHandBostonEnabled,
            partnerModel = state.partnerModel,
            playerNames = state.playerNames
        )
        return startNewRound(isNewGame = true)
    }

    fun startNewRound(isNewGame: Boolean = false): SpadesGameState {
        val newDealer = if (isNewGame) PlayerPosition.WEST else state.dealer.next
        val hands = deck.deal(state.jokerMode)
        val firstToBid = newDealer.next

        state = state.copy(
            roundNumber = if (isNewGame) 1 else state.roundNumber + 1,
            phase = GamePhase.BIDDING,
            dealer = newDealer,
            currentTurn = firstToBid,
            hands = hands,
            bids = emptyMap(),
            currentTrick = Trick(1),
            completedTricks = emptyList(),
            tricksWon = PlayerPosition.entries.associateWith { 0 },
            spadesBroken = false,
            roundSummary = null,
            winningTeam = null,
            cutthroatRoundSummary = null,
            winningPlayer = null,
            isFirstHandBoston = false
        )
        return state
    }

    fun submitBid(player: PlayerPosition, bid: Bid): SpadesGameState {
        require(state.phase == GamePhase.BIDDING) { "Cannot bid during phase ${state.phase}" }
        require(state.currentTurn == player) { "It is not ${player.displayName}'s turn to bid" }

        val hand = state.hands[player] ?: error("No hand found for player $player")
        require(
            BiddingRulesValidator.isBidLegal(
                bid = bid,
                hand = hand,
                player = player,
                existingBids = state.bids,
                gameMode = state.gameMode,
                teamScores = state.teamScores,
                roundNumber = state.roundNumber,
                allowNil = state.allowNil,
                allowBlindNil = state.allowBlindNil,
                playerScores = state.playerScores
            )
        ) {
            "Illegal bid $bid for player $player in ${state.gameMode.displayName} mode"
        }

        val newBids = state.bids + (player to bid)
        val allBidsIn = newBids.size == 4

        val nextTurn = when {
            allBidsIn -> state.dealer.next // Player to dealer's left leads first trick
            state.gameMode.isCutthroat -> player.next // Cutthroat bids strictly clockwise individually
            !newBids.containsKey(player.partner) -> player.partner // Partner bids next to complete the team's total bid
            else -> state.dealer.next.next // Starting team finished; switch to opposing team
        }

        state = if (allBidsIn) {
            state.copy(
                phase = GamePhase.PLAYING,
                bids = newBids,
                currentTurn = nextTurn
            )
        } else {
            state.copy(
                bids = newBids,
                currentTurn = nextTurn
            )
        }
        return state
    }

    fun playCard(player: PlayerPosition, card: Card, autoResolveTrick: Boolean = true): SpadesGameState {
        require(state.phase == GamePhase.PLAYING) { "Cannot play card during phase ${state.phase}" }
        require(state.currentTurn == player) { "It is not ${player.displayName}'s turn to play" }

        val hand = state.hands[player] ?: error("No hand found for player $player")
        require(LegalPlayValidator.isLegal(hand, card, state.currentTrick, state.spadesBroken)) {
            "Illegal play: $card is not permitted according to Bicycle Spades rules"
        }

        val updatedHand = hand - card
        val updatedHands = state.hands + (player to updatedHand)
        val breaksSpades = LegalPlayValidator.doesPlayBreakSpades(card, state.currentTrick, state.spadesBroken)
        val updatedTrick = state.currentTrick.withPlay(player, card)

        state = if (updatedTrick.isComplete && !autoResolveTrick) {
            // Keep completed trick on table for UI dwell and sweep animation
            state.copy(
                hands = updatedHands,
                currentTrick = updatedTrick,
                spadesBroken = breaksSpades
            )
        } else if (updatedTrick.isComplete) {
            resolveTrick(updatedTrick, updatedHands, breaksSpades)
        } else {
            state.copy(
                hands = updatedHands,
                currentTrick = updatedTrick,
                spadesBroken = breaksSpades,
                currentTurn = player.next
            )
        }

        return state
    }

    private fun resolveTrick(
        completedTrick: Trick,
        updatedHands: Map<PlayerPosition, List<Card>>,
        breaksSpades: Boolean
    ): SpadesGameState {
        val winningPlay = TrickResolver.resolveWinner(completedTrick, state.jokerMode)
        val winner = winningPlay.player
        val newTricksWon = state.tricksWon + (winner to (state.tricksWon[winner] ?: 0) + 1)
        val newCompleted = state.completedTricks + completedTrick

        return if (newCompleted.size == 13) {
            finalizeCompletedRound(
                updatedHands = updatedHands,
                currentTrickSnapshot = completedTrick,
                newCompletedTricks = newCompleted,
                newTricksWon = newTricksWon,
                breaksSpades = breaksSpades
            )
        } else {
            state.copy(
                hands = updatedHands,
                currentTrick = Trick(newCompleted.size + 1),
                completedTricks = newCompleted,
                tricksWon = newTricksWon,
                spadesBroken = breaksSpades,
                currentTurn = winner
            )
        }
    }

    private fun finalizeCompletedRound(
        updatedHands: Map<PlayerPosition, List<Card>>,
        currentTrickSnapshot: Trick,
        newCompletedTricks: List<Trick>,
        newTricksWon: Map<PlayerPosition, Int>,
        breaksSpades: Boolean
    ): SpadesGameState {
        if (state.gameMode.isCutthroat) {
            val cutthroatScores = ScoreCalculator.calculateCutthroatRoundScores(
                bids = state.bids,
                tricksWon = newTricksWon,
                currentPlayerScores = state.playerScores,
                currentPlayerBags = state.playerBags,
                bagPenaltyEnabled = state.bagPenaltyEnabled,
                bagPenaltyThreshold = state.cutthroatBagLimit
            )
            val newPlayerScores = cutthroatScores.mapValues { it.value.newTotalScore }
            val newPlayerBags = cutthroatScores.mapValues { it.value.newCumulativeBags }
            val bostonPlayer = if (state.firstHandBostonEnabled && state.roundNumber == 1) {
                PlayerPosition.entries.firstOrNull { (newTricksWon[it] ?: 0) == 13 }
            } else {
                null
            }
            val isOver = bostonPlayer != null || ScoreCalculator.isCutthroatGameOver(newPlayerScores, state.targetWinningScore)
            val winningPlayer = bostonPlayer ?: ScoreCalculator.getWinningPlayer(newPlayerScores, state.targetWinningScore)

            return state.copy(
                phase = if (isOver) GamePhase.GAME_OVER else GamePhase.ROUND_ENDED,
                hands = updatedHands,
                currentTrick = currentTrickSnapshot,
                completedTricks = newCompletedTricks,
                tricksWon = newTricksWon,
                spadesBroken = breaksSpades,
                playerScores = newPlayerScores,
                playerBags = newPlayerBags,
                cutthroatRoundSummary = cutthroatScores,
                winningPlayer = winningPlayer,
                isFirstHandBoston = bostonPlayer != null
            )
        }

        val roundScores = ScoreCalculator.calculateRoundScores(
            bids = state.bids,
            tricksWon = newTricksWon,
            currentTotalScores = state.teamScores,
            currentCumulativeBags = state.cumulativeBags,
            bagPenaltyEnabled = state.bagPenaltyEnabled
        )
        val newTeamScores = roundScores.mapValues { it.value.newTotalScore }
        val newBags = roundScores.mapValues { it.value.newCumulativeBags }

        // First-hand Boston: winning all 13 tricks in Round 1 is an automatic game win (when enabled)
        val nsTricks = (newTricksWon[PlayerPosition.SOUTH] ?: 0) + (newTricksWon[PlayerPosition.NORTH] ?: 0)
        val ewTricks = (newTricksWon[PlayerPosition.EAST] ?: 0) + (newTricksWon[PlayerPosition.WEST] ?: 0)
        val bostonWinner = if (state.firstHandBostonEnabled && state.roundNumber == 1) {
            when {
                nsTricks == 13 -> Team.NORTH_SOUTH
                ewTricks == 13 -> Team.EAST_WEST
                else -> null
            }
        } else {
            null
        }

        val isOver = bostonWinner != null || ScoreCalculator.isGameOver(newTeamScores, state.targetWinningScore)
        val winningTeam = bostonWinner ?: ScoreCalculator.getWinningTeam(newTeamScores, state.targetWinningScore)

        return state.copy(
            phase = if (isOver) GamePhase.GAME_OVER else GamePhase.ROUND_ENDED,
            hands = updatedHands,
            currentTrick = currentTrickSnapshot,
            completedTricks = newCompletedTricks,
            tricksWon = newTricksWon,
            spadesBroken = breaksSpades,
            teamScores = newTeamScores,
            cumulativeBags = newBags,
            roundSummary = roundScores,
            winningTeam = winningTeam,
            isFirstHandBoston = bostonWinner != null
        )
    }

    /**
     * Resolves the current completed trick when autoResolveTrick was false.
     * Awards trick points, advances trick number, and sets currentTurn to trick winner.
     */
    fun resolveCompletedTrick(): SpadesGameState {
        require(state.currentTrick.isComplete) { "Current trick is not complete" }
        state = resolveTrick(state.currentTrick, state.hands, state.spadesBroken)
        return state
    }

    /**
     * Executes the next bot action if the current turn belongs to an AI player.
     * @return True if a bot performed an action, false if waiting on human player.
     */
    fun playBotTurn(autoResolveTrick: Boolean = true): Boolean {
        if (state.phase != GamePhase.BIDDING && state.phase != GamePhase.PLAYING) return false
        val current = state.currentTurn
        if (current.isHuman) return false

        val hand = state.hands[current] ?: return false

        // Adaptive player profile model powers North as South's partner and East/West as adaptive opponents (disabled in Cutthroat)
        val adaptiveModelForSeat = if (state.gameMode.isCutthroat) null else state.partnerModel

        when (state.phase) {
            GamePhase.BIDDING -> {
                val bid = ai.decideBid(hand, current, state.bids, state.gameMode, adaptiveModelForSeat, state.jokerMode)
                submitBid(current, bid)
                return true
            }
            GamePhase.PLAYING -> {
                val legalCards = LegalPlayValidator.getLegalCards(hand, state.currentTrick, state.spadesBroken)
                val context = AiPlayContext(
                    myPosition = current,
                    bids = state.bids,
                    tricksWon = state.tricksWon,
                    spadesBroken = state.spadesBroken,
                    completedTricks = state.completedTricks,
                    gameMode = state.gameMode,
                    difficulty = state.aiDifficulty,
                    partnerModel = adaptiveModelForSeat,
                    jokerMode = state.jokerMode,
                    teamCumulativeBags = if (state.gameMode.isCutthroat) {
                        state.playerBags[current] ?: 0
                    } else {
                        state.cumulativeBags[current.team] ?: 0
                    }
                )
                val cardToPlay = ai.selectPlay(hand, state.currentTrick, legalCards, context)
                playCard(current, cardToPlay, autoResolveTrick = autoResolveTrick)
                return true
            }
            else -> return false
        }
    }

    /**
     * Claims all remaining tricks for [claimingTeam] if mathematically guaranteed by [TramCalculator].
     * @return True if TRAM claim was valid and processed; false otherwise.
     */
    fun claimTram(claimingTeam: Team): Boolean {
        if (!TramCalculator.canClaimTram(state, claimingTeam)) return false

        val remainingTricks = state.hands[claimingTeam.members.first()]?.size ?: 0
        if (remainingTricks <= 0) return false

        val newTricksWon = state.tricksWon.toMutableMap()
        if (state.gameMode.isCutthroat) {
            val claimant = claimingTeam.members.first()
            newTricksWon[claimant] = (newTricksWon[claimant] ?: 0) + remainingTricks
        } else {
            // Award remaining tricks to a non-Nil bidder on the claiming team to avoid falsely breaking a partner's Nil contract
            val awardee = claimingTeam.members.firstOrNull {
                state.bids[it] !is Bid.Nil && state.bids[it] !is Bid.BlindNil
            } ?: claimingTeam.members.first()
            newTricksWon[awardee] = (newTricksWon[awardee] ?: 0) + remainingTricks
        }

        val emptyHands = PlayerPosition.entries.associateWith { emptyList<Card>() }

        state = finalizeCompletedRound(
            updatedHands = emptyHands,
            currentTrickSnapshot = Trick(13),
            newCompletedTricks = state.completedTricks,
            newTricksWon = newTricksWon,
            breaksSpades = state.spadesBroken
        )

        return true
    }
}
