package com.example.localplayer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tanh

/** Equalizer mode. */
enum class EqMode {
    /** Equalizer is off. */
    OFF,

    /** One curve for all tracks. */
    GLOBAL,

    /** Each track has its own curve (stored permanently). */
    PER_TRACK,
}

/**
 * Single store of sound settings and their "effective" values for the audio processor.
 *
 * Rules maintained at the UI and ViewModel level:
 *  - bass, treble and the subsonic filter work independently of the equalizer (in any of its modes) and of each other;
 *  - the global curve and per-track curves are stored independently and are not erased when the mode changes.
 *
 * All changes are made from the main thread. The audio processor (audio thread) reads only
 * [gains], [bassDb] and [version], so arrays are never modified in place but replaced entirely.
 */
object AudioFx {
    const val BANDS = 12
    const val EQ_RANGE_DB = 12f
    const val BASS_MAX_DB = 15f
    const val TREBLE_MAX_DB = 15f

    /** Subsonic filter intensity, in percent. */
    const val SUB_MAX = 100f

    /**
     * Speed slider position: −2...+2 in steps of 0.1. Shown as a multiplier:
     * 0 = normal speed (1x), +2 = 3 times faster (3x), −2 = 3 times slower (−3x).
     */
    const val SPEED_MIN = -2f
    const val SPEED_MAX = 2f

    /** Actual player speed for a slider position: faster is 1+t, slower is 1/(1+|t|). */
    fun speedFromPos(t: Float): Float = if (t >= 0f) 1f + t else 1f / (1f - t)

    /** Multiplier shown to the user: 1...3 is speed-up, −1...−3 is slow-down by a factor of N. */
    fun speedLabelValue(t: Float): Float = if (t >= 0f) 1f + t else t - 1f

    val BAND_FREQS = floatArrayOf(32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 3500f, 6000f, 9000f, 12500f, 16000f)
    /** Band labels without a unit; from [BAND_KHZ_FROM] on they are kilohertz (`R.string.eq_khz_suffix` is appended). */
    val BAND_LABELS = listOf("32", "64", "125", "250", "500", "1", "2", "3.5", "6", "9", "12", "16")
    const val BAND_KHZ_FROM = 5

    /** The Q of each band is chosen by the distance to its neighbors so that bands overlap evenly. */
    val BAND_Q = DoubleArray(BANDS) { i ->
        val f = BAND_FREQS[i].toDouble()
        val lo = if (i > 0) BAND_FREQS[i - 1].toDouble() else f / 2
        val hi = if (i < BANDS - 1) BAND_FREQS[i + 1].toDouble() else f * 2
        val octaves = ln(hi / lo) / ln(2.0) / 2
        1.0 / (2.0 * sinh(ln(2.0) / 2.0 * octaves))
    }

    private val ZERO = FloatArray(BANDS)

    // ---------- Settings read by the audio processor ----------
    @Volatile var mono = false
    @Volatile var normalize = false

    /** Effective equalizer curve (dB per band). Replaced entirely. */
    @Volatile var gains: FloatArray = ZERO
        private set

    /** Effective bass gain in dB (0 if off or unavailable). */
    @Volatile var bassDb = 0f
        private set

    /** Effective treble gain in dB (0 if off). */
    @Volatile var trebleDb = 0f
        private set

    /** Effective subsonic filter intensity, 0...100 (0 if off). */
    @Volatile var subIntensity = 0f
        private set

    /** Incremented on every change of [gains] / [bassDb] / [trebleDb] / [subIntensity], so the processor recomputes the filters. */
    @Volatile var version = 0
        private set

    // ---------- Persistent state ----------
    @Volatile var eqMode = EqMode.OFF
    var bassEnabled = false
    var bassLevel = 6f
    var trebleEnabled = false
    var trebleLevel = 6f
    var subEnabled = false
    var subLevel = 50f
    var speedEnabled = false
    var speedLevel = 0f // slider position, see SPEED_MIN

    /** Speed the player is playing at right now (1x if the effect is off). */
    fun effectiveSpeed(): Float = if (speedEnabled && !PowerSave.intensiveNow) speedFromPos(speedLevel) else 1f

    var globalGains: FloatArray = ZERO
        private set

    private val trackGains = HashMap<String, FloatArray>()

    /** Tracks the global curve is NOT applied to: in "all tracks" mode they play with their own curve. */
    private val globalExcluded = HashSet<String>()

    @Volatile var currentUri: String? = null
        private set

    private var appCtx: Context? = null
    private var loaded = false
    private val io = Executors.newSingleThreadExecutor()

