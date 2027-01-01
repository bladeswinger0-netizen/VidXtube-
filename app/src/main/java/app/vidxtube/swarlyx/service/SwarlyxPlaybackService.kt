package app.vidxtube.swarlyx.service

import android.app.PendingIntent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.vidxtube.core.player.AudioEngineEffects
import app.vidxtube.core.player.PlaybackCommands
import app.vidxtube.core.player.SabrPlaybackSourceFactory
import app.vidxtube.core.model.AudioEnginePreset
import app.vidxtube.core.model.AudioEqualizerBands

/** Dedicated audio-only session. It never shares a Player with VidxLY. */
@UnstableApi
class SwarlyxPlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var effects: AudioEngineEffects? = null
    private var dynamics: StudioDynamicsController? = null
    private var effectsSessionId: Int = 0
    private var preset = AudioEnginePreset.FLAT
    private var customGains: List<Int>? = null
    private var preampMillibels = 0
    private val audioPrefs by lazy { getSharedPreferences("dhwyani_audio_engine", MODE_PRIVATE) }

    companion object {
        const val SESSION_ID = "swarlyx_session"
        const val NOTIFICATION_ID = 1002
        const val CHANNEL_ID = "swarlyx_audio_channel"
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Swarlyx music playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Playback controls and status for Swarlyx"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        preset = AudioEnginePreset.fromId(audioPrefs.getString("preset", AudioEnginePreset.FLAT.name))
        customGains = parseCustomGains(audioPrefs.getString(PlaybackCommands.EXTRA_CUSTOM_EQ, null))
        preampMillibels = audioPrefs.getInt(PlaybackCommands.EXTRA_AUDIO_PREAMP, 0).coerceIn(-1_200, 0)
        val exo = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(audio, true)
            setHandleAudioBecomingNoisy(true)
            addListener(object : androidx.media3.common.Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    syncEffects(audioSessionId)
                }
            })
        }
        val launch = PendingIntent.getActivity(
            this, 2,
            Intent().setClassName(this, "app.vidxtube.MainActivity")
                .putExtra("open_surface", "swarlyx")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, exo)
            .setId(SESSION_ID)
            .setSessionActivity(launch)
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setNotificationId(NOTIFICATION_ID)
                .setChannelId(CHANNEL_ID)
                .build()
        )
        player = exo
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == PlaybackCommands.ACTION_PLAY_SWARLYX_SABR) {
            val registryId = intent.getStringExtra(PlaybackCommands.EXTRA_SABR_REGISTRY_ID)
            val metadata = PlaybackCommands.takeSwarlyxSabrMetadata(registryId)
            val mediaUri = intent.getStringExtra(PlaybackCommands.EXTRA_MEDIA_URI)
                ?.takeIf { it.startsWith("sabr://") }
            val active = player
            if (metadata == null || active == null || mediaUri == null) {
                metadata?.clearProofToken()
                PlaybackCommands.discardSwarlyxSabrMetadata(registryId)
                active?.stop()
                active?.clearMediaItems()
                return START_NOT_STICKY
            }
            val mediaId = intent.getStringExtra(PlaybackCommands.EXTRA_MEDIA_ID)?.takeIf(String::isNotBlank) ?: mediaUri
            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(intent.getStringExtra(PlaybackCommands.EXTRA_TITLE).orEmpty())
            intent.getStringExtra(PlaybackCommands.EXTRA_ARTIST)?.let(metadataBuilder::setArtist)
            intent.getStringExtra(PlaybackCommands.EXTRA_ARTWORK_URI)?.takeIf(String::isNotBlank)
                ?.let { metadataBuilder.setArtworkUri(android.net.Uri.parse(it)) }
            val item = MediaItem.Builder()
                .setMediaId(mediaId)
                .setUri(mediaUri)
                .setMediaMetadata(metadataBuilder.build())
                .build()
            try {
                val source = SabrPlaybackSourceFactory.create(this, metadata, item)
                active.setMediaSource(source, intent.getLongExtra(PlaybackCommands.EXTRA_START_POSITION, 0L).coerceAtLeast(0L))
                active.prepare()
                active.playWhenReady = true
                active.play()
            } catch (failure: Exception) {
                metadata.clearProofToken()
                active.stop()
                active.clearMediaItems()
            }
            return START_NOT_STICKY
        }
        when (intent?.action) {
            PlaybackCommands.ACTION_SET_AUDIO_ENGINE_PRESET -> {
                preset = AudioEnginePreset.fromId(intent.getStringExtra(PlaybackCommands.EXTRA_AUDIO_ENGINE_PRESET))
                customGains = null
                audioPrefs.edit().putString("preset", preset.name).remove(PlaybackCommands.EXTRA_CUSTOM_EQ).apply()
                applyEffects()
            }
            PlaybackCommands.ACTION_SET_CUSTOM_EQ -> {
                parseCustomGains(intent.getStringExtra(PlaybackCommands.EXTRA_CUSTOM_EQ))?.let { gains ->
                    customGains = gains
                    audioPrefs.edit().putString(PlaybackCommands.EXTRA_CUSTOM_EQ, gains.joinToString(",")).apply()
                    applyEffects()
                }
            }
            PlaybackCommands.ACTION_SET_AUDIO_PREAMP -> {
                preampMillibels = intent.getIntExtra(PlaybackCommands.EXTRA_AUDIO_PREAMP, 0).coerceIn(-1_200, 0)
                audioPrefs.edit().putInt(PlaybackCommands.EXTRA_AUDIO_PREAMP, preampMillibels).apply()
                applyEffects()
            }
        }
        return START_NOT_STICKY
    }

    private fun syncEffects(audioSessionId: Int) {
        if (audioSessionId <= 0) {
            runCatching { effects?.release() }
            runCatching { dynamics?.release() }
            effects = null
            dynamics = null
            effectsSessionId = 0
            return
        }
        if (effectsSessionId != audioSessionId) {
            runCatching { effects?.release() }
            runCatching { dynamics?.release() }
            effects = runCatching { AudioEngineEffects(audioSessionId) }.getOrNull()
            // OEMs may reject DynamicsProcessing; EQ and playback continue normally.
            dynamics = runCatching { StudioDynamicsController(audioSessionId) }.getOrNull()
            effectsSessionId = audioSessionId
        }
        applyEffects()
    }

    private fun applyEffects() {
        runCatching {
            customGains?.let { gains ->
                effects?.applyCustom(gains, preampMillibels)
            } ?: effects?.apply(preset, preampMillibels)
        }.onFailure {
            runCatching { effects?.release() }
            effects = null
            // Keep DynamicsProcessing independent from a failing OEM equalizer.
        }
    }

    private fun parseCustomGains(encoded: String?): List<Int>? {
        val values = encoded?.split(',')?.mapNotNull(String::toIntOrNull) ?: return null
        return AudioEqualizerBands.normalize(values)
    }

    override fun onDestroy() {
        PlaybackCommands.clearSwarlyxSabrHandoffs()
        runCatching { effects?.release() }
        runCatching { dynamics?.release() }
        effects = null
        dynamics = null
        effectsSessionId = 0

        // The MediaSession owns the player connection; release the session before its player.
        runCatching { session?.release() }
        session = null
        runCatching { player?.release() }
        player = null
        super.onDestroy()
    }
}
