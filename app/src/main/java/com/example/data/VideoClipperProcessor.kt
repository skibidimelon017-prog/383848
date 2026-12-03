package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class VideoClipperProcessor(private val context: Context) {

    fun inspectVideo(uri: Uri, isRemoteDownloaded: Boolean = false): VideoSourceInfo {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
        } finally {
            runCatching { retriever.release() }
        }

        var displayName = "video.mp4"
        var sizeBytes = 0L
        var mimeType = context.contentResolver.getType(uri) ?: "video/mp4"

        if (uri.scheme == "file") {
            val file = File(uri.path.orEmpty())
            displayName = file.name
            sizeBytes = file.length()
            mimeType = "video/mp4"
        } else {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        return VideoSourceInfo(
            uri = uri,
            displayName = displayName,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            mimeType = mimeType,
            isRemoteDownloaded = isRemoteDownloaded,
        )
    }

    @OptIn(UnstableApi::class)
    suspend fun exportVerticalClip(
        sourceUri: Uri,
        highlight: VideoHighlight,
        captionStyle: CaptionStyle,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.Main) {
        val clipsDir = File(context.filesDir, "clips").apply { mkdirs() }
        val safeName = highlight.title
            .replace(Regex("[^a-zA-Z0-9а-яА-Я_-]"), "_")
            .take(28)
            .ifBlank { "clip" }
        val outputFile = File(clipsDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val startMs = (highlight.startSec * 1000.0).toLong().coerceAtLeast(0L)
        val endMs = (highlight.endSec * 1000.0).toLong().coerceAtLeast(startMs + 1000L)

        val mediaItem = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()

        val presentation = Presentation.createForAspectRatio(
            9f / 16f,
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
        )
        val subtitleOverlay = SubtitleCanvasOverlay(
            context = context,
            subtitles = highlight.subtitles,
            style = captionStyle,
        )
        val overlayEffect = OverlayEffect(listOf(subtitleOverlay))

        val effects = Effects(
            emptyList(),
            listOf<Effect>(presentation, overlayEffect),
        )

        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(effects)
            .build()

        suspendCancellableCoroutine { continuation ->
            val mainHandler = Handler(Looper.getMainLooper())
            var progressRunnable: Runnable? = null

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        progressRunnable?.let { mainHandler.removeCallbacks(it) }
                        onProgress(100)
                        if (continuation.isActive) {
                            continuation.resume(outputFile)
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        progressRunnable?.let { mainHandler.removeCallbacks(it) }
                        if (continuation.isActive) {
                            continuation.resumeWithException(exportException)
                        }
                    }
                })
                .build()

            transformer.start(editedMediaItem, outputFile.absolutePath)

            val holder = ProgressHolder()
            val runnable = object : Runnable {
                override fun run() {
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress.coerceIn(0, 99))
                    }
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        mainHandler.postDelayed(this, 250L)
                    }
                }
            }
            progressRunnable = runnable
            mainHandler.post(runnable)

            continuation.invokeOnCancellation {
                progressRunnable?.let { mainHandler.removeCallbacks(it) }
                mainHandler.post { transformer.cancel() }
            }
        }
    }

    suspend fun saveClipToGallery(filePath: String, title: String): Uri = withContext(Dispatchers.IO) {
        val file = File(filePath)
        require(file.exists()) { "Экспортированный файл не найден." }

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "${title.take(30)}_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ClipPulse")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Не удалось создать запись в галерее.")

        resolver.openOutputStream(itemUri)?.use { out ->
            FileInputStream(file).use { input ->
                input.copyTo(out)
            }
        } ?: throw IllegalStateException("Не удалось записать видео в галерею.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
        }

        itemUri
    }
}

