package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.tanh

/**
 * Ultra-low-latency circular delay-line dual-grain pitch shifter for real-time headphone monitoring.
 * Combines high-pass chest cut, dual-tap overlap-add pitch shifting, and vocal presence/air EQ.
 */
class LivePitchShifter(private val sampleRate: Int = VoiceDspEngine.SAMPLE_RATE) {
    private val windowSamples = 2048
    private val bufferSize = 8192
    private val ringBuffer = FloatArray(bufferSize)
    private var writeIndex = 0
    private var phase = 0f

    private val highPass = BiquadFilter()
    private val presence = BiquadFilter()
    private val airShelf = BiquadFilter()
    private var lastSettings: VoiceSettings? = null

    private var pitchFactor = 1.414f
    private var warmthDrive = 1.2f
    private var warmthNorm = 1f / tanh(1.2f)

    fun updateSettings(settings: VoiceSettings) {
        if (settings == lastSettings) return
        lastSettings = settings
        pitchFactor = settings.pitchFactor.coerceIn(0.6f, 2.2f)

        highPass.configureHighPass(sampleRate.toFloat(), settings.chestCutHz, q = 0.72f)
        // Approximate formant lift for ultra-low latency live monitor via gentle upper-mid EQ
        val formantLiftDb = ((settings.formantRatio - 1f) * 14f).coerceIn(-3f, 6.5f)
        presence.configurePeaking(sampleRate.toFloat(), 2400f, q = 0.9f, gainDb = formantLiftDb + settings.brightness * 2.5f)
        airShelf.configureHighShelf(sampleRate.toFloat(), 4600f, gainDb = settings.brightness * 3.5f + settings.breathiness * 2.2f)

        warmthDrive = 1f + settings.warmth.coerceIn(0f, 1f) * 0.9f
        warmthNorm = 1f / tanh(warmthDrive)
    }

    fun reset() {
        ringBuffer.fill(0f)
        writeIndex = 0
        phase = 0f
        highPass.reset()
        presence.reset()
        airShelf.reset()
    }

    fun processBlock(input: FloatArray, output: FloatArray, count: Int) {
        // Rate at which the read tap moves relative to write tap
        val rate = (1f - pitchFactor) / windowSamples
        val mask = bufferSize - 1

        for (i in 0 until count) {
            val hpSample = highPass.process(input[i])
            ringBuffer[writeIndex] = hpSample

            // Two staggered triangular-cosine grains 180° out of phase
            val p1 = phase
            var p2 = phase + 0.5f
            if (p2 >= 1f) p2 -= 1f

            val w1 = (0.5 * (1.0 - cos(2.0 * PI * p1))).toFloat()
            val w2 = (0.5 * (1.0 - cos(2.0 * PI * p2))).toFloat()

            val delay1 = p1 * windowSamples + 64f
            val delay2 = p2 * windowSamples + 64f

            val s1 = readInterpolated(writeIndex - delay1, mask)
            val s2 = readInterpolated(writeIndex - delay2, mask)

            var shifted = s1 * w1 + s2 * w2
            shifted = presence.process(shifted)
            shifted = airShelf.process(shifted)
            if (warmthDrive > 1.001f) {
                shifted = tanh(shifted * warmthDrive) * warmthNorm
            }

            output[i] = if (abs(shifted) > 0.92f) tanh(shifted) * 0.95f else shifted

            writeIndex = (writeIndex + 1) and mask
            phase += rate
            if (phase >= 1f) phase -= 1f
            if (phase < 0f) phase += 1f
        }
    }

    private fun readInterpolated(pos: Float, mask: Int): Float {
        var wrapped = pos
        while (wrapped < 0f) wrapped += bufferSize
        val idx0 = wrapped.toInt() and mask
        val idx1 = (idx0 + 1) and mask
        val frac = wrapped - wrapped.toInt()
        return ringBuffer[idx0] * (1f - frac) + ringBuffer[idx1] * frac
    }
}
