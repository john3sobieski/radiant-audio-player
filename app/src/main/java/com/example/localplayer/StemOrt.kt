package com.example.localplayer

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer

/**
 * One Open-Unmix network in ONNX Runtime (CPU). Input is magnitudes [1, 2, 2049, frames], output has the same shape.
 * The input name is taken from the model itself, so it does not matter what it was called on export.
 */
internal class OrtMaskModel(file: File, threads: Int) : MaskModel, AutoCloseable {

    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setInterOpNumThreads(1)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val session = env.createSession(file.absolutePath, options)
    private val inputName = session.inputNames.first()

    override fun run(mag: FloatBuffer, frames: Int, consume: (FloatBuffer) -> Unit) {
        val shape = longArrayOf(1, 2, StemSpec.BINS.toLong(), frames.toLong())
        // slice(): a separate view of exactly the needed numbers (position 0, limit = tensor size)
        OnnxTensor.createTensor(env, mag.slice(), shape).use { input ->
            session.run(mapOf(inputName to input)).use { result ->
                val out = result[0] as OnnxTensor
                consume(out.floatBuffer)
            }
        }
    }

    override fun close() {
        session.close()
        options.close()
    }
}
