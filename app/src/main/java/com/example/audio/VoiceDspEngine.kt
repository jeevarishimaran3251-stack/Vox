package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Offline studio-grade Male-to-Female DSP engine combining:
 * 1) High-pass chest rumble filter
 * 2) STFT Phase Vocoder pitch shifting (zero speed change)
 * 3) Smoothed spectral-envelope formant shifting (avoids chipmunk effect)
 * 4) Envelope-following airy breathiness synthesis
 * 5) Vocal presence, high-shelf air, warmth saturation, and soft peak limiting
 */
object VoiceDspEngine {
    const val SAMPLE_RATE = 44100
    private const val FFT_SIZE = 2048
    private const val HALF_FFT = FFT_SIZE / 2
    private const val HOP_SIZE = 512
    private const val TWO_PI = (2.0 * PI).toFloat()
    private const val PI_F = PI.toFloat()

    fun process(
        input: FloatArray,
        settings: VoiceSettings,
        sampleRate: Int = SAMPLE_RATE,
        onProgress: ((Float) -> Unit)? = null,
    ): FloatArray {
        if (input.isEmpty()) return FloatArray(0)

        // Step 1: High-pass filter to reduce heavy male chest boom
        val hp = BiquadFilter().apply {
            configureHighPass(sampleRate.toFloat(), settings.chestCutHz, q = 0.72f)
        }
        val filtered = FloatArray(input.size)
        for (i in input.indices) {
            filtered[i] = hp.process(input[i])
        }

        // Step 2: STFT Phase Vocoder with spectral envelope formant shifting
        val pitchFactor = settings.pitchFactor.coerceIn(0.6f, 2.5f)
        val formantRatio = settings.formantRatio.coerceIn(0.75f, 1.6f)
        val shifted = runPhaseVocoder(
            input = filtered,
            sampleRate = sampleRate,
            pitchFactor = pitchFactor,
            formantRatio = formantRatio,
            onProgress = { p -> onProgress?.invoke(p * 0.85f) },
        )

        // Step 3: Breathiness (envelope-modulated band-passed air noise)
        val output = FloatArray(shifted.size)
        val airFilter = BiquadFilter().apply {
            configureBandPass(sampleRate.toFloat(), 3900f, q = 0.75f)
        }
        val airLevel = settings.breathiness.coerceIn(0f, 1f) * 0.085f
        val envAttack = 1f - exp(-1f / (sampleRate * 0.012f))
        val envRelease = 1f - exp(-1f / (sampleRate * 0.075f))
        var vocalEnv = 0f
        val rng = Random(42)

        // Step 4: Vocal sculpting EQ chain + gentle warmth saturation
        val presenceEq = BiquadFilter().apply {
            val gainDb = (settings.brightness * 4.5f).coerceIn(-4.5f, 5.5f)
            configurePeaking(sampleRate.toFloat(), 2900f, q = 1.15f, gainDb = gainDb)
        }
        val airShelf = BiquadFilter().apply {
            val gainDb = (settings.brightness * 3.8f + settings.breathiness * 2.5f).coerceIn(-3f, 6.5f)
            configureHighShelf(sampleRate.toFloat(), 4800f, gainDb = gainDb, slope = 0.8f)
        }
        val deHarsh = BiquadFilter().apply {
            val cutDb = -(settings.warmth * 2.6f)
            configurePeaking(sampleRate.toFloat(), 6600f, q = 2.0f, gainDb = cutDb)
        }

        val drive = 1f + settings.warmth.coerceIn(0f, 1f) * 1.15f
        val normDrive = if (drive > 1.001f) 1f / tanh(drive) else 1f
        var peak = 0f

        for (i in shifted.indices) {
            val s = shifted[i]
            val absS = abs(s)
            vocalEnv += (absS - vocalEnv) * (if (absS > vocalEnv) envAttack else envRelease)

            val breath = if (airLevel > 0.0005f) {
                val noise = (rng.nextFloat() * 2f - 1f)
                airFilter.process(noise) * vocalEnv * airLevel * 3.2f
            } else {
                0f
            }

            var sample = s + breath
            sample = presenceEq.process(sample)
            sample = airShelf.process(sample)
            sample = deHarsh.process(sample)

            if (drive > 1.001f) {
                sample = tanh(sample * drive) * normDrive
            }

            output[i] = sample
            val ap = abs(sample)
            if (ap > peak) peak = ap
        }

        // Step 5: Match perceived loudness cleanly without clipping
        val targetPeak = 0.88f
        if (peak > 0.001f) {
            val gain = (targetPeak / peak).coerceIn(0.35f, 3.2f)
            for (i in output.indices) {
                val v = output[i] * gain
                output[i] = if (abs(v) > 0.92f) tanh(v * 1.02f) * 0.95f else v
            }
        }

        onProgress?.invoke(1f)
        return output
    }

