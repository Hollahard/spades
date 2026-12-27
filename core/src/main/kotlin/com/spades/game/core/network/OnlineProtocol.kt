package com.spades.game.core.network

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayedCard
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Team
import com.spades.game.core.model.Trick
import com.spades.game.core.profile.AuthProvider
import com.spades.game.core.rules.PlayerRoundScore
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.rules.TeamRoundScore
import com.spades.game.core.state.GamePhase
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WireCard(
    val suit: Suit,
    val rank: Rank
) {
    fun toCard(): Card = Card(suit, rank)

    companion object {
        fun from(card: Card): WireCard = WireCard(card.suit, card.rank)
    }
}

@Serializable
data class WireBid(
    val kind: String,
    val tricks: Int = 0
) {
    fun toBid(): Bid = when (kind) {
        "NIL" -> Bid.Nil
        "BLIND_NIL" -> Bid.BlindNil
        else -> Bid.Regular(tricks.coerceIn(1, 13))
    }

    companion object {
        fun from(bid: Bid): WireBid = when (bid) {
            is Bid.Regular -> WireBid("REGULAR", bid.tricks)
            is Bid.Nil -> WireBid("NIL", 0)
            is Bid.BlindNil -> WireBid("BLIND_NIL", 0)
        }
    }
}

@Serializable
data class WirePlayedCard(
    val player: PlayerPosition,
    val card: WireCard
) {
    fun toPlayedCard(): PlayedCard = PlayedCard(player, card.toCard())

    companion object {
        fun from(played: PlayedCard): WirePlayedCard =
            WirePlayedCard(played.player, WireCard.from(played.card))
    }
}

@Serializable
data class WireTrick(
    val trickNumber: Int,
    val plays: List<WirePlayedCard>
) {
    fun toTrick(): Trick = Trick(trickNumber, plays.map { it.toPlayedCard() })

    companion object {
        fun from(trick: Trick): WireTrick =
            WireTrick(trick.trickNumber, trick.plays.map { WirePlayedCard.from(it) })
    }
}

@Serializable
data class WireTeamRoundScore(
    val team: Team,
    val contractBid: Int,
    val regularTricksWon: Int,
    val nilMade: Boolean?,
    val nilBonusOrPenalty: Int,
    val contractPoints: Int,
    val bagPoints: Int,
    val bagPenalty: Int,
    val roundTotal: Int,
    val newTotalScore: Int,
    val newCumulativeBags: Int
) {
    fun toDomain(): TeamRoundScore = TeamRoundScore(
        team = team,
        contractBid = contractBid,
        regularTricksWon = regularTricksWon,
        nilMade = nilMade,
        nilBonusOrPenalty = nilBonusOrPenalty,
        contractPoints = contractPoints,
        bagPoints = bagPoints,
        bagPenalty = bagPenalty,
        roundTotal = roundTotal,
        newTotalScore = newTotalScore,
        newCumulativeBags = newCumulativeBags
    )

    companion object {
        fun from(row: TeamRoundScore): WireTeamRoundScore = WireTeamRoundScore(
            team = row.team,
            contractBid = row.contractBid,
            regularTricksWon = row.regularTricksWon,
            nilMade = row.nilMade,
            nilBonusOrPenalty = row.nilBonusOrPenalty,
            contractPoints = row.contractPoints,
            bagPoints = row.bagPoints,
            bagPenalty = row.bagPenalty,
            roundTotal = row.roundTotal,
            newTotalScore = row.newTotalScore,
            newCumulativeBags = row.newCumulativeBags
        )
    }
}

