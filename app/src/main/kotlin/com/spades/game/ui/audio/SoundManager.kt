package com.spades.game.ui.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.spades.game.R
import java.util.Random

class SoundManager(
    private val context: Context? = null
) {
    private val random = Random()

    private val voiceBiteManager = VoiceBiteManager(context)

    var isMuted: Boolean = false
        set(value) {
            field = value
            voiceBiteManager.isMuted = value
        }

    private val soundPool: SoundPool? by lazy {
        try {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            SoundPool.Builder()
                .setMaxStreams(8)
                .setAudioAttributes(attributes)
                .build()
        } catch (_: Throwable) {
            null
        }
    }

    private val soundIds = mutableMapOf<SoundEffect, Int>()

    init {
        context?.let { ctx ->
            soundPool?.let { pool ->
                try {
                    soundIds[SoundEffect.SHUFFLE] = pool.load(ctx, R.raw.card_shuffle, 1)
                    soundIds[SoundEffect.SLIDE] = pool.load(ctx, R.raw.card_slide, 1)
                    soundIds[SoundEffect.PLAY_CARD_1] = pool.load(ctx, R.raw.playcard1, 1)
                    soundIds[SoundEffect.PLAY_CARD_2] = pool.load(ctx, R.raw.playcard2, 1)
                    soundIds[SoundEffect.PLAY_CARD_3] = pool.load(ctx, R.raw.playcard3, 1)
                    soundIds[SoundEffect.PLAY_CARD_4] = pool.load(ctx, R.raw.playcard4, 1)
                    soundIds[SoundEffect.PLAY_CARD_5] = pool.load(ctx, R.raw.playcard5, 1)
                    soundIds[SoundEffect.TRICK_CLEAR] = pool.load(ctx, R.raw.trick_clear, 1)
                    soundIds[SoundEffect.SPADES_BROKEN] = pool.load(ctx, R.raw.spades_broken, 1)
                    soundIds[SoundEffect.YOUR_TURN] = pool.load(ctx, R.raw.your_turn, 1)
                } catch (_: Throwable) {
                    // Ignore on non-Android or missing resource environments
                }
            }
        }
    }

    fun playShuffle() = play(SoundEffect.SHUFFLE, volume = 0.85f)
    fun playSlide() = play(SoundEffect.SLIDE, volume = 0.7f)
    fun playTrickClear() = play(SoundEffect.TRICK_CLEAR, volume = 0.8f)
    fun playSpadesBroken() = play(SoundEffect.SPADES_BROKEN, volume = 0.9f)
    fun playYourTurn() = play(SoundEffect.YOUR_TURN, volume = 0.75f)
    fun speakTableTalk(line: String) {
        if (!isMuted) {
            voiceBiteManager.speak(line)
        }
    }

    fun playCard() {
        val playCardEffects = listOf(
            SoundEffect.PLAY_CARD_1,
            SoundEffect.PLAY_CARD_2,
            SoundEffect.PLAY_CARD_3,
            SoundEffect.PLAY_CARD_4,
            SoundEffect.PLAY_CARD_5
        )
        val selected = playCardEffects[random.nextInt(playCardEffects.size)]
        play(selected, volume = 0.9f)
    }

    private fun play(effect: SoundEffect, volume: Float = 1.0f) {
        if (isMuted) return
        val id = soundIds[effect] ?: return
        try {
            soundPool?.play(id, volume, volume, 1, 0, 1.0f)
        } catch (_: Throwable) {
            // Ignore failure
        }
    }

    fun release() {
        voiceBiteManager.release()
        try {
            soundPool?.release()
        } catch (_: Throwable) {
            // Ignore
        }
    }

    enum class SoundEffect {
        SHUFFLE,
        SLIDE,
        PLAY_CARD_1,
        PLAY_CARD_2,
        PLAY_CARD_3,
        PLAY_CARD_4,
        PLAY_CARD_5,
        TRICK_CLEAR,
        SPADES_BROKEN,
        YOUR_TURN
    }
}