    // ---------- Loading and saving ----------

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val app = ctx.applicationContext
        appCtx = app

        val p = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        mono = p.getBoolean("mono", false)
        normalize = p.getBoolean("normalize", false)
        eqMode = runCatching { EqMode.valueOf(p.getString("eq_mode", "OFF") ?: "OFF") }.getOrDefault(EqMode.OFF)
        bassEnabled = p.getBoolean("bass_enabled", false)
        bassLevel = p.getFloat("bass_db", 6f).coerceIn(0f, BASS_MAX_DB)
        trebleEnabled = p.getBoolean("treble_enabled", false)
        trebleLevel = p.getFloat("treble_db", 6f).coerceIn(0f, TREBLE_MAX_DB)
        subEnabled = p.getBoolean("sub_enabled", false)
        subLevel = p.getFloat("sub_level", 50f).coerceIn(0f, SUB_MAX)
        speedEnabled = p.getBoolean("speed_enabled", false)
        speedLevel = p.getFloat("speed_pos", 0f).coerceIn(SPEED_MIN, SPEED_MAX)
        globalGains = parseGains(p.getString("eq_global", null))
        p.getStringSet("eq_global_excluded", null)?.let { globalExcluded.addAll(it) }

        try {
            val f = File(app.filesDir, TRACKS_FILE)
            if (f.exists()) {
                val o = JSONObject(f.readText())
                for (k in o.keys()) {
                    val arr = o.getJSONArray(k)
                    if (arr.length() == BANDS) {
                        trackGains[k] = FloatArray(BANDS) { arr.getDouble(it).toFloat().coerceIn(-EQ_RANGE_DB, EQ_RANGE_DB) }
                    }
                }
            }
        } catch (_: Exception) {
        }
        refresh()
    }

    fun persistSettings() {
        appCtx?.getSharedPreferences("settings", Context.MODE_PRIVATE)?.edit()
            ?.putBoolean("mono", mono)
            ?.putBoolean("normalize", normalize)
            ?.putString("eq_mode", eqMode.name)
            ?.putBoolean("bass_enabled", bassEnabled)
            ?.putFloat("bass_db", bassLevel)
            ?.putBoolean("treble_enabled", trebleEnabled)
            ?.putFloat("treble_db", trebleLevel)
            ?.putBoolean("sub_enabled", subEnabled)
            ?.putFloat("sub_level", subLevel)
            ?.putBoolean("speed_enabled", speedEnabled)
            ?.putFloat("speed_pos", speedLevel)
            ?.putString("eq_global", globalGains.joinToString(","))
            ?.putStringSet("eq_global_excluded", HashSet(globalExcluded))
            ?.apply()
    }

    /** Per-track curves are written to a separate file in the app's internal storage. */
    fun persistTracks() {
        val dir = appCtx?.filesDir ?: return
        trackGains.entries.removeAll { e -> e.value.all { it == 0f } } // we do not store flat curves
        val o = JSONObject()
        for ((k, v) in trackGains) {
            val a = JSONArray()
            for (x in v) a.put(x.toDouble())
            o.put(k, a)
        }
        val json = o.toString()
        io.execute {
            try {
                val tmp = File(dir, "$TRACKS_FILE.tmp")
                tmp.writeText(json)
                tmp.renameTo(File(dir, TRACKS_FILE))
            } catch (_: Exception) {
            }
        }
    }

    // ---------- Curves ----------

    fun setCurrentUri(uri: String?) {
        if (currentUri == uri) return
        currentUri = uri
        refresh()
    }

    fun setGlobalBand(band: Int, db: Float) {
        val c = globalGains.copyOf()
        c[band] = db
        globalGains = c
        refresh()
    }

    /** Reset of all sound settings and equalizers (global and per-track) to factory defaults. */
    fun resetAll() {
        mono = false
        normalize = false
        eqMode = EqMode.OFF
        bassEnabled = false
        bassLevel = 6f
        trebleEnabled = false
        trebleLevel = 6f
        subEnabled = false
        subLevel = 50f
        speedEnabled = false
        speedLevel = 0f
        globalGains = ZERO
        trackGains.clear()
        globalExcluded.clear()
        refresh()
        persistSettings()
        persistTracks()
    }

    fun setGlobalGains(g: FloatArray) {
        globalGains = g.copyOf()
        refresh()
    }

    fun setTrackGains(uri: String, g: FloatArray) {
        trackGains[key(uri)] = g.copyOf()
        refresh()
    }

    fun resetGlobal() {
        globalGains = ZERO
        refresh()
    }

    fun trackGainsFor(uri: String?): FloatArray = uri?.let { trackGains[key(it)] } ?: ZERO

    fun setTrackBand(uri: String, band: Int, db: Float) {
        val k = key(uri)
        val c = (trackGains[k] ?: ZERO).copyOf()
        c[band] = db
        trackGains[k] = c
        refresh()
    }

    fun resetTrack(uri: String) {
        trackGains.remove(key(uri))
        refresh()
    }

    /** Should the global equalizer be skipped for this track? */
    fun isGlobalExcluded(uri: String?): Boolean = uri != null && key(uri) in globalExcluded

    fun setGlobalExcluded(uri: String, excluded: Boolean) {
        if (excluded) globalExcluded.add(key(uri)) else globalExcluded.remove(key(uri))
        refresh()
    }

    /** How many tracks have their own (non-flat) curve. */
    fun customTrackCount(): Int = trackGains.values.count { v -> v.any { it != 0f } }

    /** Recomputes the effective values by mode and the current track. */
    fun refresh() {
        gains = when (eqMode) {
            EqMode.OFF -> ZERO
            EqMode.GLOBAL ->
                // A track excluded from the global setting plays with its own curve (or unprocessed if it has none)
                if (isGlobalExcluded(currentUri)) currentUri?.let { trackGains[key(it)] } ?: ZERO
                else globalGains
            EqMode.PER_TRACK -> currentUri?.let { trackGains[key(it)] } ?: ZERO
        }
        bassDb = if (bassEnabled) bassLevel else 0f
        trebleDb = if (trebleEnabled) trebleLevel else 0f
        subIntensity = if (subEnabled) subLevel else 0f
        version++
    }

    /**
     * Track key. We take the document id (for example "primary:Music/Rock/song.mp3") rather than the whole address:
     * it does not depend on which folder was chosen in settings, so a track's settings survive a folder change.
     */
    private fun key(uri: String): String = try {
        DocumentsContract.getDocumentId(Uri.parse(uri))
    } catch (_: Exception) {
        uri
    }

    private fun parseGains(s: String?): FloatArray {
        val parts = s?.split(",") ?: return ZERO
        if (parts.size != BANDS) return ZERO
        return try {
            FloatArray(BANDS) { parts[it].toFloat().coerceIn(-EQ_RANGE_DB, EQ_RANGE_DB) }
        } catch (_: Exception) {
            ZERO
        }
    }

    private const val TRACKS_FILE = "eq_tracks.json"
}

