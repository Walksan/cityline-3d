package com.cityline.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.cityline.game.model.GameEvent
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundEngine {
    @Volatile
    var enabled: Boolean = true

    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050
    private var coinStreak = 0
    private var ringStreak = 0
    private val coinNotes = floatArrayOf(659.25f, 783.99f, 880.00f, 1046.50f, 1174.66f, 1318.51f)

    fun play(event: GameEvent) {
        if (!enabled) return
        executor.execute {
            runCatching {
                when (event) {
                    GameEvent.COIN_COLLECTED -> {
                        val freq = coinNotes[coinStreak % coinNotes.size]
                        coinStreak++
                        playTone(freq, 90, 0.19f)
                    }
                    GameEvent.POWERUP_COLLECTED, GameEvent.ACHIEVEMENT_CLAIMED -> {
                        playChord(floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f), 260, 0.24f)
                    }
                    GameEvent.JUMP -> playSweep(260f, 620f, 115, 0.16f)
                    GameEvent.RAMP_LAUNCH -> {
                        ringStreak = 0
                        playSweep(240f, 960f, 220, 0.24f)
                    }
                    GameEvent.SKY_RING_PASSED -> {
                        val freq = coinNotes[(ringStreak + 2) % coinNotes.size] * 1.12f
                        ringStreak++
                        playChord(floatArrayOf(freq, freq * 1.5f), 160, 0.22f)
                    }
                    GameEvent.SLIDE -> playSweep(340f, 140f, 100, 0.15f)
                    GameEvent.LAND -> playTone(140f, 55, 0.12f)
                    GameEvent.CLOSE_CALL -> playTone(1396.9f, 140, 0.21f)
                    GameEvent.PUZZLE_OPEN -> playChord(floatArrayOf(392.0f, 523.25f), 200, 0.18f)
                    GameEvent.PUZZLE_TAP -> playTone(622.25f, 70, 0.18f)
                    GameEvent.PUZZLE_SUCCESS, GameEvent.CITY_TRANSITION,
                    GameEvent.MISSION_SET_COMPLETE, GameEvent.RANDOM_EVENT_CLEAR, GameEvent.BOSS_ESCAPED -> {
                        coinStreak = 0
                        playChord(floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f), 340, 0.25f)
                    }
                    GameEvent.RANDOM_EVENT_START -> playSweep(300f, 540f, 220, 0.20f)
                    GameEvent.ZONE_CHANGED -> playChord(floatArrayOf(587.33f, 880.0f), 190, 0.20f)
                    GameEvent.BOSS_LOCK_FIRE -> playSweep(880f, 210f, 160, 0.22f)
                    GameEvent.REVIVE_USED -> playSweep(340f, 880f, 240, 0.22f)
                    GameEvent.OBSTACLE_SMASH -> playSweep(190f, 72f, 155, 0.25f)
                    GameEvent.CRASH_BOUNCE -> playTone(112f, 95, 0.23f)
                    GameEvent.DISASTER_EARTHQUAKE -> playNoiseBurst(500, 0.09f, 0.04f, 46f, 0.30f)
                    GameEvent.BUILDING_CRACK -> playNoiseBurst(135, 0.46f, 0.12f, 155f, 0.22f)
                    GameEvent.BUILDING_COLLAPSE -> playNoiseBurst(380, 0.28f, 0.05f, 56f, 0.30f)
                    GameEvent.DISASTER_FLOOD -> playNoiseBurst(440, 0.14f, 0.34f, 92f, 0.25f)
                    GameEvent.WATER_SPLASH -> playNoiseBurst(210, 0.40f, 0.08f, 110f, 0.24f)
                    GameEvent.RUBBLE_VAULT -> playChord(floatArrayOf(659.25f, 987.77f, 1318.51f), 170, 0.22f)
                    GameEvent.UNIVERSE_SHIFT -> {
                        playSweep(210f, 1080f, 260, 0.22f)
                        playChord(floatArrayOf(523.25f, 698.46f, 1046.5f, 1396.9f), 340, 0.25f)
                    }
                    GameEvent.PUZZLE_FAIL, GameEvent.SHIELD_BREAK, GameEvent.CRASH_OFFER_REVIVE -> {
                        coinStreak = 0
                        playSweep(240f, 95f, 220, 0.24f)
                    }
                    GameEvent.GAME_OVER -> {
                        coinStreak = 0
                        playChord(floatArrayOf(220f, 261.63f, 329.63f), 360, 0.20f)
                    }
                }
            }
        }
    }

    private fun playTone(freq: Float, durationMs: Int, volume: Float) {
        val count = (sampleRate * durationMs) / 1000
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 19.0).toFloat() * (1f - exp(-t * 250.0).toFloat())
            val wave = sin(2.0 * PI * freq * t).toFloat() * 0.8f +
                sin(2.0 * PI * (freq * 2.0) * t).toFloat() * 0.2f
            pcm[i] = (wave * env * volume * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        writePcm(pcm)
    }

    private fun playChord(freqs: FloatArray, durationMs: Int, volume: Float) {
        val count = (sampleRate * durationMs) / 1000
        val pcm = ShortArray(count)
        val norm = volume / freqs.size
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 9.0).toFloat() * (1f - exp(-t * 200.0).toFloat())
            var sum = 0f
            for (f in freqs) sum += sin(2.0 * PI * f * t).toFloat()
            pcm[i] = (sum * env * norm * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        writePcm(pcm)
    }

    private fun playSweep(startFreq: Float, endFreq: Float, durationMs: Int, volume: Float) {
        val count = (sampleRate * durationMs) / 1000
        val pcm = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val frac = i.toFloat() / count
            val f = startFreq + (endFreq - startFreq) * frac
            phase += 2.0 * PI * f / sampleRate
            val env = (1f - frac) * (1f - exp(-frac * 28.0).toFloat())
            pcm[i] = (sin(phase).toFloat() * env * volume * Short.MAX_VALUE)
                .toInt().coerceIn(-32767, 32767).toShort()
        }
        writePcm(pcm)
    }

    private fun playNoiseBurst(
        durationMs: Int,
        startCutoff: Float,
        endCutoff: Float,
        rumbleFreq: Float,
        volume: Float
    ) {
        val count = (sampleRate * durationMs) / 1000
        val pcm = ShortArray(count)
        var seed = 0x13579BDF
        var lp = 0f
        var phase = 0.0
        for (i in 0 until count) {
            val frac = i.toFloat() / count
            val t = i.toFloat() / sampleRate
            seed = seed * 1664525 + 1013904223
            val noise = ((seed ushr 16) and 0xFFFF) / 32768f - 1f
            val alpha = (startCutoff + (endCutoff - startCutoff) * frac).coerceIn(0.02f, 0.85f)
            lp += alpha * (noise - lp)
            val sub = if (rumbleFreq > 0f) {
                phase += 2.0 * PI * rumbleFreq / sampleRate
                sin(phase).toFloat() * 0.42f * (1f - frac * 0.55f)
            } else {
                0f
            }
            val env = (1f - exp(-t * 140.0).toFloat()) * exp(-frac * 3.1).toFloat()
            val sample = (lp * 0.85f + sub) * env * volume
            pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        writePcm(pcm)
    }

    private fun writePcm(pcm: ShortArray) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(((pcm.size * 1000L) / sampleRate) + 12L)
        } finally {
            track.stop()
            track.release()
        }
    }

    fun release() {
        executor.shutdownNow()
    }
}
