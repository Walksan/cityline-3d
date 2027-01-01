package com.cityline.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import java.util.concurrent.ConcurrentHashMap

data class MusicTrack(
    val id: String,
    val assetPath: String,
    val displayTitle: String
)

data class MusicTrackMeta(
    val title: String,
    val artist: String?
)

object MusicCatalog {
    const val AUTO_TRACK_ID = "auto"

    val tracks: List<MusicTrack> = listOf(
        MusicTrack("neon_city", "music/neon_city.mp3", "Neon City"),
        MusicTrack("nostalgia_quest_ii", "music/nostalgia_quest_ii.mp3", "Nostalgia Quest II"),
        MusicTrack("retro_pulse", "music/retro_pulse.m4a", "Retro Pulse"),
        MusicTrack("screen_door", "music/screen_door.m4a", "Screen Door"),
        MusicTrack("take_the_sky", "music/take_the_sky.m4a", "Take The Sky"),
        MusicTrack("askin_telasi", "music/askin_telasi.mp3", "Aşkın Telaşı"),
        MusicTrack("askin_telasi_drums", "music/askin_telasi_drums.mp3", "Aşkın Telaşı (Drums)"),
        MusicTrack("askin_telasi_other", "music/askin_telasi_other.mp3", "Aşkın Telaşı (Other)"),
        MusicTrack("cityline_mix", "music/cityline_mix.mp3", "Cityline Mix")
    )

    private val metaCache = ConcurrentHashMap<String, MusicTrackMeta>()

    fun byId(id: String): MusicTrack? = tracks.firstOrNull { it.id == id }

    fun readTrackMeta(context: Context, track: MusicTrack): MusicTrackMeta {
        metaCache[track.id]?.let { return it }
        val meta = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                context.assets.openFd(track.assetPath).use { afd ->
                    retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: track.displayTitle
                val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                MusicTrackMeta(title = title, artist = artist)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrDefault(MusicTrackMeta(title = track.displayTitle, artist = null))
        metaCache[track.id] = meta
        return meta
    }
}

/**
 * Background music player backed by Android MediaPlayer reading uncompressed assets/music/.
 * Supports sequential auto-playlist or single-track looping, volume scaling, mute, and pause/resume.
 */
class MusicEngine(private val context: Context) {

    private var player: MediaPlayer? = null
    private var currentAssetPath: String? = null
    private var playlistIndex: Int = 0
    private var activityPaused: Boolean = false
    private var prepared: Boolean = false

    @Volatile
    private var enabled: Boolean = true

    @Volatile
    private var volume: Float = 0.7f

    @Volatile
    private var selectedTrackId: String = MusicCatalog.AUTO_TRACK_ID

    fun applySettings(
        musicEnabled: Boolean,
        musicVolume: Float,
        trackId: String
    ) {
        val clampedVol = musicVolume.coerceIn(0f, 1f)
        val trackChanged = selectedTrackId != trackId
        enabled = musicEnabled
        volume = clampedVol
        selectedTrackId = trackId

        val p = player
        if (p != null && prepared) {
            runCatching { p.setVolume(volume, volume) }
        }

        if (!enabled) {
            runCatching {
                if (player?.isPlaying == true) {
                    player?.pause()
                }
            }
            return
        }

        if (trackChanged || player == null) {
            val target = resolveTargetTrack()
            playTrack(target)
        } else if (!activityPaused) {
            runCatching {
                if (prepared && player?.isPlaying == false) {
                    player?.start()
                }
            }
        }
    }

    fun startIfEnabled() {
        if (!enabled || activityPaused) return
        if (player == null) {
            playTrack(resolveTargetTrack())
        } else if (prepared) {
            runCatching {
                if (player?.isPlaying == false) player?.start()
            }
        }
    }

    fun onPause() {
        activityPaused = true
        runCatching {
            if (player?.isPlaying == true) {
                player?.pause()
            }
        }
    }

    fun onResume() {
        activityPaused = false
        if (enabled) {
            startIfEnabled()
        }
    }

    fun release() {
        prepared = false
        currentAssetPath = null
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    private fun resolveTargetTrack(): MusicTrack {
        return MusicCatalog.byId(selectedTrackId)
            ?: MusicCatalog.tracks.getOrElse(playlistIndex % MusicCatalog.tracks.size) {
                MusicCatalog.tracks.first()
            }
    }

    private fun playTrack(track: MusicTrack) {
        if (currentAssetPath == track.assetPath && player != null) {
            runCatching {
                player?.setVolume(volume, volume)
                if (prepared && enabled && !activityPaused && player?.isPlaying == false) {
                    player?.start()
                }
            }
            return
        }

        release()
        currentAssetPath = track.assetPath
        val newIdx = MusicCatalog.tracks.indexOfFirst { it.id == track.id }
        if (newIdx >= 0) playlistIndex = newIdx

        runCatching {
            val afd = context.assets.openFd(track.assetPath)
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                isLooping = (selectedTrackId != MusicCatalog.AUTO_TRACK_ID)
                setVolume(volume, volume)
                setOnPreparedListener { ready ->
                    if (player === ready) {
                        prepared = true
                        runCatching { ready.setVolume(volume, volume) }
                        if (enabled && !activityPaused) {
                            runCatching { ready.start() }
                        }
                    }
                }
                setOnCompletionListener { finished ->
                    if (player === finished && selectedTrackId == MusicCatalog.AUTO_TRACK_ID) {
                        playlistIndex = (playlistIndex + 1) % MusicCatalog.tracks.size
                        if (enabled && !activityPaused) {
                            playTrack(MusicCatalog.tracks[playlistIndex])
                        }
                    }
                }
                setOnErrorListener { _, _, _ ->
                    prepared = false
                    true
                }
                prepareAsync()
            }
            player = mp
        }
    }
}