@Serializable
data class WirePlayerRoundScore(
    val player: PlayerPosition,
    val contractBid: Int,
    val tricksWon: Int,
    val nilMade: Boolean?,
    val nilBonusOrPenalty: Int,
    val contractPoints: Int,
    val bagPoints: Int,
    val bagPenalty: Int,
    val roundTotal: Int,
    val newTotalScore: Int,
    val newCumulativeBags: Int
) {
    fun toDomain(): PlayerRoundScore = PlayerRoundScore(
        player = player,
        contractBid = contractBid,
        tricksWon = tricksWon,
        nilMade = nilMade,
        nilBonusOrPenalty = nilBonusOrPenalty,
        contractPoints = contractPoints,
        bagPoints = bagPoints,
        bagPenalty = bagPenalty,
        roundTotal = roundTotal,
        newTotalScore = newTotalScore,
        newCumulativeBags = newCumulativeBags
    )

    companion object {
        fun from(row: PlayerRoundScore): WirePlayerRoundScore = WirePlayerRoundScore(
            player = row.player,
            contractBid = row.contractBid,
            tricksWon = row.tricksWon,
            nilMade = row.nilMade,
            nilBonusOrPenalty = row.nilBonusOrPenalty,
            contractPoints = row.contractPoints,
            bagPoints = row.bagPoints,
            bagPenalty = row.bagPenalty,
            roundTotal = row.roundTotal,
            newTotalScore = row.newTotalScore,
            newCumulativeBags = row.newCumulativeBags
        )
    }
}

@Serializable
enum class SeatMode {
    BOT_FILL,
    RESERVED_OPEN
}

@Serializable
enum class DisconnectPolicy(val displayName: String, val graceSeconds: Int) {
    AUTO_BOT_30S("Bot Takeover (30s)", 30),
    AUTO_BOT_60S("Bot Takeover (60s)", 60),
    PAUSE_FOR_RECONNECT("Pause & Wait", 0)
}

@Serializable
data class RoomHouseRules(
    val gameMode: GameMode = GameMode.STANDARD,
    val jokerMode: JokerMode = JokerMode.NONE,
    val cutthroatBagLimit: Int = ScoreCalculator.BAG_PENALTY_THRESHOLD,
    val targetWinningScore: Int = 500,
    val allowNil: Boolean = true,
    val allowBlindNil: Boolean = true,
    val bagPenaltyEnabled: Boolean = true,
    val firstHandBoston: Boolean = true
)

/**
 * Zero-knowledge table projection sent to a single seated player.
 * Never carries hidden cards belonging to other seats.
 */
@Serializable
data class SanitizedTableState(
    val roomCode: String,
    val stateSeq: Long,
    val mySeat: PlayerPosition,
    val gameMode: GameMode,
    val aiDifficulty: AiDifficulty,
    val targetWinningScore: Int,
    val houseRules: RoomHouseRules = RoomHouseRules(),
    val disconnectPolicy: DisconnectPolicy = DisconnectPolicy.AUTO_BOT_60S,
    val turnTimerDurationSeconds: Int,
    val roundNumber: Int,
    val phase: GamePhase,
    val dealer: PlayerPosition,
    val currentTurn: PlayerPosition,
    val myHand: List<WireCard>,
    val seatCardCounts: Map<PlayerPosition, Int>,
    val bids: Map<PlayerPosition, WireBid>,
    val currentTrick: WireTrick,
    val completedTrickCount: Int,
    val tricksWon: Map<PlayerPosition, Int>,
    val spadesBroken: Boolean,
    val teamScores: Map<Team, Int>,
    val cumulativeBags: Map<Team, Int>,
    val roundSummary: Map<Team, WireTeamRoundScore>? = null,
    val winningTeam: Team? = null,
    val playerScores: Map<PlayerPosition, Int> = emptyMap(),
    val playerBags: Map<PlayerPosition, Int> = emptyMap(),
    val cutthroatRoundSummary: Map<PlayerPosition, WirePlayerRoundScore>? = null,
    val winningPlayer: PlayerPosition? = null,
    val isFirstHandBoston: Boolean = false,
    val playerNames: Map<PlayerPosition, String>,
    val remainingTurnSeconds: Int? = null,
    val isTramAdvisory: Boolean = false,
    val pausedForSeat: PlayerPosition? = null,
    val pausedReason: String? = null,
    val botTakeoverCountdownSeconds: Int? = null
)

@Serializable
data class RoomSeatInfo(
    val seat: PlayerPosition,
    val displayName: String,
    val isHuman: Boolean,
    val isBot: Boolean,
    val seatMode: SeatMode = SeatMode.BOT_FILL,
    val isConnected: Boolean
)

