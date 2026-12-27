package com.spades.game.data

import android.content.Context
import android.content.SharedPreferences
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
import com.spades.game.core.profile.ActiveSession
import com.spades.game.core.rules.PlayerRoundScore
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.rules.TeamRoundScore
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.MatchStateRepository
import com.spades.game.core.state.SavedMatchSnapshot
import com.spades.game.core.state.SpadesGameState
import org.json.JSONArray
import org.json.JSONObject

/**
 * SharedPreferences + JSON backed [MatchStateRepository] that persists the full mid-hand
 * state synchronously/atomically across accidental closes or OS process kills.
 */
class LocalMatchStateRepository(context: Context) : MatchStateRepository {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun saveMatch(snapshot: SavedMatchSnapshot) {
        val key = storageKey(snapshot.sessionOwnerId)
        if (!snapshot.isResumable) {
            prefs.edit().remove(key).apply()
            return
        }
        prefs.edit().putString(key, serializeSnapshot(snapshot).toString()).apply()
    }

    @Synchronized
    override fun loadMatchForSession(session: ActiveSession): SavedMatchSnapshot? {
        val ownerId = (session as? ActiveSession.SignedIn)?.profile?.id
        val key = storageKey(ownerId)
        val raw = prefs.getString(key, null) ?: return null
        return runCatching {
            deserializeSnapshot(JSONObject(raw), expectedOwnerId = ownerId)
                ?.takeIf { it.isResumable }
        }.onFailure {
            prefs.edit().remove(key).apply()
        }.getOrNull()
    }

    @Synchronized
    override fun clearMatchForSession(session: ActiveSession) {
        val ownerId = (session as? ActiveSession.SignedIn)?.profile?.id
        prefs.edit().remove(storageKey(ownerId)).apply()
    }

    @Synchronized
    override fun clearAllMatches() {
        prefs.edit().clear().apply()
    }

    private fun storageKey(ownerId: String?): String =
        if (ownerId.isNullOrBlank()) "${KEY_PREFIX}GUEST" else "${KEY_PREFIX}USER_$ownerId"

    private fun serializeSnapshot(s: SavedMatchSnapshot): JSONObject {
        val gs = s.gameState
        val gsObj = JSONObject().apply {
            put("gameMode", gs.gameMode.name)
            put("jokerMode", gs.jokerMode.name)
            put("cutthroatBagLimit", gs.cutthroatBagLimit)
            put("aiDifficulty", gs.aiDifficulty.name)
            put("targetWinningScore", gs.targetWinningScore)
            put("matchPlayMode", gs.matchPlayMode.name)
            put("turnTimerEnabledInSolo", gs.turnTimerEnabledInSolo)
            put("turnTimerDurationSeconds", gs.turnTimerDurationSeconds)
            put("roundNumber", gs.roundNumber)
            put("phase", gs.phase.name)
            put("dealer", gs.dealer.name)
            put("currentTurn", gs.currentTurn.name)
            put("spadesBroken", gs.spadesBroken)
            put("isFirstHandBoston", gs.isFirstHandBoston)
            gs.winningTeam?.let { put("winningTeam", it.name) }
            gs.winningPlayer?.let { put("winningPlayer", it.name) }

            put("hands", JSONObject().apply {
                gs.hands.forEach { (pos, cards) ->
                    put(pos.name, JSONArray().apply {
                        cards.forEach { put(serializeCard(it)) }
                    })
                }
            })

            put("bids", JSONObject().apply {
                gs.bids.forEach { (pos, bid) ->
                    put(pos.name, serializeBid(bid))
                }
            })

            put("currentTrick", serializeTrick(gs.currentTrick))

            put("completedTricks", JSONArray().apply {
                gs.completedTricks.forEach { put(serializeTrick(it)) }
            })

            put("tricksWon", JSONObject().apply {
                gs.tricksWon.forEach { (pos, count) -> put(pos.name, count) }
            })

            put("teamScores", JSONObject().apply {
                gs.teamScores.forEach { (team, score) -> put(team.name, score) }
            })

            put("cumulativeBags", JSONObject().apply {
                gs.cumulativeBags.forEach { (team, bags) -> put(team.name, bags) }
            })

            put("playerScores", JSONObject().apply {
                gs.playerScores.forEach { (pos, score) -> put(pos.name, score) }
            })

            put("playerBags", JSONObject().apply {
                gs.playerBags.forEach { (pos, bags) -> put(pos.name, bags) }
            })

            put("playerNames", JSONObject().apply {
                gs.playerNames.forEach { (pos, name) -> put(pos.name, name) }
            })

            gs.roundSummary?.let { summary ->
                put("roundSummary", JSONObject().apply {
                    summary.forEach { (team, row) ->
                        put(team.name, serializeRoundScore(row))
                    }
                })
            }

            gs.cutthroatRoundSummary?.let { summary ->
                put("cutthroatRoundSummary", JSONObject().apply {
                    summary.forEach { (pos, row) ->
                        put(pos.name, serializeCutthroatRoundScore(row))
                    }
                })
            }
        }

        return JSONObject().apply {
            put("sessionOwnerId", s.sessionOwnerId ?: JSONObject.NULL)
            put("gameState", gsObj)
            put("hasRevealedHandForBidding", s.hasRevealedHandForBidding)
            put("gameSpeedName", s.gameSpeedName)
            put("matchNilAttempted", s.matchNilAttempted)
            put("matchNilMade", s.matchNilMade)
            put("matchMoonShots", s.matchMoonShots)
            put("matchTramClaims", s.matchTramClaims)
            put("matchBagsAccumulated", s.matchBagsAccumulated)
            put("lastCapturedRound", s.lastCapturedRound)
            put("matchRecorded", s.matchRecorded)
            put("savedAtEpochMs", s.savedAtEpochMs)
        }
    }