@OptIn(UnstableApi::class)
private class SubtitleCanvasOverlay(
    context: Context,
    private val subtitles: List<SubtitleCue>,
    private val style: CaptionStyle,
) : CanvasOverlay(true) {

    private val customTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD

    private var frameWidth = 1080
    private var frameHeight = 1920

    private val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(customTypeface, Typeface.BOLD)
        color = Color.WHITE
        textAlign = Paint.Align.LEFT
    }

    private val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(customTypeface, Typeface.BOLD)
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        textAlign = Paint.Align.LEFT
    }

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 16, 18, 26)
        style = Paint.Style.FILL
    }

    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 229, 255)
        style = Paint.Style.STROKE
    }

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        frameWidth = videoSize.width.coerceAtLeast(360)
        frameHeight = videoSize.height.coerceAtLeast(640)
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val currentSec = presentationTimeUs / 1_000_000.0
        val activeCue = subtitles.firstOrNull { currentSec in it.startOffsetSec..it.endOffsetSec }
            ?: return

        val displayText = activeCue.text.uppercase()
        val textSizePx = (frameWidth * 0.068f).coerceIn(28f, 92f)
        fillPaint.textSize = textSizePx
        strokePaint.textSize = textSizePx
        strokePaint.strokeWidth = textSizePx * 0.16f

        val maxTextWidth = (frameWidth * 0.84f).toInt().coerceAtLeast(200)
        val spannable = SpannableString(displayText)
        val hw = activeCue.highlightWord?.uppercase()
        val accentColor = when (style) {
            CaptionStyle.BOLD_KINETIC -> Color.rgb(255, 214, 10)
            CaptionStyle.CYBER_PILL -> Color.rgb(0, 229, 255)
            CaptionStyle.MINIMAL_GLOW -> Color.rgb(255, 77, 109)
        }
        if (!hw.isNullOrBlank()) {
            val idx = displayText.indexOf(hw)
            if (idx >= 0) {
                spannable.setSpan(
                    ForegroundColorSpan(accentColor),
                    idx,
                    idx + hw.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
        }

        val fillLayout = StaticLayout.Builder
            .obtain(spannable, 0, spannable.length, fillPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.1f)
            .build()

        val layoutHeight = fillLayout.height.toFloat()
        val x = (frameWidth - maxTextWidth) / 2f
        val y = frameHeight * 0.64f - (layoutHeight / 2f)

        canvas.save()
        canvas.translate(x, y)

        when (style) {
            CaptionStyle.BOLD_KINETIC -> {
                val strokeLayout = StaticLayout.Builder
                    .obtain(displayText, 0, displayText.length, strokePaint, maxTextWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.1f)
                    .build()
                strokeLayout.draw(canvas)
                fillLayout.draw(canvas)
            }

            CaptionStyle.CYBER_PILL -> {
                val padX = textSizePx * 0.45f
                val padY = textSizePx * 0.28f
                var minLeft = maxTextWidth.toFloat()
                var maxRight = 0f
                for (line in 0 until fillLayout.lineCount) {
                    minLeft = minOf(minLeft, fillLayout.getLineLeft(line))
                    maxRight = maxOf(maxRight, fillLayout.getLineRight(line))
                }
                val rect = RectF(
                    (minLeft - padX).coerceAtLeast(-padX),
                    -padY,
                    (maxRight + padX).coerceAtMost(maxTextWidth + padX),
                    layoutHeight + padY,
                )
                val radius = textSizePx * 0.35f
                pillBorderPaint.strokeWidth = (textSizePx * 0.06f).coerceAtLeast(2f)
                canvas.drawRoundRect(rect, radius, radius, pillPaint)
                canvas.drawRoundRect(rect, radius, radius, pillBorderPaint)
                fillLayout.draw(canvas)
            }

            CaptionStyle.MINIMAL_GLOW -> {
                fillPaint.setShadowLayer(textSizePx * 0.25f, 0f, textSizePx * 0.08f, Color.BLACK)
                fillLayout.draw(canvas)
                fillPaint.clearShadowLayer()
            }
        }

        canvas.restore()
    }
}
