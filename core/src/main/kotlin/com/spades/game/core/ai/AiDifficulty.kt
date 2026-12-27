package com.spades.game.core.ai

enum class AiDifficulty(val displayName: String, val optimalPlayProbability: Double) {
    EASY("Easy", 0.45),
    MEDIUM("Medium", 0.75),
    HARD("Hard", 1.00);
}
