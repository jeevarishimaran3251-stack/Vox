package com.example.firebase

import androidx.annotation.Keep
import com.example.audio.VoicePreset
import com.example.audio.VoiceSettings
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudVoicePreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val pitchSemitones: Double = 6.0,
    val formantRatio: Double = 1.18,
    val breathiness: Double = 0.22,
    val brightness: Double = 0.25,
    val chestCutHz: Double = 135.0,
    val warmth: Double = 0.28,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toVoiceSettings(): VoiceSettings = VoiceSettings(
        pitchSemitones = pitchSemitones.toFloat().coerceIn(-2f, 14f),
        formantRatio = formantRatio.toFloat().coerceIn(0.90f, 1.45f),
        breathiness = breathiness.toFloat().coerceIn(0f, 1f),
        brightness = brightness.toFloat().coerceIn(-0.6f, 1f),
        chestCutHz = chestCutHz.toFloat().coerceIn(60f, 260f),
        warmth = warmth.toFloat().coerceIn(0f, 1f),
    )

    fun toVoicePreset(): VoicePreset = VoicePreset(
        id = "cloud_$id",
        name = name,
        shortTag = "Synced",
        description = "Custom preset synced from your Google account.",
        settings = toVoiceSettings(),
    )
}

@Keep
@IgnoreExtraProperties
data class CloudClipMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val localClipId: String = "",
    val title: String = "",
    val presetName: String = "",
    val pitchSemitones: Double = 6.0,
    val formantRatio: Double = 1.18,
    val breathiness: Double = 0.22,
    val brightness: Double = 0.25,
    val chestCutHz: Double = 135.0,
    val warmth: Double = 0.28,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val originalPitchHz: Double? = null,
    val shiftedPitchHz: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toVoiceSettings(): VoiceSettings = VoiceSettings(
        pitchSemitones = pitchSemitones.toFloat().coerceIn(-2f, 14f),
        formantRatio = formantRatio.toFloat().coerceIn(0.90f, 1.45f),
        breathiness = breathiness.toFloat().coerceIn(0f, 1f),
        brightness = brightness.toFloat().coerceIn(-0.6f, 1f),
        chestCutHz = chestCutHz.toFloat().coerceIn(60f, 260f),
        warmth = warmth.toFloat().coerceIn(0f, 1f),
    )
}