    private fun deserializeSnapshot(obj: JSONObject, expectedOwnerId: String?): SavedMatchSnapshot? {
        val gsObj = obj.optJSONObject("gameState") ?: return null
        val roundNumber = gsObj.optInt("roundNumber", 1).coerceAtLeast(1)
        val phase = GamePhase.valueOf(gsObj.getString("phase"))

        val handsObj = gsObj.optJSONObject("hands") ?: JSONObject()
        val hands = PlayerPosition.entries.associateWith { pos ->
            val arr = handsObj.optJSONArray(pos.name) ?: JSONArray()
            (0 until arr.length()).map { i -> deserializeCard(arr.getJSONObject(i)) }
        }

        val bidsObj = gsObj.optJSONObject("bids") ?: JSONObject()
        val bids = mutableMapOf<PlayerPosition, Bid>()
        PlayerPosition.entries.forEach { pos ->
            if (bidsObj.has(pos.name)) {
                bids[pos] = deserializeBid(bidsObj.getString(pos.name))
            }
        }

        val currentTrick = deserializeTrick(gsObj.getJSONObject("currentTrick"))
        val completedArr = gsObj.optJSONArray("completedTricks") ?: JSONArray()
        val completedTricks = (0 until completedArr.length()).map { i ->
            deserializeTrick(completedArr.getJSONObject(i))
        }

        val tricksWonObj = gsObj.optJSONObject("tricksWon") ?: JSONObject()
        val tricksWon = PlayerPosition.entries.associateWith { pos ->
            tricksWonObj.optInt(pos.name, 0)
        }

        val scoresObj = gsObj.optJSONObject("teamScores") ?: JSONObject()
        val teamScores = Team.entries.associateWith { team ->
            scoresObj.optInt(team.name, 0)
        }

        val bagsObj = gsObj.optJSONObject("cumulativeBags") ?: JSONObject()
        val cumulativeBags = Team.entries.associateWith { team ->
            bagsObj.optInt(team.name, 0)
        }

        val namesObj = gsObj.optJSONObject("playerNames") ?: JSONObject()
        val playerNames = PlayerPosition.entries.associateWith { pos ->
            namesObj.optString(pos.name, pos.displayName)
        }

        val summaryObj = gsObj.optJSONObject("roundSummary")
        val roundSummary = summaryObj?.let { sObj ->
            Team.entries.mapNotNull { team ->
                sObj.optJSONObject(team.name)?.let { team to deserializeRoundScore(team, it) }
            }.toMap().takeIf { it.isNotEmpty() }
        }

        val winningTeam = gsObj.optString("winningTeam", "").takeIf { it.isNotBlank() }?.let {
            runCatching { Team.valueOf(it) }.getOrNull()
        }
        val winningPlayer = gsObj.optString("winningPlayer", "").takeIf { it.isNotBlank() }?.let {
            runCatching { PlayerPosition.valueOf(it) }.getOrNull()
        }

        val pScoresObj = gsObj.optJSONObject("playerScores") ?: JSONObject()
        val playerScores = PlayerPosition.entries.associateWith { pos ->
            pScoresObj.optInt(pos.name, 0)
        }
        val pBagsObj = gsObj.optJSONObject("playerBags") ?: JSONObject()
        val playerBags = PlayerPosition.entries.associateWith { pos ->
            pBagsObj.optInt(pos.name, 0)
        }
        val cSummaryObj = gsObj.optJSONObject("cutthroatRoundSummary")
        val cutthroatRoundSummary = cSummaryObj?.let { sObj ->
            PlayerPosition.entries.mapNotNull { pos ->
                sObj.optJSONObject(pos.name)?.let { pos to deserializeCutthroatRoundScore(pos, it) }
            }.toMap().takeIf { it.isNotEmpty() }
        }

        val gs = SpadesGameState(
            gameMode = GameMode.valueOf(gsObj.optString("gameMode", GameMode.STANDARD.name)),
            jokerMode = runCatching { JokerMode.valueOf(gsObj.optString("jokerMode", JokerMode.NONE.name)) }.getOrDefault(JokerMode.NONE),
            cutthroatBagLimit = gsObj.optInt("cutthroatBagLimit", ScoreCalculator.BAG_PENALTY_THRESHOLD),
            aiDifficulty = AiDifficulty.valueOf(gsObj.optString("aiDifficulty", AiDifficulty.HARD.name)),
            targetWinningScore = gsObj.optInt("targetWinningScore", ScoreCalculator.WINNING_SCORE),
            matchPlayMode = MatchPlayMode.valueOf(gsObj.optString("matchPlayMode", MatchPlayMode.SOLO_AI.name)),
            turnTimerEnabledInSolo = gsObj.optBoolean("turnTimerEnabledInSolo", false),
            turnTimerDurationSeconds = gsObj.optInt("turnTimerDurationSeconds", 15),
            roundNumber = roundNumber,
            phase = phase,
            dealer = PlayerPosition.valueOf(gsObj.optString("dealer", PlayerPosition.WEST.name)),
            currentTurn = PlayerPosition.valueOf(gsObj.optString("currentTurn", PlayerPosition.NORTH.name)),
            hands = hands,
            bids = bids,
            currentTrick = currentTrick,
            completedTricks = completedTricks,
            tricksWon = tricksWon,
            spadesBroken = gsObj.optBoolean("spadesBroken", false),
            teamScores = teamScores,
            cumulativeBags = cumulativeBags,
            roundSummary = roundSummary,
            winningTeam = winningTeam,
            playerScores = playerScores,
            playerBags = playerBags,
            cutthroatRoundSummary = cutthroatRoundSummary,
            winningPlayer = winningPlayer,
            isFirstHandBoston = gsObj.optBoolean("isFirstHandBoston", false),
            playerNames = playerNames
        )

        return SavedMatchSnapshot(
            sessionOwnerId = expectedOwnerId,
            gameState = gs,
            hasRevealedHandForBidding = obj.optBoolean("hasRevealedHandForBidding", false),
            gameSpeedName = obj.optString("gameSpeedName", "SLOW"),
            matchNilAttempted = obj.optInt("matchNilAttempted", 0),
            matchNilMade = obj.optInt("matchNilMade", 0),
            matchMoonShots = obj.optInt("matchMoonShots", 0),
            matchTramClaims = obj.optInt("matchTramClaims", 0),
            matchBagsAccumulated = obj.optInt("matchBagsAccumulated", 0),
            lastCapturedRound = obj.optInt("lastCapturedRound", 0),
            matchRecorded = obj.optBoolean("matchRecorded", false),
            savedAtEpochMs = obj.optLong("savedAtEpochMs", 0L)
        )
    }