@Serializable
data class RoomLobbyState(
    val roomCode: String,
    val inviteUrl: String,
    val hostSeat: PlayerPosition,
    val houseRules: RoomHouseRules = RoomHouseRules(),
    val disconnectPolicy: DisconnectPolicy = DisconnectPolicy.AUTO_BOT_60S,
    val hasPasscode: Boolean,
    val seats: List<RoomSeatInfo>,
    val matchStarted: Boolean
)

/**
 * Lightweight display-name registration for invite-only friend rooms (zero OAuth setup required).
 */
@Serializable
data class BoothAuthRequest(
    val displayName: String,
    val deviceId: String? = null
)

@Serializable
data class RefreshTokenRequest(
    val refreshToken: String
)

@Serializable
data class BoothAuthResponse(
    val userId: String,
    val displayName: String,
    val authProvider: AuthProvider = AuthProvider.FRIEND_BOOTH,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long
)

@Serializable
sealed interface ClientWsMessage {
    @Serializable
    @SerialName("create_room")
    data class CreateRoom(
        val houseRules: RoomHouseRules = RoomHouseRules(),
        val disconnectPolicy: DisconnectPolicy = DisconnectPolicy.AUTO_BOT_60S,
        val passcode: String? = null
    ) : ClientWsMessage

    @Serializable
    @SerialName("join_room")
    data class JoinRoom(
        val roomCode: String,
        val passcode: String? = null
    ) : ClientWsMessage

    @Serializable
    @SerialName("claim_seat")
    data class ClaimSeat(
        val seat: PlayerPosition
    ) : ClientWsMessage

    @Serializable
    @SerialName("set_seat_mode")
    data class SetSeatMode(
        val seat: PlayerPosition,
        val mode: SeatMode
    ) : ClientWsMessage

    @Serializable
    @SerialName("set_disconnect_policy")
    data class SetDisconnectPolicy(
        val policy: DisconnectPolicy
    ) : ClientWsMessage

    @Serializable
    @SerialName("force_bot_takeover")
    data class ForceBotTakeover(
        val seat: PlayerPosition
    ) : ClientWsMessage

    @Serializable
    @SerialName("start_room_match")
    data object StartRoomMatch : ClientWsMessage

    @Serializable
    @SerialName("next_round")
    data object NextRound : ClientWsMessage

    @Serializable
    @SerialName("rematch")
    data object Rematch : ClientWsMessage

    @Serializable
    @SerialName("leave_room")
    data object LeaveRoom : ClientWsMessage

    @Serializable
    @SerialName("submit_bid")
    data class SubmitBid(
        val stateSeq: Long,
        val moveId: String,
        val bid: WireBid
    ) : ClientWsMessage

    @Serializable
    @SerialName("play_card")
    data class PlayCard(
        val stateSeq: Long,
        val moveId: String,
        val card: WireCard
    ) : ClientWsMessage

    @Serializable
    @SerialName("reconnect_session")
    data class ReconnectSession(
        val roomCode: String,
        val reconnectToken: String
    ) : ClientWsMessage

    @Serializable
    @SerialName("ping")
    data class Ping(val timestampMs: Long) : ClientWsMessage
}

@Serializable
sealed interface ServerWsMessage {
    @Serializable
    @SerialName("room_updated")
    data class RoomUpdated(
        val room: RoomLobbyState,
        val yourSeat: PlayerPosition,
        val reconnectToken: String
    ) : ServerWsMessage

    @Serializable
    @SerialName("table_state_sync")
    data class TableStateSync(
        val table: SanitizedTableState
    ) : ServerWsMessage

    @Serializable
    @SerialName("action_rejected")
    data class ActionRejected(
        val code: String,
        val message: String
    ) : ServerWsMessage

    @Serializable
    @SerialName("toast")
    data class ToastNotification(
        val message: String
    ) : ServerWsMessage

    @Serializable
    @SerialName("left_room")
    data object LeftRoom : ServerWsMessage

    @Serializable
    @SerialName("pong")
    data class Pong(val timestampMs: Long) : ServerWsMessage
}