/**
 * Audio processor for ExoPlayer. Processing order:
 *  1. Mono (averaging the left and right channels).
 *  2. Loudness normalization (slow automatic gain adjustment toward a target level).
 *  3. 12-band equalizer (peaking biquad filters), bass (low shelf), treble (high shelf)
 *     and the subsonic filter (cutting infrasonic frequencies).
 *  4. Soft peak limiter.
 *
 * Works with 16-bit PCM and float PCM; stays inactive for other formats.
 */
@UnstableApi
class AudioFxProcessor : BaseAudioProcessor() {

    private var floatMode = false
    private var channels = 2
    private var sampleRate = 44100.0

    // Normalization
    private var env = TARGET_POWER
    private var gain = 1.0
    private var envAttack = 0.0
    private var envRelease = 0.0
    private var gainAttack = 0.0
    private var gainRelease = 0.0

    // Filters: BANDS equalizer bands + bass + treble + 2 stages of the subsonic filter
    private val bassIdx = AudioFx.BANDS
    private val trebleIdx = AudioFx.BANDS + 1
    private val subIdx = AudioFx.BANDS + 2 // and subIdx + 1
    private val filterCount = AudioFx.BANDS + 4
    private val b0 = DoubleArray(filterCount)
    private val b1 = DoubleArray(filterCount)
    private val b2 = DoubleArray(filterCount)
    private val a1 = DoubleArray(filterCount)
    private val a2 = DoubleArray(filterCount)
    private var active = IntArray(0)
    private var z = DoubleArray(0) // filter states: channel × filter × 2
    private var appliedVersion = -1
    private var preamp = 1.0

