package com.example.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    fun formatDuration(ms: Long): String {
        val totalTenths = (ms / 100L).coerceAtLeast(0L)
        val tenths = totalTenths % 10L
        val totalSeconds = totalTenths / 10L
        val seconds = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun formatDurationShort(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val seconds = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    fun formatSemitones(st: Float): String {
        val rounded = String.format(Locale.US, "%.1f", abs(st))
        return when {
            st > 0.05f -> "+$rounded st"
            st < -0.05f -> "-$rounded st"
            else -> "0.0 st"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatRelativeDate(millis: Long): String {
        val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.US)
        return fmt.format(Date(millis))
    }
}
