package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class GeminiVideoService(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    suspend fun verifyApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Введите Gemini API-ключ."))
        }
        try {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=5")
                .header("x-goog-api-key", cleanKey)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success("Ключ подтверждён и готов к работе.")
                } else {
                    val errBody = response.body?.string().orEmpty()
                    val msg = parseApiError(errBody, response.code)
                    Result.failure(IllegalStateException(msg))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Ошибка сети: ${e.localizedMessage ?: "неизвестно"}"))
        }
    }

    suspend fun downloadDirectVideoUrl(
        url: String,
        onProgress: (Int?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "Ссылка должна начинаться с http:// или https://"
        }

        val lower = trimmed.lowercase()
        if (lower.contains("youtube.com") || lower.contains("youtu.be") ||
            lower.contains("tiktok.com") || lower.contains("instagram.com") ||
            lower.contains("vk.com/video")
        ) {
            throw IllegalArgumentException(
                "Ссылки на страницы YouTube/TikTok/Instagram не отдают прямой видеопоток на Android без серверного yt-dlp. " +
                    "Вставьте прямую ссылку на .mp4 файл или выберите видео из галереи телефона."
            )
        }

        val request = Request.Builder().url(trimmed).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Не удалось скачать видео (HTTP ${response.code}).")
            }
            val body = response.body ?: throw IllegalStateException("Пустой ответ от сервера.")
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            if (contentType.contains("text/html")) {
                throw IllegalArgumentException(
                    "По этой ссылке открывается HTML-страница, а не видеофайл (.mp4). Выберите файл из галереи или укажите прямую ссылку на .mp4."
                )
            }

            val totalBytes = body.contentLength()
            val outFile = File(context.cacheDir, "remote_${System.currentTimeMillis()}.mp4")
            body.byteStream().use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                            onProgress(pct)
                        } else {
                            onProgress(null)
                        }
                    }
                }
            }
            outFile
        }
    }

    suspend fun analyzeVideoForHighlights(
        apiKey: String,
        modelName: String,
        videoInfo: VideoSourceInfo,
        clipCount: Int,
        language: SubtitleLanguage,
        onStageChange: (AnalysisStage) -> Unit,
    ): List<VideoHighlight> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) {
            "Сначала введите и сохраните свой Gemini API-ключ."
        }

        onStageChange(AnalysisStage.UploadingVideo(0))
        val uploadedFile = uploadVideoResumable(
            apiKey = cleanKey,
            uri = videoInfo.uri,
            mimeType = videoInfo.mimeType.ifBlank { "video/mp4" },
            displayName = videoInfo.displayName,
            totalBytes = videoInfo.sizeBytes,
            onProgress = { pct -> onStageChange(AnalysisStage.UploadingVideo(pct)) },
        )

        onStageChange(AnalysisStage.ProcessingOnGemini)
        val activeFile = waitForFileActive(cleanKey, uploadedFile.name)

        onStageChange(AnalysisStage.FindingHighlights)
        val durationSec = (videoInfo.durationMs / 1000.0).coerceAtLeast(5.0)
        val highlights = requestHighlightsFromGemini(
            apiKey = cleanKey,
            modelName = modelName,
            fileUri = activeFile.uri,
            mimeType = activeFile.mimeType,
            durationSec = durationSec,
            clipCount = clipCount,
            language = language,
        )

        highlights
    }

    private data class UploadedGeminiFile(
        val name: String,
        val uri: String,
        val mimeType: String,
        val state: String,
    )

    private fun uploadVideoResumable(
        apiKey: String,
        uri: Uri,
        mimeType: String,
        displayName: String,
        totalBytes: Long,
        onProgress: (Int?) -> Unit,
    ): UploadedGeminiFile {
        val resolvedSize = if (totalBytes > 0L) {
            totalBytes
        } else {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }
        require(resolvedSize > 0L) { "Не удалось определить размер видеофайла." }

        val metadataJson = JSONObject().apply {
            put("file", JSONObject().apply {
                put("display_name", displayName)
            })
        }.toString()

        val startReq = Request.Builder()
            .url("https://generativelanguage.googleapis.com/upload/v1beta/files")
            .header("x-goog-api-key", apiKey)
            .header("X-Goog-Upload-Protocol", "resumable")
            .header("X-Goog-Upload-Command", "start")
            .header("X-Goog-Upload-Header-Content-Length", resolvedSize.toString())
            .header("X-Goog-Upload-Header-Content-Type", mimeType)
            .post(metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val uploadUrl = client.newCall(startReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseApiError(resp.body?.string().orEmpty(), resp.code))
            }
            resp.header("X-Goog-Upload-URL")
                ?: throw IllegalStateException("Gemini API не вернул URL для загрузки файла.")
        }

        val streamingBody = object : RequestBody() {
            override fun contentType() = mimeType.toMediaType()
            override fun contentLength() = resolvedSize
            override fun writeTo(sink: BufferedSink) {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть выбранный видеофайл.")
                inputStream.use { stream ->
                    val src = stream.source()
                    var uploaded = 0L
                    val buffer = okio.Buffer()
                    while (true) {
                        val read = src.read(buffer, 64 * 1024L)
                        if (read == -1L) break
                        sink.write(buffer, read)
                        uploaded += read
                        val pct = ((uploaded * 100) / resolvedSize).toInt().coerceIn(0, 100)
                        onProgress(pct)
                    }
                }
            }
        }

        val uploadReq = Request.Builder()
            .url(uploadUrl)
            .header("X-Goog-Upload-Offset", "0")
            .header("X-Goog-Upload-Command", "upload, finalize")
            .post(streamingBody)
            .build()

        client.newCall(uploadReq).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseApiError(bodyStr, resp.code))
            }
            val fileObj = JSONObject(bodyStr).getJSONObject("file")
            return UploadedGeminiFile(
                name = fileObj.getString("name"),
                uri = fileObj.getString("uri"),
                mimeType = fileObj.optString("mimeType", mimeType),
                state = fileObj.optString("state", "PROCESSING"),
            )
        }
    }

    private suspend fun waitForFileActive(apiKey: String, fileName: String): UploadedGeminiFile {
        repeat(45) {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/$fileName")
                .header("x-goog-api-key", apiKey)
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseApiError(bodyStr, resp.code))
                }
                val fileObj = JSONObject(bodyStr)
                val state = fileObj.optString("state", "PROCESSING")
                if (state == "ACTIVE") {
                    return UploadedGeminiFile(
                        name = fileObj.getString("name"),
                        uri = fileObj.getString("uri"),
                        mimeType = fileObj.optString("mimeType", "video/mp4"),
                        state = state,
                    )
                }
                if (state == "FAILED") {
                    throw IllegalStateException("Gemini не смог декодировать это видео.")
                }
            }
            delay(2000L)
        }
        throw IllegalStateException("Превышено время ожидания обработки видео на сервере Gemini.")
    }

    private fun requestHighlightsFromGemini(
        apiKey: String,
        modelName: String,
        fileUri: String,
        mimeType: String,
        durationSec: Double,
        clipCount: Int,
        language: SubtitleLanguage,
    ): List<VideoHighlight> {
        val langInstruction = when (language) {
            SubtitleLanguage.AUTO -> "Use the original spoken language of the video."
            SubtitleLanguage.RU -> "Write titles, reasons, and subtitles in natural Russian."
            SubtitleLanguage.EN -> "Write titles, reasons, and subtitles in natural English."
        }

        val promptText = """
            You are an expert viral Shorts, Reels, and TikTok editor.
            Analyze both the video frames and audio track of this ${durationSec.toInt()}-second video.
            Find the top $clipCount most engaging, emotional, surprising, or high-retention highlight segments suitable for vertical 9:16 short videos.
            Rules:
            1. Each clip must have startSec >= 0 and endSec <= $durationSec.
            2. Prefer 15 to 50 second clips when the video is long enough (if the video is shorter, pick the strongest moments within its real length).
            3. For each clip, transcribe the spoken words or key narration into short, punchy subtitle cues (2 to 5 words per cue) with startOffsetSec and endOffsetSec RELATIVE TO THE CLIP START (starting at 0.0 up to endSec - startSec).
            4. For each subtitle cue, provide highlightWord: one impactful word from that cue to highlight in neon color (or null if none).
            5. $langInstruction
        """.trimIndent()

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("highlights", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("title", JSONObject().put("type", "STRING"))
                            put("hook", JSONObject().put("type", "STRING"))
                            put("reason", JSONObject().put("type", "STRING"))
                            put("viralScore", JSONObject().put("type", "INTEGER"))
                            put("startSec", JSONObject().put("type", "NUMBER"))
                            put("endSec", JSONObject().put("type", "NUMBER"))
                            put("subtitles", JSONObject().apply {
                                put("type", "ARRAY")
                                put("items", JSONObject().apply {
                                    put("type", "OBJECT")
                                    put("properties", JSONObject().apply {
                                        put("startOffsetSec", JSONObject().put("type", "NUMBER"))
                                        put("endOffsetSec", JSONObject().put("type", "NUMBER"))
                                        put("text", JSONObject().put("type", "STRING"))
                                        put("highlightWord", JSONObject().put("type", "STRING").put("nullable", true))
                                    })
                                    put("required", JSONArray(listOf("startOffsetSec", "endOffsetSec", "text")))
                                })
                            })
                        })
                        put("required", JSONArray(listOf("title", "hook", "reason", "viralScore", "startSec", "endSec", "subtitles")))
                    })
                })
            })
            put("required", JSONArray(listOf("highlights")))
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("file_data", JSONObject().apply {
                                put("mime_type", mimeType)
                                put("file_uri", fileUri)
                            })
                        })
                        put(JSONObject().apply {
                            put("text", promptText)
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schema)
                put("temperature", 0.3)
            })
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseApiError(bodyStr, resp.code))
            }
            val root = JSONObject(bodyStr)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini вернул пустой список кандидатов.")
            val firstContent = candidates.getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")

            return parseHighlightsJson(firstContent, durationSec)
        }
    }

    private fun parseHighlightsJson(jsonText: String, maxDurationSec: Double): List<VideoHighlight> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("highlights") ?: return emptyList()
        val result = mutableListOf<VideoHighlight>()

        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val start = item.optDouble("startSec", 0.0).coerceIn(0.0, (maxDurationSec - 2.0).coerceAtLeast(0.0))
            val end = item.optDouble("endSec", maxDurationSec).coerceIn(start + 2.0, maxDurationSec)
            val clipDuration = end - start

            val subsArr = item.optJSONArray("subtitles") ?: JSONArray()
            val cues = mutableListOf<SubtitleCue>()
            for (j in 0 until subsArr.length()) {
                val cueObj = subsArr.getJSONObject(j)
                val cueStart = cueObj.optDouble("startOffsetSec", 0.0).coerceIn(0.0, clipDuration)
                val cueEnd = cueObj.optDouble("endOffsetSec", cueStart + 1.5).coerceIn(cueStart + 0.3, clipDuration)
                val text = cueObj.optString("text", "").trim()
                if (text.isNotEmpty()) {
                    val hw = cueObj.optString("highlightWord", "").trim().takeIf { it.isNotEmpty() && it != "null" }
                    cues.add(
                        SubtitleCue(
                            id = UUID.randomUUID().toString(),
                            startOffsetSec = cueStart,
                            endOffsetSec = cueEnd,
                            text = text,
                            highlightWord = hw,
                        )
                    )
                }
            }

            result.add(
                VideoHighlight(
                    id = UUID.randomUUID().toString(),
                    title = item.optString("title", "Хайлайт #${i + 1}"),
                    hook = item.optString("hook", ""),
                    reason = item.optString("reason", ""),
                    viralScore = item.optInt("viralScore", 85).coerceIn(1, 100),
                    startSec = start,
                    endSec = end,
                    subtitles = cues.sortedBy { it.startOffsetSec },
                )
            )
        }
        return result.sortedByDescending { it.viralScore }
    }

    private fun parseApiError(body: String, code: Int): String {
        return try {
            val json = JSONObject(body)
            val msg = json.optJSONObject("error")?.optString("message")
            if (!msg.isNullOrBlank()) "Gemini API ($code): $msg" else "Ошибка Gemini API (HTTP $code)"
        } catch (_: Exception) {
            "Ошибка Gemini API (HTTP $code)"
        }
    }
}
