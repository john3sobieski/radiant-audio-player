package com.example.localplayer

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import java.util.concurrent.CopyOnWriteArrayList

/** Power efficiency mode. The default is [OFF]: everything works as usual. */
enum class PowerMode(@StringRes val label: Int, @StringRes val description: Int) {
    OFF(R.string.power_off, R.string.power_off_desc),
    MEDIUM(R.string.power_medium, R.string.power_medium_desc),
    INTENSIVE(R.string.power_intensive, R.string.power_intensive_desc),
}

/**
 * Single source of truth for power saving.
 *
 *  - [mode] is Compose state: the UI that reads it redraws itself when the mode changes;
 *  - [intensiveNow] is the same value for the audio thread and the service (a plain volatile field, no Compose snapshot access);
 *  - listeners ([addListener]) are for the playback service: to recompute volume and audio route.
 *
 * About WakeLock: during playback the app has no WakeLocks, no keepScreenOn and no FLAG_KEEP_SCREEN_ON, and
 * ExoPlayer has no setWakeMode enabled, so the screen goes off during playback anyway. The only exception is [StemService]:
 * while stems are being created it holds a partial CPU wake lock (without it, with the screen off the work slows down
 * several times over) and releases it right when done.
 */
object PowerSave {

    /** Maximum player volume in intensive mode (a fraction of normal). */
    const val VOLUME_CAP = 0.4f

    private val state = mutableStateOf(PowerMode.OFF)
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private var loaded = false

    @Volatile
    var intensiveNow = false
        private set

    @Volatile
    var reduceNow = false
        private set

    /** Current mode (read in Compose). */
    val mode: PowerMode get() = state.value

    /** Medium or intensive: animations are cut down. Read in Compose and in regular code. */
    val reduceMotion: Boolean get() = state.value != PowerMode.OFF

    /** Intensive mode (read in Compose). */
    val intensive: Boolean get() = state.value == PowerMode.INTENSIVE

    /** Player volume limit: 1 means no limit. */
    val volumeCap: Float get() = if (intensiveNow) VOLUME_CAP else 1f

    /** How often (ms) to update progress indicators and the lyrics line highlight; 0 means every frame, as before. */
    fun progressTickMs(): Long = when (mode) {
        PowerMode.OFF -> 0L
        PowerMode.MEDIUM -> 250L
        PowerMode.INTENSIVE -> 1000L
    }

    /** Position polling period for synced lyrics. */
    fun lyricsTickMs(): Long = when (mode) {
        PowerMode.OFF -> 100L
        PowerMode.MEDIUM -> 150L
        PowerMode.INTENSIVE -> 300L
    }

    /** How many library pages to build ahead (on both sides of the current one). */
    // In normal mode all four pages are built ahead: otherwise when jumping across several tabs
    // (for example "Playlists" → "Tracks") a heavy page is built right while passing by "Queues"
    // and the animation stutters.
    fun pagerBeyondCount(): Int = if (intensive) 0 else 3

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val saved = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getString("power_mode", null)
        val m = runCatching { PowerMode.valueOf(saved ?: "") }.getOrDefault(PowerMode.OFF)
        publish(m)
    }

    /** Changes the mode, saves it and notifies audio and the service. Call from the main thread. */
    fun set(ctx: Context, m: PowerMode) {
        load(ctx)
        if (state.value == m) return
        ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .edit().putString("power_mode", m.name).apply()
        publish(m)
        // The audio handler rebuilds the filters (they are disabled in intensive mode) and applies mono
        AudioFx.refresh()
        listeners.forEach { it() }
    }

    private fun publish(m: PowerMode) {
        intensiveNow = m == PowerMode.INTENSIVE
        reduceNow = m != PowerMode.OFF
        state.value = m
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
}

// ---------------------------------------------------------------------
// Animations that "turn themselves off" in power saving modes.
// Instead of tween/spring the whole UI uses mtween/mspring: in medium and intensive mode they
// return an instant transition (snap), i.e. the state changes immediately, with no frame-by-frame animation.
// ---------------------------------------------------------------------

fun calmEnter(normal: EnterTransition): EnterTransition =
    if (PowerSave.reduceMotion) EnterTransition.None else normal

fun calmExit(normal: ExitTransition): ExitTransition =
    if (PowerSave.reduceMotion) ExitTransition.None else normal

/** Duration of the short fade-in that remains for screen transitions in power saving modes. */
const val QUICK_FADE_MS = 90

fun <T> mtween(
    durationMillis: Int = 300,
    delayMillis: Int = 0,
    easing: Easing = FastOutSlowInEasing,
): FiniteAnimationSpec<T> =
    if (PowerSave.reduceMotion) snap() else tween(durationMillis, delayMillis, easing)

fun <T> mspring(
    dampingRatio: Float = Spring.DampingRatioNoBouncy,
    stiffness: Float = Spring.StiffnessMedium,
    visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> =
    if (PowerSave.reduceMotion) snap() else spring(dampingRatio, stiffness, visibilityThreshold)
