package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * RBJ Audio EQ Cookbook Biquad filter for vocal sculpting (high-pass, band-pass, peaking, high-shelf).
 */
class BiquadFilter {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f

    private var z1 = 0f
    private var z2 = 0f

    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    fun configureHighPass(sampleRate: Float, freqHz: Float, q: Float = 0.707f) {
        val clamped = freqHz.coerceIn(20f, sampleRate * 0.45f)
        val w0 = (2.0 * PI * clamped / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2f * q)
        val a0 = 1f + alpha

        b0 = ((1f + cosW0) * 0.5f) / a0
        b1 = -(1f + cosW0) / a0
        b2 = ((1f + cosW0) * 0.5f) / a0
        a1 = (-2f * cosW0) / a0
        a2 = (1f - alpha) / a0
    }

    fun configureBandPass(sampleRate: Float, freqHz: Float, q: Float = 1.0f) {
        val clamped = freqHz.coerceIn(40f, sampleRate * 0.45f)
        val w0 = (2.0 * PI * clamped / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2f * q)
        val a0 = 1f + alpha

        b0 = alpha / a0
        b1 = 0f
        b2 = -alpha / a0
        a1 = (-2f * cosW0) / a0
        a2 = (1f - alpha) / a0
    }

    fun configurePeaking(sampleRate: Float, freqHz: Float, q: Float, gainDb: Float) {
        val clamped = freqHz.coerceIn(30f, sampleRate * 0.45f)
        val a = 10.0.pow(gainDb.toDouble() / 40.0).toFloat()
        val w0 = (2.0 * PI * clamped / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2f * q)
        val a0 = 1f + alpha / a

        b0 = (1f + alpha * a) / a0
        b1 = (-2f * cosW0) / a0
        b2 = (1f - alpha * a) / a0
        a1 = (-2f * cosW0) / a0
        a2 = (1f - alpha / a) / a0
    }

    fun configureHighShelf(sampleRate: Float, freqHz: Float, gainDb: Float, slope: Float = 0.8f) {
        val clamped = freqHz.coerceIn(100f, sampleRate * 0.45f)
        val a = 10.0.pow(gainDb.toDouble() / 40.0).toFloat()
        val w0 = (2.0 * PI * clamped / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = (sinW0 / 2f) * sqrt(((a + 1f / a) * (1f / slope - 1f) + 2f).coerceAtLeast(0.001f))
        val twoSqrtAAlpha = 2f * sqrt(a) * alpha
        val a0 = (a + 1f) - (a - 1f) * cosW0 + twoSqrtAAlpha

        b0 = (a * ((a + 1f) + (a - 1f) * cosW0 + twoSqrtAAlpha)) / a0
        b1 = (-2f * a * ((a - 1f) + (a + 1f) * cosW0)) / a0
        b2 = (a * ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha)) / a0
        a1 = (2f * ((a - 1f) - (a + 1f) * cosW0)) / a0
        a2 = ((a + 1f) - (a - 1f) * cosW0 - twoSqrtAAlpha) / a0
    }

    fun process(sample: Float): Float {
        val out = b0 * sample + z1
        z1 = b1 * sample - a1 * out + z2
        z2 = b2 * sample - a2 * out
        return out
    }
}