    private fun serializeCard(c: Card): JSONObject = JSONObject().apply {
        put("suit", c.suit.name)
        put("rank", c.rank.name)
    }

    private fun deserializeCard(obj: JSONObject): Card = Card(
        suit = Suit.valueOf(obj.getString("suit")),
        rank = Rank.valueOf(obj.getString("rank"))
    )

    private fun serializeBid(bid: Bid): String = when (bid) {
        is Bid.Regular -> "REG:${bid.tricks}"
        is Bid.Nil -> "NIL"
        is Bid.BlindNil -> "BLIND_NIL"
    }

    private fun deserializeBid(raw: String): Bid = when {
        raw == "NIL" -> Bid.Nil
        raw == "BLIND_NIL" -> Bid.BlindNil
        raw.startsWith("REG:") -> Bid.Regular(raw.removePrefix("REG:").toInt())
        else -> error("Unknown bid encoding: $raw")
    }

    private fun serializeTrick(t: Trick): JSONObject = JSONObject().apply {
        put("trickNumber", t.trickNumber)
        put("plays", JSONArray().apply {
            t.plays.forEach { p ->
                put(JSONObject().apply {
                    put("player", p.player.name)
                    put("card", serializeCard(p.card))
                })
            }
        })
    }

    private fun deserializeTrick(obj: JSONObject): Trick {
        val trickNumber = obj.optInt("trickNumber", 1).coerceIn(1, 13)
        val arr = obj.optJSONArray("plays") ?: JSONArray()
        val plays = (0 until arr.length()).map { i ->
            val pObj = arr.getJSONObject(i)
            PlayedCard(
                player = PlayerPosition.valueOf(pObj.getString("player")),
                card = deserializeCard(pObj.getJSONObject("card"))
            )
        }
        return Trick(trickNumber = trickNumber, plays = plays)
    }

