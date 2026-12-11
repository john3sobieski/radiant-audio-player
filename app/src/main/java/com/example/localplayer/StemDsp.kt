package com.example.localplayer

import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Stem separation: all the math with no Android API calls (so it can be verified by an ordinary JVM test).
 *
 * Open-Unmix (umxhq) works on a magnitude spectrogram: STFT 4096/1024 at 44.1 kHz, the network output is the same grid
 * [channel, bin, frame], and the mask is obtained as "output / input". The network itself (ONNX Runtime) is plugged in via [MaskModel],
 * and here is everything else: STFT/ISTFT, cutting into blocks with context, the resampler and WAV writing.
 */

internal object StemSpec {
    const val SAMPLE_RATE = 44100
    const val N_FFT = 4096
    const val HOP = 1024
    const val BINS = N_FFT / 2 + 1

    /** Useful part of a block: 512 STFT steps ≈ 11.9 s. A whole block goes through each network in one call. */
    const val CORE = HOP * 512

    /** Context on each side of a block (≈ 2 s): a bidirectional LSTM works worse near the edges of a chunk, so the edges are discarded. */
    const val CONTEXT = HOP * 86

    const val MAX_SEGMENT = CORE + 2 * CONTEXT

    /** Maximum number of STFT frames in one block (centered STFT: 1 + length / hop). */
    const val MAX_FRAMES = 1 + MAX_SEGMENT / HOP

    fun chunkCount(totalFrames: Long): Int = ((totalFrames + CORE - 1) / CORE).toInt()
}

// =====================================================================
// STFT / ISTFT
// =====================================================================

/**
 * Centered STFT with a periodic Hann window and reflection at the edges (like `torch.stft(center=True)`).
 * Both channels are computed with one complex FFT: left goes into the real part, right into the imaginary part,
 * and then the spectra are separated by symmetry. The object holds working buffers: use it from one thread.
 */
internal class StemStft {
    private val n = StemSpec.N_FFT
    private val hop = StemSpec.HOP
    private val bins = StemSpec.BINS

    private val window = DoubleArray(n) { 0.5 - 0.5 * cos(2.0 * PI * it / n) }
    private val twCos = DoubleArray(n / 2) { cos(2.0 * PI * it / n) }
    private val twSin = DoubleArray(n / 2) { -sin(2.0 * PI * it / n) }
    private val rev = IntArray(n).also { r ->
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            r[i] = j
        }
    }
    private val re = DoubleArray(n)
    private val im = DoubleArray(n)

    /** Spectrum of the last analyzed frame (bins 0..N/2). After [analyze] they can be modified (mask) and passed to [synthesize]. */
    val lRe = DoubleArray(bins)
    val lIm = DoubleArray(bins)
    val rRe = DoubleArray(bins)
    val rIm = DoubleArray(bins)

    /** In-place forward FFT. */
    private fun fft(xr: DoubleArray, xi: DoubleArray) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                val tr = xr[i]; xr[i] = xr[j]; xr[j] = tr
                val ti = xi[i]; xi[i] = xi[j]; xi[j] = ti
            }
        }
        var size = 2
        while (size <= n) {
            val half = size shr 1
            val step = n / size
            var i = 0
            while (i < n) {
                var k = 0
                for (j in i until i + half) {
                    val wr = twCos[k]
                    val wi = twSin[k]
                    val a = j + half
                    val tr = xr[a] * wr - xi[a] * wi
                    val ti = xr[a] * wi + xi[a] * wr
                    xr[a] = xr[j] - tr
                    xi[a] = xi[j] - ti
                    xr[j] += tr
                    xi[j] += ti
                    k += step
                }
                i += size
            }
            size = size shl 1
        }
    }

    /** Reflection of an index beyond the signal edges for a signal of length [len] (without repeating the edge sample). */
    private fun reflect(idx: Int, len: Int): Int {
        if (len == 1) return 0
        val period = 2 * (len - 1)
        var j = idx % period
        if (j < 0) j += period
        return if (j < len) j else period - j
    }

    /** Number of STFT frames for a signal of length [len]. */
    fun frameCount(len: Int): Int = 1 + len / hop

    /** Analyzes frame [frame] of the signal ([l], [r], length [len]) into [lRe]..[rIm]. */
    fun analyze(l: FloatArray, r: FloatArray, len: Int, frame: Int) {
        val start = frame * hop - n / 2
        for (i in 0 until n) {
            val idx = reflect(start + i, len)
            val w = window[i]
            re[i] = l[idx] * w
            im[i] = r[idx] * w
        }
        fft(re, im)
        for (k in 0 until bins) {
            val m = (n - k) and (n - 1)
            lRe[k] = 0.5 * (re[k] + re[m])
            lIm[k] = 0.5 * (im[k] - im[m])
            rRe[k] = 0.5 * (im[k] + im[m])
            rIm[k] = 0.5 * (re[m] - re[k])
        }
    }

    /**
     * Inverse transform of a frame from the given spectra (bins 0..N/2) with overlap-add into [accL]/[accR]
     * (the window function is applied once more). The result must be divided by [addEnvelope].
     */
    fun synthesize(
        frame: Int, len: Int,
        sLRe: DoubleArray, sLIm: DoubleArray, sRRe: DoubleArray, sRIm: DoubleArray,
        accL: FloatArray, accR: FloatArray,
    ) {
        val half = n / 2
        // Z = L + i·R for all bins; the upper half is restored from Hermitian symmetry
        for (k in 0..half) {
            re[k] = sLRe[k] - sRIm[k]
            im[k] = sLIm[k] + sRRe[k]
        }
        for (k in half + 1 until n) {
            val j = n - k
            re[k] = sLRe[j] + sRIm[j]
            im[k] = sRRe[j] - sLIm[j]
        }
        // Inverse FFT via the forward one with the real and imaginary parts swapped
        fft(im, re)
        val scale = 1.0 / n
        val start = frame * hop - n / 2
        for (i in 0 until n) {
            val idx = start + i
            if (idx < 0 || idx >= len) continue
            val w = window[i]
            accL[idx] += (re[i] * scale * w).toFloat()
            accR[idx] += (im[i] * scale * w).toFloat()
        }
    }

    /** Adds the squared frame window to [env]: the overlap-add result is divided by the sum at the end of a block. */
    fun addEnvelope(frame: Int, len: Int, env: FloatArray) {
        val start = frame * hop - n / 2
        for (i in 0 until n) {
            val idx = start + i
            if (idx < 0 || idx >= len) continue
            env[idx] += (window[i] * window[i]).toFloat()
        }
    }
}

