package com.example.audio

import kotlin.math.pow

data class VoiceSettings(
    val pitchSemitones: Float = 6.0f,
    val formantRatio: Float = 1.18f,
    val breathiness: Float = 0.22f,
    val brightness: Float = 0.28f,
    val chestCutHz: Float = 135f,
    val warmth: Float = 0.25f,
) {
    val pitchFactor: Float
        get() = 2.0.pow(pitchSemitones.toDouble() / 12.0).toFloat()

    fun shiftedFrequencyEstimate(baseHz: Float): Float = baseHz * pitchFactor
}

data class VoicePreset(
    val id: String,
    val name: String,
    val shortTag: String,
    val description: String,
    val settings: VoiceSettings,
)

object VoicePresets {
    val NaturalWoman = VoicePreset(
        id = "natural_woman",
        name = "Natural Woman",
        shortTag = "Balanced",
        description = "Warm, lifelike male-to-female shift with preserved vocal clarity.",
        settings = VoiceSettings(
            pitchSemitones = 6.0f,
            formantRatio = 1.18f,
            breathiness = 0.22f,
            brightness = 0.25f,
            chestCutHz = 135f,
            warmth = 0.28f,
        ),
    )

    val SoftWarm = VoicePreset(
        id = "soft_warm",
        name = "Soft & Warm",
        shortTag = "Gentle",
        description = "Silky, intimate tone with soft breathiness and smooth mids.",
        settings = VoiceSettings(
            pitchSemitones = 5.0f,
            formantRatio = 1.14f,
            breathiness = 0.42f,
            brightness = 0.08f,
            chestCutHz = 120f,
            warmth = 0.48f,
        ),
    )

    val BrightSoprano = VoicePreset(
        id = "bright_soprano",
        name = "Bright Soprano",
        shortTag = "Radiant",
        description = "Higher, crisp feminine resonance with sparkling top-end air.",
        settings = VoiceSettings(
            pitchSemitones = 8.5f,
            formantRatio = 1.26f,
            breathiness = 0.28f,
            brightness = 0.55f,
            chestCutHz = 170f,
            warmth = 0.18f,
        ),
    )

    val CalmAlto = VoicePreset(
        id = "calm_alto",
        name = "Calm Alto",
        shortTag = "Subtle",
        description = "Grounded, effortless feminization ideal for speaking voices.",
        settings = VoiceSettings(
            pitchSemitones = 4.0f,
            formantRatio = 1.11f,
            breathiness = 0.14f,
            brightness = 0.18f,
            chestCutHz = 115f,
            warmth = 0.34f,
        ),
    )

    val PodcastHost = VoicePreset(
        id = "podcast_host",
        name = "Podcast Host",
        shortTag = "Studio EQ",
        description = "Focused broadcast presence with trimmed rumble and crisp diction.",
        settings = VoiceSettings(
            pitchSemitones = 5.5f,
            formantRatio = 1.16f,
            breathiness = 0.12f,
            brightness = 0.45f,
            chestCutHz = 148f,
            warmth = 0.30f,
        ),
    )

    val YoungGirl = VoicePreset(
        id = "young_girl",
        name = "Young Girl",
        shortTag = "Light",
        description = "Higher pitch and shorter vocal tract resonance for a bright youthful timbre.",
        settings = VoiceSettings(
            pitchSemitones = 10.5f,
            formantRatio = 1.32f,
            breathiness = 0.32f,
            brightness = 0.40f,
            chestCutHz = 195f,
            warmth = 0.20f,
        ),
    )

    val AnimePlayful = VoicePreset(
        id = "anime_playful",
        name = "Anime Bright",
        shortTag = "Playful",
        description = "Expressive, shimmering high-register voice shift.",
        settings = VoiceSettings(
            pitchSemitones = 12.0f,
            formantRatio = 1.36f,
            breathiness = 0.24f,
            brightness = 0.65f,
            chestCutHz = 210f,
            warmth = 0.15f,
        ),
    )

    val All = listOf(
        NaturalWoman,
        SoftWarm,
        BrightSoprano,
        CalmAlto,
        PodcastHost,
        YoungGirl,
        AnimePlayful,
    )

    fun findById(id: String?): VoicePreset? = All.firstOrNull { it.id == id }
}