    private fun serializeRoundScore(r: TeamRoundScore): JSONObject = JSONObject().apply {
        put("contractBid", r.contractBid)
        put("regularTricksWon", r.regularTricksWon)
        if (r.nilMade != null) put("nilMade", r.nilMade) else put("nilMade", JSONObject.NULL)
        put("nilBonusOrPenalty", r.nilBonusOrPenalty)
        put("contractPoints", r.contractPoints)
        put("bagPoints", r.bagPoints)
        put("bagPenalty", r.bagPenalty)
        put("roundTotal", r.roundTotal)
        put("newTotalScore", r.newTotalScore)
        put("newCumulativeBags", r.newCumulativeBags)
    }

    private fun deserializeRoundScore(team: Team, obj: JSONObject): TeamRoundScore {
        val nilMade = if (obj.isNull("nilMade")) null else obj.getBoolean("nilMade")
        return TeamRoundScore(
            team = team,
            contractBid = obj.getInt("contractBid"),
            regularTricksWon = obj.getInt("regularTricksWon"),
            nilMade = nilMade,
            nilBonusOrPenalty = obj.getInt("nilBonusOrPenalty"),
            contractPoints = obj.getInt("contractPoints"),
            bagPoints = obj.getInt("bagPoints"),
            bagPenalty = obj.getInt("bagPenalty"),
            roundTotal = obj.getInt("roundTotal"),
            newTotalScore = obj.getInt("newTotalScore"),
            newCumulativeBags = obj.getInt("newCumulativeBags")
        )
    }

    private fun serializeCutthroatRoundScore(r: PlayerRoundScore): JSONObject = JSONObject().apply {
        put("contractBid", r.contractBid)
        put("tricksWon", r.tricksWon)
        if (r.nilMade != null) put("nilMade", r.nilMade) else put("nilMade", JSONObject.NULL)
        put("nilBonusOrPenalty", r.nilBonusOrPenalty)
        put("contractPoints", r.contractPoints)
        put("bagPoints", r.bagPoints)
        put("bagPenalty", r.bagPenalty)
        put("roundTotal", r.roundTotal)
        put("newTotalScore", r.newTotalScore)
        put("newCumulativeBags", r.newCumulativeBags)
    }

    private fun deserializeCutthroatRoundScore(player: PlayerPosition, obj: JSONObject): PlayerRoundScore {
        val nilMade = if (obj.isNull("nilMade")) null else obj.getBoolean("nilMade")
        return PlayerRoundScore(
            player = player,
            contractBid = obj.getInt("contractBid"),
            tricksWon = obj.getInt("tricksWon"),
            nilMade = nilMade,
            nilBonusOrPenalty = obj.getInt("nilBonusOrPenalty"),
            contractPoints = obj.getInt("contractPoints"),
            bagPoints = obj.getInt("bagPoints"),
            bagPenalty = obj.getInt("bagPenalty"),
            roundTotal = obj.getInt("roundTotal"),
            newTotalScore = obj.getInt("newTotalScore"),
            newCumulativeBags = obj.getInt("newCumulativeBags")
        )
    }

    companion object {
        private const val PREFS_NAME = "spades_saved_match_prefs"
        private const val KEY_PREFIX = "match_snapshot_"
    }
}
