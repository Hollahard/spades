package com.spades.game.ui.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.spades.game.R

/**
 * Plays pre-recorded expressive neural voice clips bundled in res/raw/.
 * Matches each speaker's name against the bot roster so male and female players
 * speak with distinct voices — 100% offline, zero latency, consistent across all devices.
 */
class VoiceBiteManager(
    context: Context? = null
) {
    var isMuted: Boolean = false

    private var soundPool: SoundPool? = null
    private val clipIds = mutableMapOf<Int, Int>()
    private var lastStreamId: Int = 0

    init {
        if (context != null) {
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(2)
                    .setAudioAttributes(attrs)
                    .build()
                soundPool = pool

                LINE_TO_RES.values.forEach { (maleRes, femaleRes) ->
                    clipIds[maleRes] = pool.load(context, maleRes, 1)
                    clipIds[femaleRes] = pool.load(context, femaleRes, 1)
                }
            } catch (_: Throwable) {
                soundPool = null
            }
        }
    }

    fun speak(line: String, speakerName: String = "") {
        if (isMuted) return
        val pool = soundPool ?: return
        val pair = LINE_TO_RES[line] ?: return
        val resId = if (isFemaleName(speakerName)) pair.second else pair.first
        val sampleId = clipIds[resId] ?: return
        try {
            if (lastStreamId != 0) {
                pool.stop(lastStreamId)
            }
            lastStreamId = pool.play(sampleId, 1.0f, 1.0f, 2, 0, 1.0f)
        } catch (_: Throwable) {
            // Ignore playback failures on unsupported environments
        }
    }

    fun release() {
        try {
            soundPool?.release()
        } catch (_: Throwable) {
            // Ignore
        } finally {
            soundPool = null
            clipIds.clear()
            lastStreamId = 0
        }
    }

    companion object {
        private val FEMALE_NAMES = setOf(
            "latoya", "brenda", "ruth", "claudia", "cynthia", "denise", "lucy",
            "felicia", "gloria", "jocelyn", "nancy", "miranda", "monica", "nadine",
            "rhonda", "simone", "teresa", "valerie", "vanessa", "rosa", "yvonne"
        )

        private fun isFemaleName(rawName: String): Boolean {
            val clean = rawName.trim().lowercase()
            return clean in FEMALE_NAMES
        }

        private val LINE_TO_RES: Map<String, Pair<Int, Int>> = mapOf(
            // Group 1: FIRST_SPADE_CUT
            "Hmmm!" to (R.raw.bite_cut_1_m to R.raw.bite_cut_1_f),
            "what you thought!" to (R.raw.bite_cut_2_m to R.raw.bite_cut_2_f),
            "Don't worry about it." to (R.raw.bite_cut_3_m to R.raw.bite_cut_3_f),
            "Did you see that coming?!" to (R.raw.bite_cut_4_m to R.raw.bite_cut_4_f),
            "Yeah, boy!" to (R.raw.bite_cut_5_m to R.raw.bite_cut_5_f),

            // Group 2: OVER_CUT_SPADE
            "Not this time!" to (R.raw.bite_over_1_m to R.raw.bite_over_1_f),
            "Ha! And you just lost one!" to (R.raw.bite_over_2_m to R.raw.bite_over_2_f),
            "Not today!" to (R.raw.bite_over_3_m to R.raw.bite_over_3_f),
            "Eat my shorts!" to (R.raw.bite_over_4_m to R.raw.bite_over_4_f),
            "Yo, calm down, homie." to (R.raw.bite_over_5_m to R.raw.bite_over_5_f),
            "I got you partner!" to (R.raw.bite_over_6_m to R.raw.bite_over_6_f),

            // Group 3: BEAT_AN_ACE
            "I hope you didn't count that." to (R.raw.bite_ace_1_m to R.raw.bite_ace_1_f),
            "You got another book?" to (R.raw.bite_ace_2_m to R.raw.bite_ace_2_f),
            "Hope many ya'll bidded for again?" to (R.raw.bite_ace_3_m to R.raw.bite_ace_3_f),
            "Please tell me ya'll got a plan?" to (R.raw.bite_ace_4_m to R.raw.bite_ace_4_f)
        )
    }
}
