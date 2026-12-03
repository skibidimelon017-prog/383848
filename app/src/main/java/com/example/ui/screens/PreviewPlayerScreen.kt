package com.example.ui.screens

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.CaptionStyle
import com.example.data.SubtitleCue
import com.example.data.VideoHighlight
import com.example.data.formatTimeSec
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SpaceGroteskFamily
import kotlinx.coroutines.delay
import java.io.File

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun PreviewPlayerScreen(
    sourceUri: Uri?,
    highlight: VideoHighlight?,
    captionStyle: CaptionStyle,
    onBack: () -> Unit,
    onExport: () -> Unit,
) {
    val context = LocalContext.current

    if (sourceUri == null || highlight == null) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = { Text("Предпросмотр") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        }
                    },
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Клип не найден")
            }
        }
        return
    }

    val exportedExists = highlight.exportedFilePath?.let { File(it).exists() } == true
    val playbackUri = if (exportedExists) Uri.fromFile(File(highlight.exportedFilePath!!)) else sourceUri

    val exoPlayer = remember(playbackUri, highlight.id, exportedExists) {
        ExoPlayer.Builder(context).build().apply {
            val itemBuilder = MediaItem.Builder().setUri(playbackUri)
            if (!exportedExists) {
                itemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs((highlight.startSec * 1000.0).toLong().coerceAtLeast(0L))
                        .setEndPositionMs((highlight.endSec * 1000.0).toLong())
                        .build()
                )
            }
            setMediaItem(itemBuilder.build())
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var positionSec by remember { mutableDoubleStateOf(0.0) }

    LaunchedEffect(exoPlayer) {
        while (true) {
            isPlaying = exoPlayer.isPlaying
            positionSec = (exoPlayer.currentPosition / 1000.0).coerceAtLeast(0.0)
            delay(80L)
        }
    }

    val activeCue = remember(positionSec, highlight.subtitles) {
        highlight.subtitles.firstOrNull { positionSec in it.startOffsetSec..it.endOffsetSec }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                title = {
                    Column {
                        Text(
                            text = highlight.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                        Text(
                            text = if (exportedExists) "Готовый 9:16 MP4 с вшитыми субтитрами" else "Живой предпросмотр 9:16",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("preview_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black)
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(24.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player != exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                if (!exportedExists && activeCue != null) {
                    LiveSubtitleOverlay(
                        cue = activeCue,
                        style = captionStyle,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 18.dp)
                            .padding(top = 90.dp),
                    )
                }

                IconButton(
                    onClick = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .background(Color(0x88000000), RoundedCornerShape(50))
                        .testTag("preview_play_pause_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                        tint = Color.White,
                    )
                }
            }

            Text(
                text = "${formatTimeSec(positionSec)} / ${formatTimeSec(highlight.durationSec)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (highlight.isExporting) {
                LinearProgressIndicator(
                    progress = { highlight.exportProgress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onExport,
                    enabled = !highlight.isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("preview_export_button"),
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (exportedExists) "Перерендерить 9:16" else "Экспорт 9:16 MP4")
                }

                if (exportedExists) {
                    Button(
                        onClick = { shareClipFile(context, highlight.exportedFilePath!!, highlight.title) },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("preview_share_button"),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Поделиться")
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun LiveSubtitleOverlay(
    cue: SubtitleCue,
    style: CaptionStyle,
    modifier: Modifier = Modifier,
) {
    val upperText = cue.text.uppercase()
    val accent = when (style) {
        CaptionStyle.BOLD_KINETIC -> AmberHighlight
        CaptionStyle.CYBER_PILL -> ElectricCyan
        CaptionStyle.MINIMAL_GLOW -> CoralPulse
    }

    val annotated = buildAnnotatedString {
        val hw = cue.highlightWord?.uppercase()
        if (!hw.isNullOrBlank()) {
            val idx = upperText.indexOf(hw)
            if (idx >= 0) {
                append(upperText.substring(0, idx))
                withStyle(SpanStyle(color = accent)) {
                    append(upperText.substring(idx, idx + hw.length))
                }
                append(upperText.substring(idx + hw.length))
            } else {
                append(upperText)
            }
        } else {
            append(upperText)
        }
    }

    when (style) {
        CaptionStyle.BOLD_KINETIC -> {
            Text(
                text = annotated,
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMedium.copy(
                    shadow = Shadow(color = Color.Black, blurRadius = 10f)
                ),
                modifier = modifier,
            )
        }

        CaptionStyle.CYBER_PILL -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xD910121A),
                border = BorderStroke(1.5.dp, ElectricCyan),
                modifier = modifier,
            ) {
                Text(
                    text = annotated,
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        CaptionStyle.MINIMAL_GLOW -> {
            Text(
                text = annotated,
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge.copy(
                    shadow = Shadow(color = Color.Black, blurRadius = 12f)
                ),
                modifier = modifier,
            )
        }
    }
}
