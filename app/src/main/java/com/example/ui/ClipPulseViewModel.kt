package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnalysisStage
import com.example.data.CaptionStyle
import com.example.data.GeminiVideoService
import com.example.data.SettingsRepository
import com.example.data.SubtitleCue
import com.example.data.SubtitleLanguage
import com.example.data.UserSettings
import com.example.data.VideoClipperProcessor
import com.example.data.VideoHighlight
import com.example.data.VideoSourceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ClipPulseViewModel"

data class StudioUiState(
    val apiKeyDraft: String = "",
    val apiKeyStatusMessage: String? = null,
    val isVerifyingKey: Boolean = false,
    val urlInput: String = "",
    val selectedVideo: VideoSourceInfo? = null,
    val analysisStage: AnalysisStage = AnalysisStage.Idle,
    val highlights: List<VideoHighlight> = emptyList(),
    val statusBanner: String? = null,
)

class ClipPulseViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val geminiService = GeminiVideoService(application)
    private val videoProcessor = VideoClipperProcessor(application)

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { saved ->
                _uiState.update { current ->
                    if (current.apiKeyDraft.isEmpty() && saved.apiKey.isNotEmpty()) {
                        current.copy(apiKeyDraft = saved.apiKey)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun updateApiKeyDraft(value: String) {
        _uiState.update { it.copy(apiKeyDraft = value, apiKeyStatusMessage = null) }
    }

    fun saveAndVerifyApiKey() {
        val draft = _uiState.value.apiKeyDraft.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isVerifyingKey = true, apiKeyStatusMessage = null) }
            settingsRepo.saveApiKey(draft)
            val result = geminiService.verifyApiKey(draft)
            result.onSuccess { msg ->
                _uiState.update {
                    it.copy(isVerifyingKey = false, apiKeyStatusMessage = msg)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isVerifyingKey = false,
                        apiKeyStatusMessage = err.localizedMessage ?: "Не удалось проверить ключ.",
                    )
                }
            }
        }
    }

    fun setCaptionStyle(style: CaptionStyle) {
        viewModelScope.launch { settingsRepo.saveCaptionStyle(style) }
    }

    fun setSubtitleLanguage(language: SubtitleLanguage) {
        viewModelScope.launch { settingsRepo.saveSubtitleLanguage(language) }
    }

    fun setClipCount(count: Int) {
        viewModelScope.launch { settingsRepo.saveClipCount(count) }
    }

    fun setModelName(model: String) {
        viewModelScope.launch { settingsRepo.saveModelName(model) }
    }

    fun updateUrlInput(url: String) {
        _uiState.update { it.copy(urlInput = url) }
    }

    fun onVideoPicked(uri: Uri) {
        viewModelScope.launch {
            try {
                val info = videoProcessor.inspectVideo(uri, isRemoteDownloaded = false)
                _uiState.update {
                    it.copy(
                        selectedVideo = info,
                        highlights = emptyList(),
                        analysisStage = AnalysisStage.Idle,
                        statusBanner = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect picked video", e)
                _uiState.update {
                    it.copy(analysisStage = AnalysisStage.Error("Не удалось прочитать видеофайл: ${e.localizedMessage}"))
                }
            }
        }
    }

    fun loadVideoFromUrl() {
        val url = _uiState.value.urlInput.trim()
        if (url.isBlank()) {
            _uiState.update {
                it.copy(analysisStage = AnalysisStage.Error("Вставьте прямую ссылку на .mp4 видео."))
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(analysisStage = AnalysisStage.DownloadingUrl(0), statusBanner = null) }
            try {
                val file = geminiService.downloadDirectVideoUrl(url) { pct ->
                    _uiState.update { it.copy(analysisStage = AnalysisStage.DownloadingUrl(pct)) }
                }
                val info = videoProcessor.inspectVideo(Uri.fromFile(file), isRemoteDownloaded = true)
                _uiState.update {
                    it.copy(
                        selectedVideo = info,
                        highlights = emptyList(),
                        analysisStage = AnalysisStage.Idle,
                        statusBanner = "Видео загружено и готово к AI-анализу.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "URL download failed", e)
                _uiState.update {
                    it.copy(
                        analysisStage = AnalysisStage.Error(
                            e.localizedMessage ?: "Ошибка загрузки видео по ссылке."
                        )
                    )
                }
            }
        }
    }

    fun analyzeWithGemini() {
        val video = _uiState.value.selectedVideo
        if (video == null) {
            _uiState.update {
                it.copy(analysisStage = AnalysisStage.Error("Сначала выберите видео из галереи или загрузите по прямой ссылке."))
            }
            return
        }
        val activeSettings = settings.value
        val key = _uiState.value.apiKeyDraft.trim().ifBlank { activeSettings.apiKey.trim() }
        if (key.isBlank()) {
            _uiState.update {
                it.copy(analysisStage = AnalysisStage.Error("Введите ваш Gemini API-ключ в настройках сверху."))
            }
            return
        }

        viewModelScope.launch {
            if (key != activeSettings.apiKey) {
                settingsRepo.saveApiKey(key)
            }
            _uiState.update { it.copy(statusBanner = null) }
            try {
                val clips = geminiService.analyzeVideoForHighlights(
                    apiKey = key,
                    modelName = activeSettings.modelName,
                    videoInfo = video,
                    clipCount = activeSettings.clipCount,
                    language = activeSettings.subtitleLanguage,
                    onStageChange = { stage ->
                        _uiState.update { it.copy(analysisStage = stage) }
                    },
                )
                if (clips.isEmpty()) {
                    _uiState.update {
                        it.copy(analysisStage = AnalysisStage.Error("Gemini не нашёл подходящих фрагментов в этом видео."))
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            highlights = clips,
                            analysisStage = AnalysisStage.Ready(clips.size),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini video analysis failed", e)
                _uiState.update {
                    it.copy(
                        analysisStage = AnalysisStage.Error(
                            e.localizedMessage ?: "Ошибка анализа видео через Gemini API."
                        )
                    )
                }
            }
        }
    }

    fun updateSubtitleText(highlightId: String, cueId: String, newText: String) {
        _uiState.update { state ->
            state.copy(
                highlights = state.highlights.map { hl ->
                    if (hl.id != highlightId) hl
                    else hl.copy(
                        subtitles = hl.subtitles.map { cue ->
                            if (cue.id == cueId) cue.copy(text = newText) else cue
                        },
                        exportedFilePath = null,
                    )
                }
            )
        }
    }

    fun exportHighlightToVerticalMp4(highlightId: String) {
        val video = _uiState.value.selectedVideo ?: return
        val highlight = _uiState.value.highlights.firstOrNull { it.id == highlightId } ?: return
        if (highlight.isExporting) return

        viewModelScope.launch {
            updateHighlight(highlightId) {
                it.copy(isExporting = true, exportProgress = 0, exportError = null)
            }
            try {
                val outFile = videoProcessor.exportVerticalClip(
                    sourceUri = video.uri,
                    highlight = highlight,
                    captionStyle = settings.value.captionStyle,
                    onProgress = { pct ->
                        updateHighlight(highlightId) { it.copy(exportProgress = pct) }
                    },
                )
                updateHighlight(highlightId) {
                    it.copy(
                        isExporting = false,
                        exportProgress = 100,
                        exportedFilePath = outFile.absolutePath,
                        savedToGalleryUri = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                updateHighlight(highlightId) {
                    it.copy(
                        isExporting = false,
                        exportError = e.localizedMessage ?: "Не удалось отрендерить 9:16 клип.",
                    )
                }
            }
        }
    }

    fun saveExportedClipToGallery(highlightId: String) {
        val highlight = _uiState.value.highlights.firstOrNull { it.id == highlightId } ?: return
        val path = highlight.exportedFilePath ?: return

        viewModelScope.launch {
            try {
                val uri = videoProcessor.saveClipToGallery(path, highlight.title)
                updateHighlight(highlightId) {
                    it.copy(savedToGalleryUri = uri.toString(), exportError = null)
                }
                _uiState.update { it.copy(statusBanner = "Клип «${highlight.title}» сохранён в Movies/ClipPulse.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Save to gallery failed", e)
                updateHighlight(highlightId) {
                    it.copy(exportError = e.localizedMessage ?: "Ошибка сохранения в галерею.")
                }
            }
        }
    }

    fun getHighlight(highlightId: String): VideoHighlight? =
        _uiState.value.highlights.firstOrNull { it.id == highlightId }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun updateHighlight(id: String, transform: (VideoHighlight) -> VideoHighlight) {
        _uiState.update { state ->
            state.copy(
                highlights = state.highlights.map { if (it.id == id) transform(it) else it }
            )
        }
    }
}