// =====================================================================
// Block processing
// =====================================================================

/** A network that turns magnitudes into stem magnitudes. Tensor: [1, 2, 2049, frames], index = (channel · 2049 + bin) · frames + frame. */
internal interface MaskModel {
    /** Runs the network on [mag] (exactly 2·2049·[frames] numbers) and passes the output to [consume] (the buffer is valid only inside the call). */
    fun run(mag: FloatBuffer, frames: Int, consume: (FloatBuffer) -> Unit)
}

/** Source audio: 44.1 kHz, stereo, float, the whole track. */
internal interface PcmSource {
    val frames: Long
    fun read(start: Long, count: Int, l: FloatArray, r: FloatArray)
}

/** Receiver of the finished audio: chunks arrive one after another, with no gaps. */
internal fun interface StemOutput {
    fun write(l: FloatArray, r: FloatArray, offset: Int, count: Int)
}

/**
 * Separating a track with several networks at once, producing ONE track: the sum of the selected stems. Memory does not depend on
 * track length: one block is in progress at any moment.
 *
 * A block = [StemSpec.CORE] samples of the useful part + [StemSpec.CONTEXT] of context on both sides. The mix spectrum is computed
 * twice (before the networks and after), but the complex spectrum does not need to be stored.
 *
 * How network estimates turn into a mask:
 *  - [normalize] = true ("soft mask", as in the standard Open-Unmix pipeline): mask of network j = v_j² / Σ v_k². Masks of all
 *    networks sum to one, so the stems add back to the original, and "everything except bass" is exactly the mix without
 *    bass. Needs the estimates of ALL networks. Bins where no network estimated anything (above ~16 kHz) go entirely to the
 *    [residual] network ("other"), if there is one.
 *  - [normalize] = false: each mask on its own, output / input (0..1); the sum of the selected ones is capped at one.
 * The final mask = the sum of the masks of the selected networks; it is applied to the mix spectrum with a single inverse transform.
 */
