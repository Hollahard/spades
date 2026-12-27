package com.spades.game.ui.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/**
 * Speaks short table-talk sound bites offline using Android's built-in TextToSpeech engine.
 * Safe no-op in JVM unit tests or devices without TTS voices installed.
 */
class VoiceBiteManager(
    context: Context? = null
) {
    var isMuted: Boolean = false
    private var ready: Boolean = false
    private var tts: TextToSpeech? = null

    init {
        if (context != null) {
            try {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val langResult = tts?.setLanguage(Locale.US)
                        ready = langResult != TextToSpeech.LANG_MISSING_DATA &&
                            langResult != TextToSpeech.LANG_NOT_SUPPORTED
                    }
                }
            } catch (_: Throwable) {
                tts = null
                ready = false
            }
        }
    }

    fun speak(line: String) {
        if (isMuted || !ready) return
        val engine = tts ?: return
        try {
            val pitch = 0.94f + Random.nextFloat() * 0.14f
            val rate = 1.02f + Random.nextFloat() * 0.08f
            engine.setPitch(pitch)
            engine.setSpeechRate(rate)
            engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } catch (_: Throwable) {
            // Ignore TTS playback failures on unsupported devices
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
            // Ignore
        } finally {
            tts = null
            ready = false
        }
    }
}
