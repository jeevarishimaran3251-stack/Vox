package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Manages real microphone recording, low-latency live voice monitor pass-through,
 * and gapless AudioTrack playback with real-time RMS metering and seeking.
 */
class AudioEngineController(private val scope: CoroutineScope) {
    private val sampleRate = VoiceDspEngine.SAMPLE_RATE

    private var recordJob: Job? = null
    private var playJob: Job? = null
    private var monitorJob: Job? = null

    @Volatile
    private var stopRecordingFlag = false

    @Volatile
    private var stopPlaybackFlag = false

    @Volatile
    private var stopMonitorFlag = false

    @Volatile
    private var liveSettings: VoiceSettings = VoicePresets.NaturalWoman.settings

    private val recordedChunks = ArrayList<FloatArray>()
    private val recordLock = Any()

    fun updateLiveSettings(settings: VoiceSettings) {
        liveSettings = settings
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        onLevel: (Float) -> Unit,
        onDurationMs: (Long) -> Unit,
        onFinished: (FloatArray) -> Unit,
        onError: (String) -> Unit,
    ) {
        stopPlayback()
        stopLiveMonitor()
        stopRecordingFlag = false
        synchronized(recordLock) { recordedChunks.clear() }

        recordJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) {
                onError("Microphone buffer initialization failed.")
                return@launch
            }
            val bufferSize = maxOf(minBuf * 2, 4096)
            var audioRecord: AudioRecord? = null
            try {
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize,
                )
                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    onError("Could not initialize microphone recorder.")
                    return@launch
                }

                val shortBuf = ShortArray(1024)
                var totalSamples = 0L
                val maxSamples = sampleRate.toLong() * 60L // 60 sec safety limit
                audioRecord.startRecording()

                while (currentCoroutineContext().isActive && !stopRecordingFlag && totalSamples < maxSamples) {
                    val read = audioRecord.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        val floatChunk = FloatArray(read)
                        var sumSq = 0f
                        for (i in 0 until read) {
                            val s = shortBuf[i] / 32768f
                            floatChunk[i] = s
                            sumSq += s * s
                        }
                        synchronized(recordLock) { recordedChunks.add(floatChunk) }
                        totalSamples += read
                        val rms = sqrt(sumSq / read)
                        onLevel((rms * 4.2f).coerceIn(0f, 1f))
                        onDurationMs((totalSamples * 1000L) / sampleRate)
                    } else if (read < 0) {
                        break
                    }
                }
            } catch (e: Exception) {
                onError(e.message ?: "Recording failed.")
                return@launch
            } finally {
                runCatching { audioRecord?.stop() }
                runCatching { audioRecord?.release() }
                onLevel(0f)
            }

            val merged = synchronized(recordLock) {
                val totalLen = recordedChunks.sumOf { it.size }
                val out = FloatArray(totalLen)
                var pos = 0
                for (chunk in recordedChunks) {
                    chunk.copyInto(out, pos)
                    pos += chunk.size
                }
                recordedChunks.clear()
                out
            }
            onFinished(merged)
        }
    }

    fun stopRecording() {
        stopRecordingFlag = true
    }

    fun startPlayback(
        samples: FloatArray,
        startProgress: Float = 0f,
        onProgress: (Float) -> Unit,
        onLevel: (Float) -> Unit,
        onComplete: () -> Unit,
    ) {
        stopPlayback()
        if (samples.isEmpty()) {
            onComplete()
            return
        }
        stopPlaybackFlag = false

        playJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val bufferBytes = maxOf(minBuf * 2, 8192)
            var track: AudioTrack? = null
            try {
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.play()

                val chunkSize = 1024
                val shortBuf = ShortArray(chunkSize)
                var pos = (startProgress.coerceIn(0f, 0.99f) * samples.size).toInt()
                val total = samples.size

                while (currentCoroutineContext().isActive && !stopPlaybackFlag && pos < total) {
                    val count = min(chunkSize, total - pos)
                    var sumSq = 0f
                    for (i in 0 until count) {
                        val s = samples[pos + i].coerceIn(-1f, 1f)
                        shortBuf[i] = (s * 32767f).toInt().toShort()
                        sumSq += s * s
                    }
                    val written = track.write(shortBuf, 0, count)
                    if (written <= 0) break
                    pos += written
                    val rms = sqrt(sumSq / count)
                    onLevel((rms * 3.8f).coerceIn(0f, 1f))
                    onProgress((pos.toFloat() / total).coerceIn(0f, 1f))
                }
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
                onLevel(0f)
                if (!stopPlaybackFlag) {
                    onProgress(0f)
                    onComplete()
                }
            }
        }
    }

    fun stopPlayback() {
        stopPlaybackFlag = true
        playJob?.cancel()
        playJob = null
    }

    @SuppressLint("MissingPermission")
    fun startLiveMonitor(
        onLevel: (Float) -> Unit,
        onError: (String) -> Unit,
        onStopped: () -> Unit,
    ) {
        stopPlayback()
        stopRecording()
        stopLiveMonitor()
        stopMonitorFlag = false

        monitorJob = scope.launch(Dispatchers.IO) {
            val minIn = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val minOut = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minIn <= 0 || minOut <= 0) {
                onError("Live monitor audio hardware unavailable.")
                onStopped()
                return@launch
            }

            val inBufBytes = maxOf(minIn, 2048)
            val outBufBytes = maxOf(minOut, 2048)
            var record: AudioRecord? = null
            var track: AudioTrack? = null
            val shifter = LivePitchShifter(sampleRate)

            try {
                record = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    inBufBytes,
                )
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(outBufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build()

                if (record.state != AudioRecord.STATE_INITIALIZED || track.state != AudioTrack.STATE_INITIALIZED) {
                    onError("Unable to start live voice monitor.")
                    return@launch
                }

                val frameSize = 512
                val inShort = ShortArray(frameSize)
                val outShort = ShortArray(frameSize)
                val inFloat = FloatArray(frameSize)
                val outFloat = FloatArray(frameSize)

                record.startRecording()
                track.play()

                while (currentCoroutineContext().isActive && !stopMonitorFlag) {
                    val read = record.read(inShort, 0, frameSize)
                    if (read > 0) {
                        shifter.updateSettings(liveSettings)
                        var peak = 0f
                        for (i in 0 until read) {
                            val s = inShort[i] / 32768f
                            inFloat[i] = s
                            val a = abs(s)
                            if (a > peak) peak = a
                        }
                        shifter.processBlock(inFloat, outFloat, read)
                        for (i in 0 until read) {
                            outShort[i] = (outFloat[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        }
                        track.write(outShort, 0, read)
                        onLevel((peak * 2.2f).coerceIn(0f, 1f))
                    }
                }
            } catch (e: Exception) {
                onError(e.message ?: "Live monitor interrupted.")
            } finally {
                runCatching { record?.stop() }
                runCatching { record?.release() }
                runCatching { track?.stop() }
                runCatching { track?.release() }
                onLevel(0f)
                onStopped()
            }
        }
    }

    fun stopLiveMonitor() {
        stopMonitorFlag = true
        monitorJob?.cancel()
        monitorJob = null
    }

    fun release() {
        stopRecording()
        stopPlayback()
        stopLiveMonitor()
    }
}
