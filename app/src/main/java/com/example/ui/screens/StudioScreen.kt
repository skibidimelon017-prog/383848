package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.AnalysisStage
import com.example.data.CaptionStyle
import com.example.data.SubtitleCue
import com.example.data.SubtitleLanguage
import com.example.data.UserSettings
import com.example.data.VideoHighlight
import com.example.data.formatFileSize
import com.example.data.formatTimeSec
import com.example.ui.StudioUiState
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import java.io.File

@Composable
fun StudioScreen(
    uiState: StudioUiState,
    settings: UserSettings,
    onApiKeyChange: (String) -> Unit,
    onVerifyAndSaveKey: () -> Unit,
    onModelChange: (String) -> Unit,
    onCaptionStyleChange: (CaptionStyle) -> Unit,
    onLanguageChange: (SubtitleLanguage) -> Unit,
    onClipCountChange: (Int) -> Unit,
    onUrlChange: (String) -> Unit,
    onLoadUrl: () -> Unit,
    onVideoPicked: (android.net.Uri) -> Unit,
    onAnalyzeClick: () -> Unit,
    onPreviewHighlight: (String) -> Unit,
    onExportHighlight: (String) -> Unit,
    onSaveToGallery: (String) -> Unit,
    onUpdateSubtitle: (String, String, String) -> Unit,
    onDismissBanner: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showApiKeyExpanded by remember { mutableStateOf(settings.apiKey.isBlank()) }
    var editingCueTarget by remember { mutableStateOf<Pair<String, SubtitleCue>?>(null) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onVideoPicked(uri)
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onDismissBanner()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    StudioHeroBanner(
                        hasApiKey = settings.apiKey.isNotBlank(),
                        onToggleKeyPanel = { showApiKeyExpanded = !showApiKeyExpanded },
                    )
                }

                item {
                    AnimatedVisibility(visible = showApiKeyExpanded || settings.apiKey.isBlank()) {
                        ApiKeyCard(
                            apiKeyDraft = uiState.apiKeyDraft,
                            selectedModel = settings.modelName,
                            statusMessage = uiState.apiKeyStatusMessage,
                            isVerifying = uiState.isVerifyingKey,
                            onKeyChange = onApiKeyChange,
                            onModelChange = onModelChange,
                            onVerifySave = onVerifyAndSaveKey,
                        )
                    }
                }

                item {
                    VideoInputCard(
                        uiState = uiState,
                        onPickFromGallery = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        onUrlChange = onUrlChange,
                        onLoadUrl = onLoadUrl,
                    )
                }

                item {
                    StudioOptionsCard(
                        settings = settings,
                        onCaptionStyleChange = onCaptionStyleChange,
                        onLanguageChange = onLanguageChange,
                        onClipCountChange = onClipCountChange,
                        onAnalyzeClick = onAnalyzeClick,
                        isAnalyzing = uiState.analysisStage is AnalysisStage.UploadingVideo ||
                            uiState.analysisStage is AnalysisStage.ProcessingOnGemini ||
                            uiState.analysisStage is AnalysisStage.FindingHighlights ||
                            uiState.analysisStage is AnalysisStage.DownloadingUrl,
                        analysisStage = uiState.analysisStage,
                    )
                }

                if (uiState.highlights.isEmpty()) {
                    item {
                        EmptyHighlightsCard()
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Найденные шортсы (${uiState.highlights.size})",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = "9:16 • H.264",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    items(uiState.highlights, key = { it.id }) { highlight ->
                        HighlightCard(
                            highlight = highlight,
                            onPreview = { onPreviewHighlight(highlight.id) },
                            onExport = { onExportHighlight(highlight.id) },
                            onSaveToGallery = { onSaveToGallery(highlight.id) },
                            onShare = { path -> shareClipFile(context, path, highlight.title) },
                            onEditCue = { cue -> editingCueTarget = highlight.id to cue },
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    editingCueTarget?.let { (highlightId, cue) ->
        EditSubtitleDialog(
            cue = cue,
            onDismiss = { editingCueTarget = null },
            onSave = { updatedText ->
                onUpdateSubtitle(highlightId, cue.id, updatedText)
                editingCueTarget = null
            },
        )
    }
}

@Composable
private fun StudioHeroBanner(
    hasApiKey: Boolean,
    onToggleKeyPanel: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_hero_1796279425882),
                contentDescription = "ClipPulse Studio Banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xAA0E1016),
                                Color(0xE60E1016),
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCut,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = "ClipPulse",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (hasApiKey) Color(0x332EC4B6) else Color(0x33FF4D6D),
                        border = BorderStroke(
                            1.dp,
                            if (hasApiKey) EmeraldSuccess else MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .testTag("toggle_api_key_chip")
                            .clickable(onClick = onToggleKeyPanel),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "Настроить Gemini API-ключ",
                                tint = if (hasApiKey) EmeraldSuccess else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (hasApiKey) "API подключён" else "Нужен ключ",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                        }
                    }
                }

                Text(
                    text = "AI-нарезка длинных видео в вертикальные 9:16 Shorts, Reels и TikTok с готовыми субтитрами.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD6DCEB),
                )
            }
        }
    }
}