internal class StemPass(
    private val src: PcmSource,
    private val models: List<MaskModel>,
    private val normalize: Boolean,
    private val residual: Int = -1,
) {
    private val m = models.size
    private val bins = StemSpec.BINS
    private val stft = StemStft()
    private val segL = FloatArray(StemSpec.MAX_SEGMENT)
    private val segR = FloatArray(StemSpec.MAX_SEGMENT)
    private val accL = FloatArray(StemSpec.MAX_SEGMENT)
    private val accR = FloatArray(StemSpec.MAX_SEGMENT)
    private val env = FloatArray(StemSpec.MAX_SEGMENT)
    private val tensorSize = 2 * bins * StemSpec.MAX_FRAMES

    private fun directBuffer(): FloatBuffer =
        ByteBuffer.allocateDirect(tensorSize * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private val tensor: FloatBuffer = directBuffer()
    private val est: Array<FloatBuffer> = Array(m) { directBuffer() }

    private val tLRe = DoubleArray(bins)
    private val tLIm = DoubleArray(bins)
    private val tRRe = DoubleArray(bins)
    private val tRIm = DoubleArray(bins)
    private val eL = FloatArray(m)
    private val eR = FloatArray(m)

    /**
     * [select] is which networks go into the final track; the result goes to [output]. [onStep] is called after each network
     * run: (done, total), total = blocks × networks. [cancelled] is checked before each network run.
     */
    fun run(
        select: List<Boolean>,
        output: StemOutput,
        onStep: (done: Int, total: Int) -> Unit,
        cancelled: () -> Boolean,
    ) {
        require(select.size == m)
        val total = src.frames
        val chunks = StemSpec.chunkCount(total)
        val steps = chunks * m
        onStep(0, steps)
        for (c in 0 until chunks) {
            val coreStart = c.toLong() * StemSpec.CORE
            val coreLen = min(StemSpec.CORE.toLong(), total - coreStart).toInt()
            val segStart = maxOf(0L, coreStart - StemSpec.CONTEXT)
            val segEnd = min(total, coreStart + coreLen + StemSpec.CONTEXT)
            val len = (segEnd - segStart).toInt()
            val coreOffset = (coreStart - segStart).toInt()
            processSegment(segStart, len, coreOffset, coreLen, select, output, cancelled) { j ->
                onStep(c * m + j + 1, steps)
            }
        }
    }

    private fun processSegment(
        segStart: Long, len: Int, coreOffset: Int, coreLen: Int,
        select: List<Boolean>, output: StemOutput,
        cancelled: () -> Boolean, onModel: (Int) -> Unit,
    ) {
        src.read(segStart, len, segL, segR)
        val frames = stft.frameCount(len)
        val count = 2 * bins * frames

        // 1. Magnitude spectrogram of the mix
        tensor.clear()
        tensor.limit(count)
        for (f in 0 until frames) {
            stft.analyze(segL, segR, len, f)
            for (k in 0 until bins) {
                tensor.put(k * frames + f, sqrt(stft.lRe[k] * stft.lRe[k] + stft.lIm[k] * stft.lIm[k]).toFloat())
                tensor.put((bins + k) * frames + f, sqrt(stft.rRe[k] * stft.rRe[k] + stft.rIm[k] * stft.rIm[k]).toFloat())
            }
        }

        // 2. Each network estimates its stem; the estimates are kept (masks need all of them at once)
        for (j in 0 until m) {
            if (cancelled()) throw java.util.concurrent.CancellationException()
            models[j].run(tensor, frames) { out ->
                est[j].clear()
                est[j].limit(count)
                est[j].put(out)
            }
            onModel(j)
        }

        // 3. Total mask of the selected stems -> spectrum -> inverse transform
        java.util.Arrays.fill(accL, 0, len, 0f)
        java.util.Arrays.fill(accR, 0, len, 0f)
        java.util.Arrays.fill(env, 0, len, 0f)
        for (f in 0 until frames) {
            stft.analyze(segL, segR, len, f)
            for (k in 0 until bins) {
                val iL = k * frames + f
                val iR = (bins + k) * frames + f
                for (j in 0 until m) {
                    eL[j] = est[j].get(iL)
                    eR[j] = est[j].get(iR)
                }
                val gL = gain(eL, tensor.get(iL), select)
                val gR = gain(eR, tensor.get(iR), select)
                tLRe[k] = stft.lRe[k] * gL
                tLIm[k] = stft.lIm[k] * gL
                tRRe[k] = stft.rRe[k] * gR
                tRIm[k] = stft.rIm[k] * gR
            }
            stft.synthesize(f, len, tLRe, tLIm, tRRe, tRIm, accL, accR)
            stft.addEnvelope(f, len, env)
        }

        // 4. Normalize by the sum of squared windows and output the useful part
        for (i in 0 until len) {
            val e = env[i]
            if (e > 1e-6f) {
                accL[i] /= e
                accR[i] /= e
            }
        }
        output.write(accL, accR, coreOffset, coreLen)
    }

    /** Final mask of one bin of one channel: the sum of the masks of the selected networks ([v] are the network estimates, [input] is the mix magnitude). */
    private fun gain(v: FloatArray, input: Float, select: List<Boolean>): Float {
        var g = 0f
        if (normalize) {
            var sum = 0f
            for (j in 0 until m) sum += v[j] * v[j]
            if (sum > 1e-16f) {
                for (j in 0 until m) if (select[j]) g += v[j] * v[j] / sum
            } else if (residual >= 0 && select[residual]) {
                g = 1f
            }
            return g.coerceIn(0f, 1f)
        }
        if (input > 1e-9f) for (j in 0 until m) if (select[j]) g += v[j] / input
        return g.coerceIn(0f, 1f)
    }
}

// =====================================================================
// Files
// =====================================================================

/** Audio in a temp file: float32, stereo, interleaved (L R L R…), native byte order. */
internal class FloatPcmFile(private val file: File) : PcmSource, Closeable {

    private val raf = RandomAccessFile(file, "r")
    private val channel = raf.channel
    override val frames: Long = file.length() / 8
    private val bytes = ByteBuffer.allocate(1 shl 16).order(ByteOrder.nativeOrder())

    override fun read(start: Long, count: Int, l: FloatArray, r: FloatArray) {
        var done = 0
        while (done < count) {
            val n = min(count - done, bytes.capacity() / 8)
            bytes.clear()
            bytes.limit(n * 8)
            var pos = (start + done) * 8
            while (bytes.hasRemaining()) {
                val got = channel.read(bytes, pos)
                if (got < 0) throw java.io.EOFException("Temporary audio file is shorter than expected")
                pos += got
            }
            bytes.flip()
            val fb = bytes.asFloatBuffer()
            for (i in 0 until n) {
                l[done + i] = fb.get()
                r[done + i] = fb.get()
            }
            done += n
        }
    }

    override fun close() {
        raf.close()
    }
}

/** Writing the temp file for [FloatPcmFile]. */
internal class FloatPcmWriter(file: File) : Closeable {
    private val out = java.io.FileOutputStream(file)
    private val bytes = ByteBuffer.allocate(1 shl 16).order(ByteOrder.nativeOrder())
    var frames = 0L
        private set

    fun write(l: FloatArray, r: FloatArray, count: Int) {
        var i = 0
        while (i < count) {
            if (bytes.remaining() < 8) flush()
            bytes.putFloat(l[i])
            bytes.putFloat(r[i])
            i++
        }
        frames += count
    }

    private fun flush() {
        out.write(bytes.array(), 0, bytes.position())
        bytes.clear()
    }

    override fun close() {
        try {
            flush()
        } finally {
            out.close()
        }
    }
}

/** WAV, 16-bit, stereo, 44.1 kHz. The data size is known in advance (the track length does not change), so the header is written right away. */
internal class WavWriter(private val out: OutputStream, frames: Long) : StemOutput, Closeable {

    private var scratch = ByteArray(0)

    init {
        val dataBytes = frames * 4
        require(dataBytes + 36 <= 0xFFFF_FFFFL) { "Track is too long for a WAV file" }
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray(Charsets.US_ASCII))
        h.putInt((dataBytes + 36).toInt())
        h.put("WAVE".toByteArray(Charsets.US_ASCII))
        h.put("fmt ".toByteArray(Charsets.US_ASCII))
        h.putInt(16)
        h.putShort(1) // PCM
        h.putShort(2) // channels
        h.putInt(StemSpec.SAMPLE_RATE)
        h.putInt(StemSpec.SAMPLE_RATE * 4)
        h.putShort(4) // bytes per frame
        h.putShort(16)
        h.put("data".toByteArray(Charsets.US_ASCII))
        h.putInt(dataBytes.toInt())
        out.write(h.array())
    }

    override fun write(l: FloatArray, r: FloatArray, offset: Int, count: Int) {
        if (scratch.size < count * 4) scratch = ByteArray(count * 4)
        var p = 0
        for (i in offset until offset + count) {
            val a = (l[i] * 32767f).roundToInt().coerceIn(-32768, 32767)
            val b = (r[i] * 32767f).roundToInt().coerceIn(-32768, 32767)
            scratch[p++] = a.toByte()
            scratch[p++] = (a shr 8).toByte()
            scratch[p++] = b.toByte()
            scratch[p++] = (b shr 8).toByte()
        }
        out.write(scratch, 0, count * 4)
    }

    override fun close() {
        out.flush()
        out.close()
    }
}

