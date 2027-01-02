package com.spades.game.data

import android.content.Context
import androidx.core.content.edit
import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.ui.theme.TableTheme

data class UserPreferences(
    val gameMode: GameMode = GameMode.STANDARD,
    val jokerMode: JokerMode = JokerMode.NONE,
    val cutthroatBagLimit: Int = ScoreCalculator.BAG_PENALTY_THRESHOLD,
    val aiDifficulty: AiDifficulty = AiDifficulty.HARD,
    val targetWinningScore: Int = ScoreCalculator.WINNING_SCORE,
    val tableTheme: TableTheme = TableTheme.CLASSIC_WOOD,
    val turnTimerEnabledInSolo: Boolean = false,
    val turnTimerDurationSeconds: Int = 18,
    val isMuted: Boolean = false,
    val gameSpeedName: String? = null
)

interface UserPreferencesRepository {
    fun load(): UserPreferences
    fun save(prefs: UserPreferences)
}

class InMemoryUserPreferencesRepository(
    private var current: UserPreferences = UserPreferences()
) : UserPreferencesRepository {
    override fun load(): UserPreferences = current
    override fun save(prefs: UserPreferences) {
        current = prefs
    }
}

class LocalUserPreferencesRepository(context: Context) : UserPreferencesRepository {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): UserPreferences {
        val gameMode = runCatching {
            GameMode.valueOf(prefs.getString(KEY_GAME_MODE, GameMode.STANDARD.name) ?: GameMode.STANDARD.name)
        }.getOrDefault(GameMode.STANDARD)

        val jokerMode = runCatching {
            JokerMode.valueOf(prefs.getString(KEY_JOKER_MODE, JokerMode.NONE.name) ?: JokerMode.NONE.name)
        }.getOrDefault(JokerMode.NONE)

        val bagLimit = prefs.getInt(KEY_CUTTHROAT_BAG_LIMIT, ScoreCalculator.BAG_PENALTY_THRESHOLD)
            .let { if (it == 5 || it == 10) it else ScoreCalculator.BAG_PENALTY_THRESHOLD }

        val difficulty = runCatching {
            AiDifficulty.valueOf(prefs.getString(KEY_AI_DIFFICULTY, AiDifficulty.HARD.name) ?: AiDifficulty.HARD.name)
        }.getOrDefault(AiDifficulty.HARD)

        val targetScore = prefs.getInt(KEY_TARGET_SCORE, ScoreCalculator.WINNING_SCORE)
            .let { if (it in ScoreCalculator.TARGET_SCORE_OPTIONS) it else ScoreCalculator.WINNING_SCORE }

        val theme = runCatching {
            TableTheme.valueOf(prefs.getString(KEY_TABLE_THEME, TableTheme.CLASSIC_WOOD.name) ?: TableTheme.CLASSIC_WOOD.name)
        }.getOrDefault(TableTheme.CLASSIC_WOOD)

        val soloTimer = prefs.getBoolean(KEY_SOLO_TIMER, false)
        val timerSeconds = prefs.getInt(KEY_TIMER_SECONDS, 18).coerceIn(5, 60)
        val muted = prefs.getBoolean(KEY_MUTED, false)
        val speedName = prefs.getString(KEY_GAME_SPEED, null)

        return UserPreferences(
            gameMode = gameMode,
            jokerMode = jokerMode,
            cutthroatBagLimit = bagLimit,
            aiDifficulty = difficulty,
            targetWinningScore = targetScore,
            tableTheme = theme,
            turnTimerEnabledInSolo = soloTimer,
            turnTimerDurationSeconds = timerSeconds,
            isMuted = muted,
            gameSpeedName = speedName
        )
    }

    override fun save(prefs: UserPreferences) {
        this.prefs.edit {
            putString(KEY_GAME_MODE, prefs.gameMode.name)
            putString(KEY_JOKER_MODE, prefs.jokerMode.name)
            putInt(KEY_CUTTHROAT_BAG_LIMIT, prefs.cutthroatBagLimit)
            putString(KEY_AI_DIFFICULTY, prefs.aiDifficulty.name)
            putInt(KEY_TARGET_SCORE, prefs.targetWinningScore)
            putString(KEY_TABLE_THEME, prefs.tableTheme.name)
            putBoolean(KEY_SOLO_TIMER, prefs.turnTimerEnabledInSolo)
            putInt(KEY_TIMER_SECONDS, prefs.turnTimerDurationSeconds)
            putBoolean(KEY_MUTED, prefs.isMuted)
            if (prefs.gameSpeedName != null) {
                putString(KEY_GAME_SPEED, prefs.gameSpeedName)
            } else {
                remove(KEY_GAME_SPEED)
            }
        }
    }

    private companion object {
        const val PREFS_NAME = "spades_ui_prefs"
        const val KEY_GAME_MODE = "pref_game_mode"
        const val KEY_JOKER_MODE = "pref_joker_mode"
        const val KEY_CUTTHROAT_BAG_LIMIT = "pref_cutthroat_bag_limit"
        const val KEY_AI_DIFFICULTY = "pref_ai_difficulty"
        const val KEY_TARGET_SCORE = "pref_target_score"
        const val KEY_TABLE_THEME = "pref_table_theme"
        const val KEY_SOLO_TIMER = "pref_solo_timer"
        const val KEY_TIMER_SECONDS = "pref_timer_seconds"
        const val KEY_MUTED = "pref_muted"
        const val KEY_GAME_SPEED = "pref_game_speed"
    }
}
