package com.cityline.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.cityline.game.model.GameEvent
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Low-latency 8-voice polyphonic real-time PCM software mixer over a single
 * persistent AudioTrack(MODE_STREAM). Fixes Android MODE_STATIC short-buffer
 * silence bugs, avoids AudioTrack instance exhaustion, and eliminates queue lag
 * when coins, splashes, earthquakes, and portal warps overlap!
 */
class SoundEngine {
    @Volatile
    var enabled: Boolean = true
        set(value) {
            field = value
            if (!value) clearVoices()
        }

    private val sampleRate = 22050
    private var coinStreak = 0
    private var ringStreak = 0
    private val coinNotes = floatArrayOf(659.25f, 783.99f, 880.00f, 1046.50f, 1174.66f, 1318.51f)

    private class Voice(val pcm: ShortArray, var pos: Int = 0)

    private val voiceLock = Object()
    private val voices = ArrayList<Voice>(8)
    @Volatile
    private var running = true
    @Volatile
    private var paused = false

    private val mixerThread = Thread({ runMixerLoop() }, "CitylineAudioMixer").apply {
        isDaemon = true
        priority = Thread.MAX_PRIORITY - 1
        start()
    }

    fun play(event: GameEvent) {
        if (!enabled || paused || !running) return
        when (event) {
            GameEvent.COIN_COLLECTED -> {
                val freq = coinNotes[coinStreak % coinNotes.size]
                coinStreak++
                enqueueVoice(genTone(freq, 90, 0.22f))
            }
            GameEvent.POWERUP_COLLECTED, GameEvent.ACHIEVEMENT_CLAIMED -> {
                enqueueVoice(genChord(floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f), 260, 0.26f))
            }
            GameEvent.JUMP -> enqueueVoice(genSweep(260f, 620f, 115, 0.19f))
            GameEvent.RAMP_LAUNCH -> {
                ringStreak = 0
                enqueueVoice(genSweep(240f, 960f, 220, 0.26f))
            }
            GameEvent.SKY_RING_PASSED -> {
                val freq = coinNotes[(ringStreak + 2) % coinNotes.size] * 1.12f
                ringStreak++
                enqueueVoice(genChord(floatArrayOf(freq, freq * 1.5f), 160, 0.24f))
            }
            GameEvent.SLIDE -> enqueueVoice(genSweep(340f, 140f, 100, 0.18f))
            GameEvent.LAND -> enqueueVoice(genTone(140f, 60, 0.15f))
            GameEvent.CLOSE_CALL -> enqueueVoice(genTone(1396.9f, 140, 0.23f))
            GameEvent.PUZZLE_OPEN -> enqueueVoice(genChord(floatArrayOf(392.0f, 523.25f), 200, 0.20f))
            GameEvent.PUZZLE_TAP -> enqueueVoice(genTone(622.25f, 75, 0.20f))
            GameEvent.PUZZLE_SUCCESS, GameEvent.CITY_TRANSITION,
            GameEvent.MISSION_SET_COMPLETE, GameEvent.RANDOM_EVENT_CLEAR, GameEvent.BOSS_ESCAPED -> {
                coinStreak = 0
                enqueueVoice(genChord(floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f), 340, 0.28f))
            }
            GameEvent.RANDOM_EVENT_START -> enqueueVoice(genSweep(300f, 540f, 220, 0.22f))
            GameEvent.ZONE_CHANGED -> enqueueVoice(genChord(floatArrayOf(587.33f, 880.0f), 190, 0.22f))
            GameEvent.BOSS_LOCK_FIRE -> enqueueVoice(genSweep(880f, 210f, 160, 0.24f))
            GameEvent.REVIVE_USED -> enqueueVoice(genSweep(340f, 880f, 240, 0.24f))
            GameEvent.OBSTACLE_SMASH -> enqueueVoice(genSweep(190f, 72f, 155, 0.28f))
            GameEvent.CRASH_BOUNCE -> enqueueVoice(genTone(112f, 95, 0.25f))
            GameEvent.DISASTER_EARTHQUAKE -> enqueueVoice(genNoiseBurst(500, 0.09f, 0.04f, 46f, 0.34f))
            GameEvent.BUILDING_CRACK -> enqueueVoice(genNoiseBurst(135, 0.46f, 0.12f, 155f, 0.25f))
            GameEvent.BUILDING_COLLAPSE -> enqueueVoice(genNoiseBurst(380, 0.28f, 0.05f, 56f, 0.34f))
            GameEvent.DISASTER_FLOOD -> enqueueVoice(genNoiseBurst(440, 0.14f, 0.34f, 92f, 0.28f))
            GameEvent.WATER_SPLASH -> enqueueVoice(genNoiseBurst(210, 0.40f, 0.08f, 110f, 0.27f))
            GameEvent.RUBBLE_VAULT -> enqueueVoice(genChord(floatArrayOf(659.25f, 987.77f, 1318.51f), 170, 0.25f))
            GameEvent.UNIVERSE_SHIFT -> {
                enqueueVoice(genSweep(210f, 1080f, 260, 0.24f))
                enqueueVoice(genChord(floatArrayOf(523.25f, 698.46f, 1046.5f, 1396.9f), 340, 0.26f))
            }
            GameEvent.PUZZLE_FAIL, GameEvent.SHIELD_BREAK, GameEvent.CRASH_OFFER_REVIVE -> {
                coinStreak = 0
                enqueueVoice(genSweep(240f, 95f, 220, 0.26f))
            }
            GameEvent.GAME_OVER -> {
                coinStreak = 0
                enqueueVoice(genChord(floatArrayOf(220f, 261.63f, 329.63f), 360, 0.22f))
            }
        }
    }

    fun onPause() {
        paused = true
        clearVoices()
    }

    fun onResume() {
        paused = false
        synchronized(voiceLock) { voiceLock.notifyAll() }
    }

    private fun clearVoices() {
        synchronized(voiceLock) {
            voices.clear()
        }
    }

    private fun enqueueVoice(pcm: ShortArray) {
        synchronized(voiceLock) {
            if (voices.size >= 8) {
                voices.removeAt(0)
            }
            voices.add(Voice(pcm))
            voiceLock.notifyAll()
        }
    }

    private fun runMixerLoop() {
        var track: AudioTrack? = null
        val chunkFrames = 512
        val mixBuf = ShortArray(chunkFrames)

        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(chunkFrames * 2)
            track = AudioTrack.Builder()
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
                .setBufferSizeInBytes(maxOf(minBuf, chunkFrames * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            var playing = false
            while (running) {
                var hasAudio = false
                synchronized(voiceLock) {
                    while (running && (paused || voices.isEmpty())) {
                        if (playing) {
                            runCatching { track.pause(); track.flush() }
                            playing = false
                        }
                        voiceLock.wait(250L)
                    }
                    if (!running) return
                    mixBuf.fill(0)
                    var i = 0
                    while (i < voices.size) {
                        val v = voices[i]
                        val rem = v.pcm.size - v.pos
                        val n = minOf(chunkFrames, rem)
                        for (s in 0 until n) {
                            val sum = mixBuf[s].toInt() + v.pcm[v.pos + s].toInt()
                            mixBuf[s] = sum.coerceIn(-32767, 32767).toShort()
                        }
                        v.pos += n
                        if (v.pos >= v.pcm.size) {
                            voices.removeAt(i)
                        } else {
                            i++
                        }
                        hasAudio = true
                    }
                }
                if (hasAudio && running && !paused) {
                    if (!playing) {
                        runCatching { track.play() }
                        playing = true
                    }
                    track.write(mixBuf, 0, chunkFrames)
                }
            }
        } catch (_: Throwable) {
            // Gracefully ignore audio hardware teardown exceptions
        } finally {
            runCatching {
                track?.stop()
                track?.release()
            }
        }
    }

    private fun genTone(freq: Float, durationMs: Int, volume: Float): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 19.0).toFloat() * (1f - exp(-t * 250.0).toFloat())
            val wave = sin(2.0 * PI * freq * t).toFloat() * 0.8f +
                sin(2.0 * PI * (freq * 2.0) * t).toFloat() * 0.2f
            pcm[i] = (wave * env * volume * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun genChord(freqs: FloatArray, durationMs: Int, volume: Float): ShortArray {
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
        return pcm
    }

    private fun genSweep(startFreq: Float, endFreq: Float, durationMs: Int, volume: Float): ShortArray {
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
        return pcm
    }

    private fun genNoiseBurst(
        durationMs: Int,
        startCutoff: Float,
        endCutoff: Float,
        rumbleFreq: Float,
        volume: Float
    ): ShortArray {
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
        return pcm
    }

    fun release() {
        running = false
        synchronized(voiceLock) {
            voices.clear()
            voiceLock.notifyAll()
        }
        mixerThread.interrupt()
    }
}
