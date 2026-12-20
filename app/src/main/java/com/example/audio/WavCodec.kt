package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Reads/writes 16-bit PCM mono WAV files and decodes imported audio formats via MediaExtractor + MediaCodec.
 */
object WavCodec {
    private const val MAX_DECODE_SECONDS = 90

    fun writeWavFile(file: File, samples: FloatArray, sampleRate: Int = VoiceDspEngine.SAMPLE_RATE) {
        file.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            writeWavStream(out, samples, sampleRate)
        }
    }

    fun writeWavStream(out: OutputStream, samples: FloatArray, sampleRate: Int = VoiceDspEngine.SAMPLE_RATE) {
        val numChannels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * numChannels * bitsPerSample / 8
        val blockAlign = numChannels * bitsPerSample / 8
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1.toShort()) // PCM format
            putShort(numChannels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        out.write(header.array())

        val chunkBytes = ByteArray(8192)
        val chunkBuf = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN)
        var i = 0
        while (i < samples.size) {
            chunkBuf.clear()
            val end = min(samples.size, i + 4096)
            for (j in i until end) {
                val clamped = samples[j].coerceIn(-1f, 1f)
                val pcm = (clamped * 32767f).toInt().toShort()
                chunkBuf.putShort(pcm)
            }
            out.write(chunkBytes, 0, (end - i) * 2)
            i = end
        }
        out.flush()
    }

    fun readWavFile(file: File, targetSampleRate: Int = VoiceDspEngine.SAMPLE_RATE): FloatArray {
        val bytes = BufferedInputStream(FileInputStream(file)).use { it.readBytes() }
        return decodeWavBytes(bytes, targetSampleRate) ?: FloatArray(0)
    }

    private fun decodeWavBytes(bytes: ByteArray, targetSampleRate: Int): FloatArray? {
        if (bytes.size < 44) return null
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var channels = 1
        var sampleRate = targetSampleRate
        var bitsPerSample = 16
        var audioFormat = 1
        var dataOffset = -1
        var dataSize = 0

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(offset + 4)
            if (chunkSize < 0) break
            val payloadOffset = offset + 8
            if (chunkId == "fmt " && chunkSize >= 16 && payloadOffset + 16 <= bytes.size) {
                audioFormat = buf.getShort(payloadOffset).toInt() and 0xFFFF
                channels = buf.getShort(payloadOffset + 2).toInt() and 0xFFFF
                sampleRate = buf.getInt(payloadOffset + 4)
                bitsPerSample = buf.getShort(payloadOffset + 14).toInt() and 0xFFFF
            } else if (chunkId == "data") {
                dataOffset = payloadOffset
                dataSize = min(chunkSize, bytes.size - payloadOffset)
                break
            }
            offset = payloadOffset + chunkSize + (chunkSize and 1)
        }

        if (dataOffset < 0 || dataSize <= 0 || channels <= 0 || sampleRate <= 0) return null
        if (audioFormat != 1 || bitsPerSample != 16) return null

        val bytesPerFrame = channels * 2
        val totalFrames = dataSize / bytesPerFrame
        val maxFrames = min(totalFrames, sampleRate * MAX_DECODE_SECONDS)
        val mono = FloatArray(maxFrames)

        var pos = dataOffset
        for (f in 0 until maxFrames) {
            var sum = 0f
            for (c in 0 until channels) {
                sum += buf.getShort(pos) / 32768f
                pos += 2
            }
            mono[f] = sum / channels
        }

        return resampleLinear(mono, sampleRate, targetSampleRate)
    }

    /**
     * Decodes any Android-supported audio URI (WAV, MP3, M4A, AAC, OGG, FLAC) into 44.1 kHz mono PCM float.
     */
    fun decodeUriToMonoPcm(
        context: Context,
        uri: Uri,
        targetSampleRate: Int = VoiceDspEngine.SAMPLE_RATE,
    ): FloatArray {
        // Fast-path for standard PCM WAV files
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                val decoded = decodeWavBytes(bytes, targetSampleRate)
                if (decoded != null && decoded.isNotEmpty()) return decoded
            }
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                throw IllegalArgumentException("No audio track found in selected file.")
            }

            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("Unsupported audio format.")
            var srcSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val maxSrcSamples = srcSampleRate * MAX_DECODE_SECONDS
            var collected = FloatArray(min(maxSrcSamples, srcSampleRate * 15))
            var collectedSize = 0
            var inputDone = false
            var outputDone = false

            while (!outputDone && collectedSize < maxSrcSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    sampleSize,
                                    extractor.sampleTime,
                                    0,
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }

                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0 && srcChannels > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val frames = shortBuf.remaining() / srcChannels
                            val needed = collectedSize + frames
                            if (needed > collected.size) {
                                val newCap = min(maxSrcSamples, maxOf(needed, collected.size * 2))
                                collected = collected.copyOf(newCap)
                            }
                            for (f in 0 until frames) {
                                if (collectedSize >= maxSrcSamples) break
                                var sum = 0f
                                for (c in 0 until srcChannels) {
                                    sum += shortBuf.get() / 32768f
                                }
                                collected[collectedSize++] = sum / srcChannels
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (collectedSize == 0) {
                throw IllegalArgumentException("Audio file appears empty or unreadable.")
            }
            return resampleLinear(collected.copyOf(collectedSize), srcSampleRate, targetSampleRate)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (srcRate == dstRate || input.isEmpty()) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        val lastIdx = input.lastIndex
        for (i in 0 until outLen) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, lastIdx)
            val i1 = min(i0 + 1, lastIdx)
            val frac = (pos - i0).toFloat()
            out[i] = input[i0] * (1f - frac) + input[i1] * frac
        }
        return out
    }
}