    private var frame = DoubleArray(2)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if ((enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) || inputAudioFormat.channelCount < 1) {
            return AudioProcessor.AudioFormat.NOT_SET // the processor is inactive for this format
        }
        floatMode = enc == C.ENCODING_PCM_FLOAT
        channels = inputAudioFormat.channelCount
        frame = DoubleArray(channels)
        z = DoubleArray(channels * filterCount * 2)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000).toDouble()
        appliedVersion = -1

        envAttack = coef(0.25)
        envRelease = coef(0.8)
        gainAttack = coef(0.3)
        gainRelease = coef(2.0)
        return inputAudioFormat
    }

    override fun onFlush() {
        env = TARGET_POWER
        gain = 1.0
        z.fill(0.0)
    }

    override fun onReset() {
        onFlush()
        floatMode = false
        channels = 2
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)

        if (appliedVersion != AudioFx.version) rebuildFilters()

        // Intensive power saving: always mono, no normalization (filters are disabled by rebuildFilters)
        val eco = PowerSave.intensiveNow
        val doMono = (AudioFx.mono || eco) && channels == 2
        val doNorm = AudioFx.normalize && !eco
        val hasFilters = active.isNotEmpty()
        val doLimit = doNorm || hasFilters

        if (!doMono && !doNorm && !hasFilters) {
            gain = 1.0
            env = TARGET_POWER
            out.put(inputBuffer)
            out.flip()
            return
        }

        val bytesPerSample = if (floatMode) 4 else 2
        val frames = size / (channels * bytesPerSample)
        val s = frame
        val stride = filterCount * 2

        for (n in 0 until frames) {
            for (c in 0 until channels) {
                s[c] = if (floatMode) inputBuffer.getFloat().toDouble() else inputBuffer.getShort() / 32768.0
            }
            if (doMono) {
                val m = (s[0] + s[1]) * 0.5
                s[0] = m
                s[1] = m
            }
            if (doNorm) normalizeFrame(s)
            if (hasFilters) {
                for (c in 0 until channels) {
                    var x = s[c] * preamp
                    val base = c * stride
                    for (f in active) {
                        val zi = base + f * 2
                        val y = b0[f] * x + z[zi]
                        z[zi] = b1[f] * x - a1[f] * y + z[zi + 1]
                        z[zi + 1] = b2[f] * x - a2[f] * y
                        x = y
                    }
                    s[c] = x
                }
            }
            for (c in 0 until channels) {
                val v = if (doLimit) softLimit(s[c]) else s[c]
                if (floatMode) {
                    out.putFloat(v.toFloat())
                } else {
                    out.putShort((v.coerceIn(-1.0, 32767.0 / 32768.0) * 32768.0).toInt().toShort())
                }
            }
        }
        // an incomplete frame at the end of the buffer (does not occur in practice) is just copied
        while (inputBuffer.hasRemaining()) out.put(inputBuffer.get())
        out.flip()
    }

    // ---------- Normalization ----------

    private fun normalizeFrame(s: DoubleArray) {
        var p = 0.0
        for (v in s) p += v * v
        p /= s.size

        env += (p - env) * (if (p > env) envAttack else envRelease)

        val desired = if (env < GATE_POWER) {
            gain // silence: gain is left unchanged
        } else {
            (TARGET_RMS / sqrt(env)).coerceIn(MIN_GAIN, MAX_GAIN)
        }
        gain += (desired - gain) * (if (desired < gain) gainAttack else gainRelease)

        for (c in s.indices) s[c] *= gain
    }

    // ---------- Filters ----------

    private fun rebuildFilters() {
        appliedVersion = AudioFx.version
        if (PowerSave.intensiveNow) {
            // Equalizer, bass, treble and subsonic are not computed at all: this is the most CPU-expensive part of the processing
            active = IntArray(0)
            z.fill(0.0)
            preamp = 1.0
            return
        }
        val gains = AudioFx.gains
        val bass = AudioFx.bassDb.toDouble()
        val treble = AudioFx.trebleDb.toDouble()
        val sub = AudioFx.subIntensity.toDouble()

        val on = BooleanArray(filterCount)
        var maxBoost = 0.0
        for (i in 0 until AudioFx.BANDS) {
            val g = gains[i].toDouble()
            val f = AudioFx.BAND_FREQS[i].toDouble()
            if (abs(g) < 0.05 || f >= sampleRate * 0.45) continue
            peaking(i, f, g, AudioFx.BAND_Q[i])
            on[i] = true
            maxBoost = max(maxBoost, g)
        }
        if (bass > 0.05) {
            lowShelf(bassIdx, BASS_CORNER_HZ, bass)
            on[bassIdx] = true
            maxBoost = max(maxBoost, bass)
        }
        if (treble > 0.05 && TREBLE_CORNER_HZ < sampleRate * 0.45) {
            highShelf(trebleIdx, TREBLE_CORNER_HZ, treble)
            on[trebleIdx] = true
            maxBoost = max(maxBoost, treble)
        }
        if (sub > 0.5) {
            // Intensity 0...100 % → cutoff frequency 12...40 Hz, two Butterworth stages (24 dB/oct)
            val fc = SUB_MIN_HZ + (SUB_MAX_HZ - SUB_MIN_HZ) * (sub / AudioFx.SUB_MAX)
            highPass(subIdx, fc, SUB_Q1)
            highPass(subIdx + 1, fc, SUB_Q2)
            on[subIdx] = true
            on[subIdx + 1] = true
        }

        // Disabled filters get their state zeroed so that re-enabling does not produce a click
        val stride = filterCount * 2
        for (f in 0 until filterCount) {
            if (!on[f]) for (c in 0 until channels) {
                val zi = c * stride + f * 2
                if (zi + 1 < z.size) { z[zi] = 0.0; z[zi + 1] = 0.0 }
            }
        }
        active = (0 until filterCount).filter { on[it] }.toIntArray()

        // Headroom: part of the gain is compensated so we hit the limiter less often
        preamp = 10.0.pow(-0.5 * maxBoost / 20.0)
    }

    /** Peaking (bell) filter, RBJ Audio EQ Cookbook formulas. */
    private fun peaking(i: Int, freq: Double, gainDb: Double, q: Double) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        val cosW = cos(w0)
        val a0 = 1.0 + alpha / a
        b0[i] = (1.0 + alpha * a) / a0
        b1[i] = (-2.0 * cosW) / a0
        b2[i] = (1.0 - alpha * a) / a0
        a1[i] = (-2.0 * cosW) / a0
        a2[i] = (1.0 - alpha / a) / a0
    }

    /** Low shelf (bass boost), RBJ Audio EQ Cookbook formulas at S = 1. */
    private fun lowShelf(i: Int, freq: Double, gainDb: Double) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1) + (a - 1) * cosW + twoSqrtAAlpha
        b0[i] = a * ((a + 1) - (a - 1) * cosW + twoSqrtAAlpha) / a0
        b1[i] = 2.0 * a * ((a - 1) - (a + 1) * cosW) / a0
        b2[i] = a * ((a + 1) - (a - 1) * cosW - twoSqrtAAlpha) / a0
        a1[i] = -2.0 * ((a - 1) + (a + 1) * cosW) / a0
        a2[i] = ((a + 1) + (a - 1) * cosW - twoSqrtAAlpha) / a0
    }

    /** High shelf (treble boost), RBJ Audio EQ Cookbook formulas at S = 1. */
    private fun highShelf(i: Int, freq: Double, gainDb: Double) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1) - (a - 1) * cosW + twoSqrtAAlpha
        b0[i] = a * ((a + 1) + (a - 1) * cosW + twoSqrtAAlpha) / a0
        b1[i] = -2.0 * a * ((a - 1) + (a + 1) * cosW) / a0
        b2[i] = a * ((a + 1) + (a - 1) * cosW - twoSqrtAAlpha) / a0
        a1[i] = 2.0 * ((a - 1) - (a + 1) * cosW) / a0
        a2[i] = ((a + 1) - (a - 1) * cosW - twoSqrtAAlpha) / a0
    }

    /** High-pass filter (cutting infrasonic frequencies), RBJ Audio EQ Cookbook formulas. */
    private fun highPass(i: Int, freq: Double, q: Double) {
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0[i] = (1.0 + cosW) / 2.0 / a0
        b1[i] = -(1.0 + cosW) / a0
        b2[i] = (1.0 + cosW) / 2.0 / a0
        a1[i] = -2.0 * cosW / a0
        a2[i] = (1.0 - alpha) / a0
    }

    private fun softLimit(x: Double): Double {
        val a = abs(x)
        return if (a <= LIMIT_KNEE) x else sign(x) * (LIMIT_KNEE + (1.0 - LIMIT_KNEE) * tanh((a - LIMIT_KNEE) / (1.0 - LIMIT_KNEE)))
    }

    private fun coef(seconds: Double) = 1.0 - exp(-1.0 / (sampleRate * seconds))

    private companion object {
        const val TARGET_RMS = 0.16           // about -16 dBFS
        const val TARGET_POWER = TARGET_RMS * TARGET_RMS
        const val GATE_POWER = 1e-6           // about -60 dBFS: below that we consider it silence
        const val MIN_GAIN = 0.25             // -12 dB
        const val MAX_GAIN = 2.8              // +9 dB
        const val LIMIT_KNEE = 0.9
        const val BASS_CORNER_HZ = 110.0
        const val TREBLE_CORNER_HZ = 6000.0
        const val SUB_MIN_HZ = 12.0
        const val SUB_MAX_HZ = 40.0
        const val SUB_Q1 = 0.5412 // Q factors of the 4th-order Butterworth (two stages)
        const val SUB_Q2 = 1.3066
    }
}
