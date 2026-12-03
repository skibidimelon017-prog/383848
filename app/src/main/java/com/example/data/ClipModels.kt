package com.example.data

import android.net.Uri
import java.util.Locale

enum class CaptionStyle(val id: String, val displayName: String, val subtitle: String) {
    BOLD_KINETIC(
        id = "bold_kinetic",
        displayName = "Кинетик (Shorts)",
        subtitle = "Жирный белый шрифт с чёрной обводкой и жёлтым акцентом",
    ),
    CYBER_PILL(
        id = "cyber_pill",
        displayName = "Неон-плашка",
        subtitle = "Контрастная тёмная плашка с неоновым выделением",
    ),
    MINIMAL_GLOW(
        id = "minimal_glow",
        displayName = "Минимал",
        subtitle = "Аккуратный полупрозрачный текст с мягкой тенью",
    ),
}

enum class SubtitleLanguage(val code: String, val label: String) {
    AUTO("auto", "Авто"),
    RU("ru", "Русский"),
    EN("en", "English"),
}

data class SubtitleCue(
    val id: String,
    val startOffsetSec: Double,
    val endOffsetSec: Double,
    val text: String,
    val highlightWord: String? = null,
)

data class VideoHighlight(
    val id: String,
    val title: String,
    val hook: String,
    val reason: String,
    val viralScore: Int,
    val startSec: Double,
    val endSec: Double,
    val subtitles: List<SubtitleCue>,
    val exportedFilePath: String? = null,
    val savedToGalleryUri: String? = null,
    val isExporting: Boolean = false,
    val exportProgress: Int = 0,
    val exportError: String? = null,
) {
    val durationSec: Double
        get() = (endSec - startSec).coerceAtLeast(1.0)
}

data class VideoSourceInfo(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val isRemoteDownloaded: Boolean = false,
)

sealed interface AnalysisStage {
    data object Idle : AnalysisStage
    data class DownloadingUrl(val progressPercent: Int?) : AnalysisStage
    data class UploadingVideo(val progressPercent: Int?) : AnalysisStage
    data object ProcessingOnGemini : AnalysisStage
    data object FindingHighlights : AnalysisStage
    data class Ready(val highlightsCount: Int) : AnalysisStage
    data class Error(val message: String) : AnalysisStage
}

fun formatTimeSec(totalSeconds: Double): String {
    val safe = totalSeconds.coerceAtLeast(0.0)
    val mins = (safe.toInt()) / 60
    val secs = (safe.toInt()) % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 МБ"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f ГБ", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f МБ", mb)
    }
}
