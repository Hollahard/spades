package com.spades.game.core.network

import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.rules.TramCalculator
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.SpadesGameState

/**
 * Strips unplayed opponent and partner cards before any network packet leaves the server,
 * guaranteeing zero-knowledge client state projections.
 */
object TableStateProjector {

    fun projectForSeat(
        engineState: SpadesGameState,
        mySeat: PlayerPosition,
        roomCode: String,
        stateSeq: Long,
        remainingTurnSeconds: Int? = null,
        disconnectPolicy: DisconnectPolicy = DisconnectPolicy.AUTO_BOT_60S,
        pausedForSeat: PlayerPosition? = null,
        pausedReason: String? = null,
        botTakeoverCountdownSeconds: Int? = null
    ): SanitizedTableState {
        val myHand = (engineState.hands[mySeat] ?: emptyList()).map { WireCard.from(it) }
        val cardCounts = PlayerPosition.entries.associateWith { pos ->
            engineState.hands[pos]?.size ?: 0
        }
        val showTramAdvisory = engineState.phase == GamePhase.PLAYING &&
            !engineState.currentTrick.isComplete &&
            TramCalculator.hasGuaranteedRest(engineState, mySeat.team)

        val rules = RoomHouseRules(
            gameMode = engineState.gameMode,
            jokerMode = engineState.jokerMode,
            cutthroatBagLimit = engineState.cutthroatBagLimit,
            targetWinningScore = engineState.targetWinningScore,
            allowNil = engineState.allowNil,
            allowBlindNil = engineState.allowBlindNil,
            bagPenaltyEnabled = engineState.bagPenaltyEnabled,
            firstHandBoston = engineState.firstHandBostonEnabled
        )

        return SanitizedTableState(
            roomCode = roomCode,
            stateSeq = stateSeq,
            mySeat = mySeat,
            gameMode = engineState.gameMode,
            aiDifficulty = engineState.aiDifficulty,
            targetWinningScore = engineState.targetWinningScore,
            houseRules = rules,
            disconnectPolicy = disconnectPolicy,
            turnTimerDurationSeconds = engineState.turnTimerDurationSeconds,
            roundNumber = engineState.roundNumber,
            phase = engineState.phase,
            dealer = engineState.dealer,
            currentTurn = engineState.currentTurn,
            myHand = myHand,
            seatCardCounts = cardCounts,
            bids = engineState.bids.mapValues { (_, bid) -> WireBid.from(bid) },
            currentTrick = WireTrick.from(engineState.currentTrick),
            completedTrickCount = engineState.completedTricks.size,
            tricksWon = engineState.tricksWon,
            spadesBroken = engineState.spadesBroken,
            teamScores = engineState.teamScores,
            cumulativeBags = engineState.cumulativeBags,
            roundSummary = engineState.roundSummary?.mapValues { (_, row) -> WireTeamRoundScore.from(row) },
            winningTeam = engineState.winningTeam,
            playerScores = engineState.playerScores,
            playerBags = engineState.playerBags,
            cutthroatRoundSummary = engineState.cutthroatRoundSummary?.mapValues { (_, row) -> WirePlayerRoundScore.from(row) },
            winningPlayer = engineState.winningPlayer,
            isFirstHandBoston = engineState.isFirstHandBoston,
            playerNames = engineState.playerNames,
            remainingTurnSeconds = remainingTurnSeconds,
            isTramAdvisory = showTramAdvisory,
            pausedForSeat = pausedForSeat,
            pausedReason = pausedReason,
            botTakeoverCountdownSeconds = botTakeoverCountdownSeconds
        )
    }

    /**
     * Converts a sanitized network table snapshot back into client display state while keeping
     * hidden hands completely empty.
     */
    fun toClientGameState(sanitized: SanitizedTableState): SpadesGameState {
        val visibleHands = mapOf(
            sanitized.mySeat to sanitized.myHand.map { it.toCard() }
        )
        return SpadesGameState(
            gameMode = sanitized.houseRules.gameMode,
            jokerMode = sanitized.houseRules.jokerMode,
            cutthroatBagLimit = sanitized.houseRules.cutthroatBagLimit,
            aiDifficulty = sanitized.aiDifficulty,
            targetWinningScore = sanitized.houseRules.targetWinningScore,
            matchPlayMode = MatchPlayMode.ONLINE_MULTIPLAYER,
            turnTimerEnabledInSolo = true,
            turnTimerDurationSeconds = sanitized.turnTimerDurationSeconds,
            allowNil = sanitized.houseRules.allowNil,
            allowBlindNil = sanitized.houseRules.allowBlindNil,
            bagPenaltyEnabled = sanitized.houseRules.bagPenaltyEnabled,
            firstHandBostonEnabled = sanitized.houseRules.firstHandBoston,
            roundNumber = sanitized.roundNumber,
            phase = sanitized.phase,
            dealer = sanitized.dealer,
            currentTurn = sanitized.currentTurn,
            hands = visibleHands,
            hiddenHandCounts = sanitized.seatCardCounts,
            bids = sanitized.bids.mapValues { (_, wireBid) -> wireBid.toBid() },
            currentTrick = sanitized.currentTrick.toTrick(),
            completedTricks = emptyList(),
            tricksWon = sanitized.tricksWon,
            spadesBroken = sanitized.spadesBroken,
            teamScores = sanitized.teamScores,
            cumulativeBags = sanitized.cumulativeBags,
            roundSummary = sanitized.roundSummary?.mapValues { (_, row) -> row.toDomain() },
            winningTeam = sanitized.winningTeam,
            playerScores = sanitized.playerScores.ifEmpty { PlayerPosition.entries.associateWith { 0 } },
            playerBags = sanitized.playerBags.ifEmpty { PlayerPosition.entries.associateWith { 0 } },
            cutthroatRoundSummary = sanitized.cutthroatRoundSummary?.mapValues { (_, row) -> row.toDomain() },
            winningPlayer = sanitized.winningPlayer,
            isFirstHandBoston = sanitized.isFirstHandBoston,
            playerNames = sanitized.playerNames
        )
    }
}