// =====================================================================
// Resampler
// =====================================================================

/**
 * Streaming resampler on a windowed sinc (polyphase, 14 kernel zeros on each side, Blackman window), stereo.
 * Needed only if the track is not 44.1 kHz: the network is trained at 44.1 kHz. The cutoff is 95% of half the lower of the two rates.
 */
internal class StemResampler(private val inRate: Int, private val outRate: Int = StemSpec.SAMPLE_RATE) {

    private val g = gcd(inRate, outRate)
    private val upR = outRate / g
    private val downR = inRate / g
    private val exact = upR <= MAX_PHASES
    private val phases = if (exact) upR else MAX_PHASES
    private val fc = min(1.0, outRate.toDouble() / inRate) * 0.95
    private val half = ceil(ZERO_CROSSINGS / fc).toInt()
    private val taps = 2 * half
    private val table = FloatArray(phases * taps)

    private var hl = FloatArray(1 shl 14)
    private var hr = FloatArray(1 shl 14)
    private var hStart = -half.toLong() // absolute index of hl[0]; samples before the start of the track are zeros
    private var hCount = half
    private var outIdx = 0L

    private val oL = FloatArray(OUT_BLOCK)
    private val oR = FloatArray(OUT_BLOCK)

    init {
        for (p in 0 until phases) {
            val frac = p.toDouble() / phases
            var sum = 0.0
            val row = DoubleArray(taps)
            for (t in 0 until taps) {
                val x = (t - half + 1) - frac // distance from the sample to the output moment, in input samples
                val s = if (x == 0.0) fc else sin(PI * fc * x) / (PI * x)
                val u = x / half
                val w = if (u <= -1.0 || u >= 1.0) 0.0 else 0.42 + 0.5 * cos(PI * u) + 0.08 * cos(2 * PI * u)
                row[t] = s * w
                sum += row[t]
            }
            for (t in 0 until taps) table[p * taps + t] = (row[t] / sum).toFloat()
        }
    }

