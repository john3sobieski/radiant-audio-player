package com.example.localplayer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Background playback: notification, lock screen buttons, headset. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var fader: FadingPlayer? = null
    private var exo: ExoPlayer? = null

    // ---- Power saving: volume and audio route ----
    private var audioManager: AudioManager? = null
    private var routeCallbackRegistered = false
    private val routeCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = applyRoute()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = applyRoute()
    }
    private val powerListener: () -> Unit = {
        fader?.refreshVolume()
        updateRouting()
    }

    override fun onCreate() {
        super.onCreate()
        PowerSave.load(this)
        AudioFx.load(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        // Own audio output: effects (equalizer, mono, normalization) and high-quality speed change
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink? =
                DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    // We compute speed ourselves (TimeStretch.kt), not via AudioTrack or the built-in Sonic
                    .setEnableAudioTrackPlaybackParams(false)
                    .setAudioProcessorChain(SpeedAudioProcessorChain(AudioFxProcessor()))
                    .build()
        }.apply {
            // Hooks up the FFmpeg decoder (ALAC) if its AAR is in the build; FFmpeg goes before the system decoders: some phones have their own ALAC decoder that crashes; FFmpeg does not take other formats because it is built with ALAC only
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        }

        val player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        exo = player

        // Saved playback speed (changed with the Speed button in the player)
        player.playbackParameters = PlaybackParameters(AudioFx.effectiveSpeed())

        // "Equalizer per track" mode: on track change we apply its curve.
        // We do this here, in the service, so it works even when the app UI is closed.
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                AudioFx.setCurrentUri(mediaItem?.mediaId?.takeIf { it.isNotEmpty() })
            }
        })

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // All commands (in-app buttons, notification, headset) go through a wrapper with smooth volume
        fader = FadingPlayer(player)
        session = MediaSession.Builder(this, fader!!).setSessionActivity(openApp).build()

        PowerSave.addListener(powerListener)
        updateRouting()
    }

    /**
     * Intensive mode: sound goes only to wired headphones / USB audio, and if there are none, to the phone speaker.
     * Bluetooth is not used at all (radio transmission noticeably drains the battery of both phone and headphones).
     * The connection callback is registered only in intensive mode, so it does not wake the CPU the rest of the time.
     */
    private fun updateRouting() {
        val am = audioManager ?: return
        if (PowerSave.intensiveNow) {
            if (!routeCallbackRegistered) {
                am.registerAudioDeviceCallback(routeCallback, Handler(Looper.getMainLooper()))
                routeCallbackRegistered = true
            }
            applyRoute()
        } else {
            if (routeCallbackRegistered) {
                am.unregisterAudioDeviceCallback(routeCallback)
                routeCallbackRegistered = false
            }
            exo?.setPreferredAudioDevice(null)
        }
    }

    private fun applyRoute() {
        val am = audioManager ?: return
        val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val wired = outs.firstOrNull { it.type in WIRED_TYPES }
        val speaker = outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        exo?.setPreferredAudioDevice(wired ?: speaker)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        PowerSave.removeListener(powerListener)
        if (routeCallbackRegistered) {
            audioManager?.unregisterAudioDeviceCallback(routeCallback)
            routeCallbackRegistered = false
        }
        exo = null
        fader?.cancelFades()
        fader = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private companion object {
        val WIRED_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
        )
    }
}

/**
 * Smooth start and stop: on start the volume quickly ramps up from zero, on pause it fades the same way,
 * and only after that does playback actually stop. Volume is changed at the player level
 * (does not affect system volume and audio processing). A track change during playback is not affected.
 */
private class FadingPlayer(private val exo: ExoPlayer) : ForwardingPlayer(exo) {

    private val handler = Handler(Looper.getMainLooper())
    /** Smooth start/stop level (0...1). Actual player volume = level × power saving limit. */
    private var level = 1f
    private var ramp: Runnable? = null
    private var fadeInPending = false
    private var pausePending = false

    private val fadeInFallback = Runnable {
        // Sound never started (for example a file error): do not leave the player at zero volume
        if (fadeInPending) {
            fadeInPending = false
            rampTo(1f, FADE_IN_MS)
        }
    }

    private fun setLevel(v: Float) {
        level = v
        exo.volume = v * PowerSave.volumeCap
    }

    /** Applies the current volume limit (when the power saving mode changes). */
    fun refreshVolume() {
        exo.volume = level * PowerSave.volumeCap
    }

    init {
        refreshVolume()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && fadeInPending) {
                    fadeInPending = false
                    handler.removeCallbacks(fadeInFallback)
                    rampTo(1f, FADE_IN_MS)
                }
            }
        })
    }

    override fun play() {
        if (pausePending) {
            // Pause has not happened yet: smoothly restore volume from the current level
            cancelFades(resetVolume = false)
            super.play()
            rampTo(1f, FADE_IN_MS)
            return
        }
        cancelFades()
        if (exo.playWhenReady) {
            setLevel(1f)
            super.play()
        } else {
            // Start from pause or stop: begin from silence, the ramp starts when sound actually begins
            setLevel(0f)
            fadeInPending = true
            handler.postDelayed(fadeInFallback, FADE_IN_FALLBACK_MS)
            super.play()
        }
    }

    override fun pause() {
        if (pausePending) return
        if (!exo.isPlaying) {
            cancelFades()
            super.pause()
            return
        }
        cancelFades(resetVolume = false) // if a ramp-up was in progress, we go down from the current level, without a jump
        pausePending = true
        rampTo(0f, FADE_OUT_MS) {
            pausePending = false
            exo.pause()
            setLevel(1f)
        }
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) play() else pause()
    }

    override fun stop() {
        cancelFades()
        super.stop()
    }

    /** Cancels the current volume change; by default restores normal volume. */
    fun cancelFades(resetVolume: Boolean = true) {
        ramp?.let { handler.removeCallbacks(it) }
        ramp = null
        handler.removeCallbacks(fadeInFallback)
        fadeInPending = false
        pausePending = false
        if (resetVolume) setLevel(1f)
    }

    private fun rampTo(target: Float, durationMs: Long, onEnd: (() -> Unit)? = null) {
        ramp?.let { handler.removeCallbacks(it) }
        val from = level
        val start = SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                val f = ((SystemClock.uptimeMillis() - start).toFloat() / durationMs).coerceIn(0f, 1f)
                setLevel(from + (target - from) * f)
                if (f < 1f) {
                    // In power saving modes the volume changes less often: fewer CPU wakeups
                    handler.postDelayed(this, if (PowerSave.reduceNow) STEP_ECO_MS else STEP_MS)
                } else {
                    ramp = null
                    onEnd?.invoke()
                }
            }
        }
        ramp = step
        handler.post(step)
    }

    private companion object {
        const val FADE_IN_MS = 300L
        const val FADE_OUT_MS = 250L
        const val FADE_IN_FALLBACK_MS = 2000L
        const val STEP_MS = 16L
        const val STEP_ECO_MS = 40L
    }
}
