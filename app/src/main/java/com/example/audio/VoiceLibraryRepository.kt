package com.example.audio

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedVoiceClip(
    val id: String,
    val title: String,
    val presetId: String?,
    val presetName: String,
    val settings: VoiceSettings,
    val durationMs: Long,
    val createdAtMillis: Long,
    val fileSizeBytes: Long,
    val waveform: List<Float>,
    val originalPitchHz: Float?,
    val shiftedPitchHz: Float?,
)

/**
 * Local file-backed repository storing both transformed and original WAV clips
 * plus JSON metadata inside app-private storage (zero broad storage permissions needed).
 */
class VoiceLibraryRepository(private val context: Context) {
    private val dir: File
        get() = File(context.filesDir, "recordings").apply { mkdirs() }

    private val indexFile: File
        get() = File(dir, "index.json")

    fun transformedFile(id: String): File = File(dir, "${id}_female.wav")
    fun originalFile(id: String): File = File(dir, "${id}_orig.wav")

    suspend fun loadClips(): List<SavedVoiceClip> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            val raw = indexFile.readText()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val wav = transformedFile(id)
                    if (!wav.exists()) continue
                    val settingsObj = obj.optJSONObject("settings")
                    val settings = if (settingsObj != null) {
                        VoiceSettings(
                            pitchSemitones = settingsObj.optDouble("pitch", 6.0).toFloat(),
                            formantRatio = settingsObj.optDouble("formant", 1.18).toFloat(),
                            breathiness = settingsObj.optDouble("breathiness", 0.22).toFloat(),
                            brightness = settingsObj.optDouble("brightness", 0.25).toFloat(),
                            chestCutHz = settingsObj.optDouble("chestCutHz", 135.0).toFloat(),
                            warmth = settingsObj.optDouble("warmth", 0.28).toFloat(),
                        )
                    } else {
                        VoicePresets.NaturalWoman.settings
                    }
                    val wfArr = obj.optJSONArray("waveform")
                    val wf = if (wfArr != null && wfArr.length() > 0) {
                        List(wfArr.length()) { idx -> wfArr.optDouble(idx, 0.2).toFloat() }
                    } else {
                        List(36) { 0.25f }
                    }
                    val origHz = if (obj.has("origHz") && !obj.isNull("origHz")) obj.optDouble("origHz").toFloat() else null
                    val shiftHz = if (obj.has("shiftHz") && !obj.isNull("shiftHz")) obj.optDouble("shiftHz").toFloat() else null

                    add(
                        SavedVoiceClip(
                            id = id,
                            title = obj.optString("title", "Voice Clip"),
                            presetId = obj.optString("presetId").ifBlank { null },
                            presetName = obj.optString("presetName", "Custom"),
                            settings = settings,
                            durationMs = obj.optLong("durationMs", 0L),
                            createdAtMillis = obj.optLong("createdAt", System.currentTimeMillis()),
                            fileSizeBytes = wav.length(),
                            waveform = wf,
                            originalPitchHz = origHz,
                            shiftedPitchHz = shiftHz,
                        )
                    )
                }
            }.sortedByDescending { it.createdAtMillis }
        }.getOrElse { emptyList() }
    }

    suspend fun saveClip(
        title: String,
        presetId: String?,
        presetName: String,
        settings: VoiceSettings,
        originalSamples: FloatArray,
        transformedSamples: FloatArray,
        originalPitchHz: Float?,
        shiftedPitchHz: Float?,
    ): SavedVoiceClip = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString().take(12)
        val femaleFile = transformedFile(id)
        val origFile = originalFile(id)

        WavCodec.writeWavFile(femaleFile, transformedSamples)
        WavCodec.writeWavFile(origFile, originalSamples)

        val clip = SavedVoiceClip(
            id = id,
            title = title.trim().ifBlank { "Voice ${System.currentTimeMillis() % 10000}" },
            presetId = presetId,
            presetName = presetName,
            settings = settings,
            durationMs = (transformedSamples.size.toLong() * 1000L) / VoiceDspEngine.SAMPLE_RATE,
            createdAtMillis = System.currentTimeMillis(),
            fileSizeBytes = femaleFile.length(),
            waveform = VoiceDspEngine.extractWaveform(transformedSamples, bars = 40),
            originalPitchHz = originalPitchHz,
            shiftedPitchHz = shiftedPitchHz,
        )

        val current = loadClips().toMutableList()
        current.add(0, clip)
        persistIndex(current)
        clip
    }

    suspend fun renameClip(id: String, newTitle: String): List<SavedVoiceClip> = withContext(Dispatchers.IO) {
        val clean = newTitle.trim().ifBlank { return@withContext loadClips() }
        val updated = loadClips().map { if (it.id == id) it.copy(title = clean) else it }
        persistIndex(updated)
        updated
    }

    suspend fun deleteClip(id: String): List<SavedVoiceClip> = withContext(Dispatchers.IO) {
        transformedFile(id).delete()
        originalFile(id).delete()
        val updated = loadClips().filterNot { it.id == id }
        persistIndex(updated)
        updated
    }

    suspend fun loadClipAudio(id: String): Pair<FloatArray, FloatArray>? = withContext(Dispatchers.IO) {
        val fFile = transformedFile(id)
        if (!fFile.exists()) return@withContext null
        val oFile = originalFile(id)
        val transformed = WavCodec.readWavFile(fFile)
        val original = if (oFile.exists()) WavCodec.readWavFile(oFile) else transformed
        if (transformed.isEmpty()) return@withContext null
        original to transformed
    }

    fun getShareUriForTemp(samples: FloatArray, displayName: String): Uri {
        val cacheDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "voxshift_voice" }
        val outFile = File(cacheDir, "$safeName.wav")
        WavCodec.writeWavFile(outFile, samples)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    fun getShareUriForSaved(clip: SavedVoiceClip): Uri {
        val file = transformedFile(clip.id)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun exportToUri(uri: Uri, samples: FloatArray): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                WavCodec.writeWavStream(out, samples)
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    private fun persistIndex(clips: List<SavedVoiceClip>) {
        val arr = JSONArray()
        for (clip in clips) {
            val sObj = JSONObject().apply {
                put("pitch", clip.settings.pitchSemitones.toDouble())
                put("formant", clip.settings.formantRatio.toDouble())
                put("breathiness", clip.settings.breathiness.toDouble())
                put("brightness", clip.settings.brightness.toDouble())
                put("chestCutHz", clip.settings.chestCutHz.toDouble())
                put("warmth", clip.settings.warmth.toDouble())
            }
            val wfArr = JSONArray().apply {
                clip.waveform.forEach { put(it.toDouble()) }
            }
            val obj = JSONObject().apply {
                put("id", clip.id)
                put("title", clip.title)
                put("presetId", clip.presetId ?: "")
                put("presetName", clip.presetName)
                put("settings", sObj)
                put("durationMs", clip.durationMs)
                put("createdAt", clip.createdAtMillis)
                put("waveform", wfArr)
                if (clip.originalPitchHz != null) put("origHz", clip.originalPitchHz.toDouble())
                if (clip.shiftedPitchHz != null) put("shiftHz", clip.shiftedPitchHz.toDouble())
            }
            arr.put(obj)
        }
        indexFile.writeText(arr.toString())
    }
}
