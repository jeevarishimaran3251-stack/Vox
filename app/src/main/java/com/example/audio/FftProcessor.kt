package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-allocation iterative Radix-2 Cooley-Tukey FFT processor.
 */
class FftProcessor(val size: Int) {
    private val halfSize = size / 2
    private val bitReverse = IntArray(size)
    private val cosTable = FloatArray(halfSize)
    private val sinTable = FloatArray(halfSize)

    init {
        require(size > 0 && (size and (size - 1)) == 0) { "FFT size must be a power of 2" }
        val logN = Integer.numberOfTrailingZeros(size)
        for (i in 0 until size) {
            bitReverse[i] = Integer.reverse(i) ushr (32 - logN)
        }
        for (i in 0 until halfSize) {
            val angle = -2.0 * PI * i / size
            cosTable[i] = cos(angle).toFloat()
            sinTable[i] = sin(angle).toFloat()
        }
    }

    fun fft(real: FloatArray, imag: FloatArray, inverse: Boolean) {
        for (i in 0 until size) {
            val j = bitReverse[i]
            if (j > i) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }

        val sign = if (inverse) -1f else 1f
        var len = 2
        while (len <= size) {
            val halfLen = len ushr 1
            val tableStep = size / len
            var i = 0
            while (i < size) {
                var tableIdx = 0
                for (j in 0 until halfLen) {
                    val c = cosTable[tableIdx]
                    val s = sign * sinTable[tableIdx]
                    val evenIdx = i + j
                    val oddIdx = evenIdx + halfLen
                    val oddR = real[oddIdx]
                    val oddI = imag[oddIdx]
                    val tReal = oddR * c - oddI * s
                    val tImag = oddR * s + oddI * c
                    real[oddIdx] = real[evenIdx] - tReal
                    imag[oddIdx] = imag[evenIdx] - tImag
                    real[evenIdx] += tReal
                    imag[evenIdx] += tImag
                    tableIdx += tableStep
                }
                i += len
            }
            len = len shl 1
        }

        if (inverse) {
            val scale = 1f / size
            for (i in 0 until size) {
                real[i] *= scale
                imag[i] *= scale
            }
        }
    }
}