    private fun runPhaseVocoder(
        input: FloatArray,
        sampleRate: Int,
        pitchFactor: Float,
        formantRatio: Float,
        onProgress: ((Float) -> Unit)?,
    ): FloatArray {
        val fft = FftProcessor(FFT_SIZE)
        val window = FloatArray(FFT_SIZE) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / FFT_SIZE))).toFloat()
        }

        val paddedLen = input.size + FFT_SIZE
        val output = FloatArray(paddedLen)
        val windowSum = FloatArray(paddedLen)

        val real = FloatArray(FFT_SIZE)
        val imag = FloatArray(FFT_SIZE)

        val lastPhase = FloatArray(HALF_FFT + 1)
        val sumPhase = FloatArray(HALF_FFT + 1)

        val anaMag = FloatArray(HALF_FFT + 1)
        val anaFreq = FloatArray(HALF_FFT + 1)
        val logMag = FloatArray(HALF_FFT + 1)
        val origEnv = FloatArray(HALF_FFT + 1)
        val prefixSum = FloatArray(HALF_FFT + 2)

        val synMag = FloatArray(HALF_FFT + 1)
        val synFreq = FloatArray(HALF_FFT + 1)
        val synCount = FloatArray(HALF_FFT + 1)

        val freqPerBin = sampleRate.toFloat() / FFT_SIZE
        val expectedPhaseAdv = TWO_PI * HOP_SIZE / FFT_SIZE
        // Smooth window in bins (~430 Hz half-width balances formant fidelity vs harmonic ripple)
        val envSmoothHalfBins = max(6, ((430f / freqPerBin).toInt()))

        val totalFrames = max(1, (input.size - 1) / HOP_SIZE + 1)
        var frameIdx = 0
        var pos = 0

        while (pos < input.size) {
            // Copy windowed analysis frame
            for (i in 0 until FFT_SIZE) {
                val srcIdx = pos + i - HALF_FFT
                val s = if (srcIdx in input.indices) input[srcIdx] else 0f
                real[i] = s * window[i]
                imag[i] = 0f
            }

            fft.fft(real, imag, inverse = false)

            // Analysis: magnitude, instantaneous frequency, and log magnitude for envelope
            for (k in 0..HALF_FFT) {
                val re = real[k]
                val im = imag[k]
                val mag = sqrt(re * re + im * im)
                val phase = atan2(im, re)

                var delta = phase - lastPhase[k]
                lastPhase[k] = phase
                delta -= k * expectedPhaseAdv

                // Wrap delta phase into [-pi, pi]
                delta = ((delta + PI_F) % TWO_PI)
                if (delta < 0f) delta += TWO_PI
                delta -= PI_F

                val dev = delta * FFT_SIZE / (TWO_PI * HOP_SIZE)
                anaMag[k] = mag
                anaFreq[k] = (k + dev) * freqPerBin
                logMag[k] = ln(mag + 1e-6f)
            }

            // Compute smoothed spectral envelope in log domain using prefix sums (O(N))
            prefixSum[0] = 0f
            for (k in 0..HALF_FFT) {
                prefixSum[k + 1] = prefixSum[k] + logMag[k]
            }
            for (k in 0..HALF_FFT) {
                val lo = max(0, k - envSmoothHalfBins)
                val hi = min(HALF_FFT, k + envSmoothHalfBins)
                val avgLog = (prefixSum[hi + 1] - prefixSum[lo]) / (hi - lo + 1)
                origEnv[k] = exp(avgLog)
            }

            // Clear synthesis arrays
            synMag.fill(0f)
            synFreq.fill(0f)
            synCount.fill(0f)

            // Pitch shift bins while preserving relative fine harmonic structure
            for (k in 1 until HALF_FFT) {
                val dst = (k * pitchFactor + 0.5f).toInt()
                if (dst in 1 until HALF_FFT) {
                    val m = anaMag[k]
                    val prevM = synMag[dst]
                    synMag[dst] = prevM + m
                    // Weight instantaneous frequency by strongest contributing bin
                    if (m > synCount[dst]) {
                        synFreq[dst] = anaFreq[k] * pitchFactor
                        synCount[dst] = m
                    }
                }
            }

            // Reconstruct spectrum applying independent vocal-tract formant warping
            for (k in 0..HALF_FFT) {
                val fineShiftedMag = synMag[k]
                if (fineShiftedMag > 1e-8f && k in 1 until HALF_FFT) {
                    // Where this harmonic originally lived (for removing original envelope)
                    val srcBin = (k / pitchFactor).coerceIn(1f, (HALF_FFT - 1).toFloat())
                    val srcEnv = sampleInterpolated(origEnv, srcBin)

                    // Where we sample the desired shifted vocal tract envelope
                    val formantBin = (k / formantRatio).coerceIn(1f, (HALF_FFT - 1).toFloat())
                    val targetEnv = sampleInterpolated(origEnv, formantBin)

                    // Blend formant gain ratio cleanly with safe clamping to prevent harsh spikes
                    val rawRatio = if (srcEnv > 1e-5f) targetEnv / srcEnv else 1f
                    val clampedRatio = rawRatio.coerceIn(0.28f, 3.4f)
                    val finalMag = fineShiftedMag * clampedRatio

                    val binFreq = synFreq[k]
                    val phaseInc = (binFreq / freqPerBin) * expectedPhaseAdv
                    sumPhase[k] += phaseInc

                    val ph = sumPhase[k]
                    val re = finalMag * cos(ph)
                    val im = finalMag * sin(ph)
                    real[k] = re
                    imag[k] = im
                    real[FFT_SIZE - k] = re
                    imag[FFT_SIZE - k] = -im
                } else {
                    real[k] = 0f
                    imag[k] = 0f
                    if (k in 1 until HALF_FFT) {
                        real[FFT_SIZE - k] = 0f
                        imag[FFT_SIZE - k] = 0f
                    }
                }
            }

            fft.fft(real, imag, inverse = true)

            for (i in 0 until FFT_SIZE) {
                val w = window[i]
                val outIdx = pos + i
                output[outIdx] += real[i] * w
                windowSum[outIdx] += w * w
            }

            frameIdx++
            if (frameIdx % 12 == 0) {
                onProgress?.invoke((frameIdx.toFloat() / totalFrames).coerceIn(0f, 1f))
            }
            pos += HOP_SIZE
        }

        val result = FloatArray(input.size)
        for (i in input.indices) {
            val idx = i + HALF_FFT
            val norm = if (idx < windowSum.size && windowSum[idx] > 1e-3f) windowSum[idx] else 1f
            result[i] = if (idx < output.size) output[idx] / norm else 0f
        }
        return result
    }

    private fun sampleInterpolated(arr: FloatArray, pos: Float): Float {
        val i0 = pos.toInt().coerceIn(0, arr.lastIndex)
        val i1 = (i0 + 1).coerceIn(0, arr.lastIndex)
        val frac = pos - i0
        return arr[i0] * (1f - frac) + arr[i1] * frac
    }

    /**
     * Generates a normalized preview waveform of [bars] peaks from mono PCM samples.
     */
    fun extractWaveform(samples: FloatArray, bars: Int = 72): List<Float> {
        if (samples.isEmpty() || bars <= 0) return List(bars.coerceAtLeast(1)) { 0.08f }
        val step = max(1, samples.size / bars)
        val raw = FloatArray(bars)
        var maxPeak = 0.001f
        for (b in 0 until bars) {
            val start = b * step
            val end = min(samples.size, start + step)
            var peak = 0f
            for (i in start until end) {
                val a = abs(samples[i])
                if (a > peak) peak = a
            }
            raw[b] = peak
            if (peak > maxPeak) maxPeak = peak
        }
        return raw.map { (it / maxPeak).coerceIn(0.06f, 1f) }
    }

    /**
     * Estimates median fundamental pitch (F0) in Hz across voiced segments using autocorrelation.
     */
    fun estimateMedianPitchHz(samples: FloatArray, sampleRate: Int = SAMPLE_RATE): Float? {
        if (samples.size < sampleRate / 4) return null
        val frameSize = 1024
        val hop = 1024
        val minLag = sampleRate / 420 // ~420 Hz upper bound
        val maxLag = sampleRate / 65  // ~65 Hz lower bound
        val estimates = mutableListOf<Float>()

        var pos = 0
        while (pos + frameSize < samples.size && estimates.size < 60) {
            var energy = 0f
            for (i in 0 until frameSize) {
                val s = samples[pos + i]
                energy += s * s
            }
            val rms = sqrt(energy / frameSize)
            if (rms > 0.025f) {
                var bestLag = -1
                var bestCorr = 0f
                for (lag in minLag..min(maxLag, frameSize / 2)) {
                    var sum = 0f
                    var normA = 0f
                    var normB = 0f
                    val limit = frameSize - lag
                    var i = 0
                    while (i < limit) {
                        val a = samples[pos + i]
                        val b = samples[pos + i + lag]
                        sum += a * b
                        normA += a * a
                        normB += b * b
                        i += 2
                    }
                    val denom = sqrt(normA * normB)
                    if (denom > 1e-6f) {
                        val corr = sum / denom
                        if (corr > bestCorr) {
                            bestCorr = corr
                            bestLag = lag
                        }
                    }
                }
                if (bestCorr > 0.55f && bestLag > 0) {
                    estimates.add(sampleRate.toFloat() / bestLag)
                }
            }
            pos += hop * 2
        }

        if (estimates.size < 2) return null
        estimates.sort()
        return estimates[estimates.size / 2]
    }
}
