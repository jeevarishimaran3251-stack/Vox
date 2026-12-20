package com.example

import com.example.audio.FftProcessor
import com.example.audio.LivePitchShifter
import com.example.audio.VoiceDspEngine
import com.example.audio.VoicePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class VoiceDspEngineTest {
    @Test
    fun fftRoundTripMatchesOriginal() {
        val size = 256
        val fft = FftProcessor(size)
        val real = FloatArray(size) { i -> sin(2.0 * PI * 7 * i / size).toFloat() }
        val original = real.copyOf()
        val imag = FloatArray(size)

        fft.fft(real, imag, inverse = false)
        fft.fft(real, imag, inverse = true)

        for (i in 0 until size) {
            assertEquals("Mismatch at $i", original[i], real[i], 1e-4f)
            assertEquals("Imag residual at $i", 0f, imag[i], 1e-4f)
        }
    }

    @Test
    fun naturalWomanPresetShiftsMaleFundamentalToFemaleRange() {
        val sr = VoiceDspEngine.SAMPLE_RATE
        val durationSec = 1.2f
        val samples = FloatArray((sr * durationSec).toInt()) { i ->
            val t = i.toDouble() / sr
            // Synthetic male vowel-like harmonic tone at 120 Hz
            val h1 = 0.50 * sin(2.0 * PI * 120.0 * t)
            val h2 = 0.30 * sin(2.0 * PI * 240.0 * t)
            val h3 = 0.16 * sin(2.0 * PI * 360.0 * t)
            (h1 + h2 + h3).toFloat() * 0.6f
        }

        val inputHz = VoiceDspEngine.estimateMedianPitchHz(samples, sr)
        assertNotNull("Expected input pitch estimate", inputHz)
        assertTrue("Expected ~120 Hz input, got $inputHz", inputHz!! in 110f..130f)

        val shifted = VoiceDspEngine.process(samples, VoicePresets.NaturalWoman.settings, sr)
        assertEquals("Duration/sample count should remain preserved", samples.size, shifted.size)

        for (v in shifted) {
            assertTrue("Output contains NaN or Infinity", v.isFinite())
            assertTrue("Output clipped beyond [-1, 1]: $v", abs(v) <= 1.0f)
        }

        val outputHz = VoiceDspEngine.estimateMedianPitchHz(shifted, sr)
        assertNotNull("Expected output pitch estimate", outputHz)
        // +6 semitones shifts 120 Hz -> ~169.7 Hz (natural female speaking register)
        assertTrue("Expected shifted pitch ~170 Hz, got $outputHz", outputHz!! in 155f..188f)
    }

    @Test
    fun livePitchShifterProcessesBlocksCleanly() {
        val shifter = LivePitchShifter(VoiceDspEngine.SAMPLE_RATE)
        shifter.updateSettings(VoicePresets.BrightSoprano.settings)
        val input = FloatArray(512) { i ->
            (0.4 * sin(2.0 * PI * 130.0 * i / VoiceDspEngine.SAMPLE_RATE)).toFloat()
        }
        val output = FloatArray(512)
        repeat(8) {
            shifter.processBlock(input, output, input.size)
            for (v in output) {
                assertTrue("Live output invalid: $v", v.isFinite() && abs(v) <= 1.0f)
            }
        }
    }
}
