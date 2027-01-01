package com.skydive.agent.data.remote

import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.domain.model.VoiceLanguage
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

@Serializable
private data class WhisperResponse(
    val text: String = ""
)

/**
 * Optional Whisper-compatible REST transcription client.
 * Guarantees the temporary audio file is deleted immediately after the request completes.
 */
@Singleton
class WhisperTranscriptionClient @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun transcribeAndDelete(
        audioFile: File,
        baseUrl: String,
        apiKey: String,
        language: VoiceLanguage,
        model: String = "whisper-1"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val normalizedBase = baseUrl.trim().trimEnd('/')
            if (!normalizedBase.startsWith("https://")) {
                return@withContext Result.failure(
                    IllegalArgumentException("Whisper endpoint must use HTTPS.")
                )
            }
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Whisper API key is not configured.")
                )
            }
            val endpoint = "$normalizedBase/audio/transcriptions"
            val langHint = when (language) {
                VoiceLanguage.HINDI -> "hi"
                VoiceLanguage.ENGLISH_US, VoiceLanguage.HINGLISH -> "en"
                VoiceLanguage.AUTO -> null
            }

            val bodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", model)
                .addFormDataPart(
                    "file",
                    audioFile.name,
                    audioFile.asRequestBody("audio/mp4".toMediaType())
                )
            if (langHint != null) {
                bodyBuilder.addFormDataPart("language", langHint)
            }

            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .post(bodyBuilder.build())
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401, 403 -> "Invalid Whisper API key (HTTP ${response.code})."
                        429 -> "Whisper API quota or rate limit exceeded."
                        else -> "Whisper transcription failed (HTTP ${response.code})."
                    }
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val parsed = json.decodeFromString<WhisperResponse>(raw)
                Result.success(parsed.text.trim())
            }
        } catch (t: Throwable) {
            SafeLog.w("Whisper", "Transcription failed: ${t.javaClass.simpleName}")
            Result.failure(t)
        } finally {
            // Raw audio must stay strictly temporary and never persist.
            if (audioFile.exists()) {
                audioFile.delete()
            }
        }
    }
}