    /** Adds [n] input samples; passes the ready output ones to [sink]. */
    fun process(l: FloatArray, r: FloatArray, n: Int, sink: (FloatArray, FloatArray, Int) -> Unit) {
        append(l, r, n)
        produce(sink)
    }

    /** End of the track: appends silence so the last samples come out. */
    fun finish(sink: (FloatArray, FloatArray, Int) -> Unit) {
        val z = FloatArray(half)
        append(z, z, half)
        produce(sink)
    }

    private fun append(l: FloatArray, r: FloatArray, n: Int) {
        if (hCount + n > hl.size) {
            val cap = maxOf(hl.size * 2, hCount + n)
            hl = hl.copyOf(cap)
            hr = hr.copyOf(cap)
        }
        System.arraycopy(l, 0, hl, hCount, n)
        System.arraycopy(r, 0, hr, hCount, n)
        hCount += n
    }

    private fun produce(sink: (FloatArray, FloatArray, Int) -> Unit) {
        var filled = 0
        while (true) {
            var i0: Long
            var p: Int
            if (exact) {
                val num = outIdx * downR
                i0 = num / upR
                p = (num % upR).toInt()
            } else {
                val pos = outIdx.toDouble() * inRate / outRate
                i0 = floor(pos).toLong()
                p = ((pos - i0) * phases).roundToInt()
                if (p >= phases) {
                    p = 0
                    i0++
                }
            }
            if (i0 + half >= hStart + hCount) break
            val base = (i0 - half + 1 - hStart).toInt()
            val row = p * taps
            var accL = 0f
            var accR = 0f
            for (t in 0 until taps) {
                val c = table[row + t]
                accL += c * hl[base + t]
                accR += c * hr[base + t]
            }
            oL[filled] = accL
            oR[filled] = accR
            filled++
            outIdx++
            if (filled == OUT_BLOCK) {
                sink(oL, oR, filled)
                filled = 0
            }
        }
        if (filled > 0) sink(oL, oR, filled)
        // Forget what the next output samples will no longer need
        val nextI0 = if (exact) (outIdx * downR) / upR else floor(outIdx.toDouble() * inRate / outRate).toLong()
        val drop = (nextI0 - half + 1 - hStart).toInt()
        if (drop > 0 && drop <= hCount) {
            System.arraycopy(hl, drop, hl, 0, hCount - drop)
            System.arraycopy(hr, drop, hr, 0, hCount - drop)
            hStart += drop
            hCount -= drop
        }
    }

    private companion object {
        const val MAX_PHASES = 2048
        const val ZERO_CROSSINGS = 14.0
        const val OUT_BLOCK = 16384

        fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