@Composable
private fun ApiKeyCard(
    apiKeyDraft: String,
    selectedModel: String,
    statusMessage: String?,
    isVerifying: Boolean,
    onKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onVerifySave: () -> Unit,
) {
    var keyVisible by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = ElectricCyan,
                )
                Text(
                    text = "Ваш Gemini API-ключ",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = onKeyChange,
                label = { Text("Введите Gemini API Key (AIza...)") },
                singleLine = true,
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (keyVisible) "Скрыть ключ" else "Показать ключ",
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("api_key_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("gemini-2.5-flash", "gemini-2.5-pro").forEach { model ->
                    FilterChip(
                        selected = selectedModel == model,
                        onClick = { onModelChange(model) },
                        label = {
                            Text(
                                text = if (model == "gemini-2.5-flash") "2.5 Flash (быстро)" else "2.5 Pro (точно)",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Хранится локально на устройстве",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onVerifySave,
                    enabled = !isVerifying && apiKeyDraft.isNotBlank(),
                    modifier = Modifier.testTag("verify_key_button"),
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Сохранить и проверить")
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                val isSuccess = statusMessage.contains("подтверждён", ignoreCase = true)
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSuccess) EmeraldSuccess else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun VideoInputCard(
    uiState: StudioUiState,
    onPickFromGallery: () -> Unit,
    onUrlChange: (String) -> Unit,
    onLoadUrl: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "1. Исходное видео",
                style = MaterialTheme.typography.titleMedium,
            )

            Button(
                onClick = onPickFromGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("pick_video_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
            ) {
                Icon(
                    imageVector = Icons.Default.VideoLibrary,
                    contentDescription = null,
                    tint = ElectricCyan,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Выбрать видео из галереи",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = onUrlChange,
                    label = { Text("Или прямая ссылка (.mp4)") },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("url_input"),
                )
                OutlinedButton(
                    onClick = onLoadUrl,
                    enabled = uiState.urlInput.isNotBlank() && uiState.analysisStage !is AnalysisStage.DownloadingUrl,
                    modifier = Modifier
                        .height(56.dp)
                        .testTag("load_url_button"),
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Загрузить по ссылке")
                }
            }

            uiState.selectedVideo?.let { video ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.MovieCreation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatTimeSec(video.durationMs / 1000.0)} • ${video.width}×${video.height} • ${formatFileSize(video.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Видео выбрано",
                            tint = EmeraldSuccess,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioOptionsCard(
    settings: UserSettings,
    onCaptionStyleChange: (CaptionStyle) -> Unit,
    onLanguageChange: (SubtitleLanguage) -> Unit,
    onClipCountChange: (Int) -> Unit,
    onAnalyzeClick: () -> Unit,
    isAnalyzing: Boolean,
    analysisStage: AnalysisStage,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "2. Стиль субтитров и параметры нарезки",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CaptionStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.captionStyle == style,
                        onClick = { onCaptionStyleChange(style) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Subtitles,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(style.displayName) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubtitleLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.subtitleLanguage == lang,
                            onClick = { onLanguageChange(lang) },
                            label = { Text(lang.label) },
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Клипов:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(2, 3, 5).forEach { count ->
                        FilterChip(
                            selected = settings.clipCount == count,
                            onClick = { onClipCountChange(count) },
                            label = { Text("$count") },
                        )
                    }
                }
            }

            Button(
                onClick = onAnalyzeClick,
                enabled = !isAnalyzing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("analyze_button"),
            ) {
                if (isAnalyzing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isAnalyzing) "Gemini анализирует видео..." else "Найти хайлайты и субтитры",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            AnalysisStatusBanner(analysisStage)
        }
    }
}

@Composable
private fun AnalysisStatusBanner(stage: AnalysisStage) {
    when (stage) {
        AnalysisStage.Idle -> Unit
        is AnalysisStage.DownloadingUrl -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Скачивание видео: ${stage.progressPercent?.let { "$it%" } ?: "..."}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ElectricCyan,
                )
                if (stage.progressPercent != null) {
                    LinearProgressIndicator(
                        progress = { stage.progressPercent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        is AnalysisStage.UploadingVideo -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Загрузка в Gemini Files API: ${stage.progressPercent ?: 0}%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ElectricCyan,
                )
                LinearProgressIndicator(
                    progress = { (stage.progressPercent ?: 0) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        AnalysisStage.ProcessingOnGemini -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Декодирование аудио и кадров на сервере Gemini...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AmberHighlight,
                )
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        AnalysisStage.FindingHighlights -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Поиск эмоциональных пиков, таймкодов и транскрибация...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AmberHighlight,
                )
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        is AnalysisStage.Ready -> {
            Text(
                text = "Готово! Найдено ${stage.highlightsCount} фрагментов с субтитрами.",
                style = MaterialTheme.typography.bodyMedium,
                color = EmeraldSuccess,
            )
        }

        is AnalysisStage.Error -> {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stage.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyHighlightsCard() {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.ContentCut,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = "Хайлайты появятся здесь",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Выберите длинное видео, введите Gemini API-ключ и запустите AI-поиск. Каждый клип можно сразу обрезать в 9:16 и прожечь субтитры.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HighlightCard(
    highlight: VideoHighlight,
    onPreview: () -> Unit,
    onExport: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShare: (String) -> Unit,
    onEditCue: (SubtitleCue) -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.testTag("highlight_card_${highlight.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = highlight.title,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${formatTimeSec(highlight.startSec)} – ${formatTimeSec(highlight.endSec)} (${highlight.durationSec.toInt()} сек)",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x28FFB703),
                    border = BorderStroke(1.dp, AmberHighlight),
                ) {
                    Text(
                        text = "⚡ ${highlight.viralScore}/100",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberHighlight,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            if (highlight.hook.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Хук: «${highlight.hook}»",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (highlight.reason.isNotBlank()) {
                Text(
                    text = highlight.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (highlight.subtitles.isNotEmpty()) {
                Text(
                    text = "Субтитры (нажмите, чтобы отредактировать):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    highlight.subtitles.forEach { cue ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clickable { onEditCue(cue) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${formatTimeSec(cue.startOffsetSec)} ${cue.text}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Редактировать субтитр",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (highlight.isExporting) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Рендер 9:16 + вшивание субтитров: ${highlight.exportProgress}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ElectricCyan,
                    )
                    LinearProgressIndicator(
                        progress = { highlight.exportProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            highlight.exportError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onPreview,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("preview_clip_button_${highlight.id}"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("9:16 Превью")
                }

                Button(
                    onClick = onExport,
                    enabled = !highlight.isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_clip_button_${highlight.id}"),
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (highlight.exportedFilePath == null) "Рендер 9:16" else "Перерендерить")
                }
            }

            highlight.exportedFilePath?.let { path ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onSaveToGallery,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_gallery_button_${highlight.id}"),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (highlight.savedToGalleryUri != null) "В галерее ✓" else "В галерею")
                    }

                    Button(
                        onClick = { onShare(path) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = Color(0xFF0E1016),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_clip_button_${highlight.id}"),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("В Shorts/Reels")
                    }
                }
            }
        }
    }
}

@Composable
private fun EditSubtitleDialog(
    cue: SubtitleCue,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(cue.id) { mutableStateOf(cue.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Редактировать субтитр") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Текст на экране") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Применить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

fun shareClipFile(context: Context, filePath: String, title: String) {
    val file = File(filePath)
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Поделиться вертикальным клипом"))
}
