package com.skydive.agent.platform.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.skydive.agent.data.security.SafeLog
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Push-to-talk temporary audio recorder used ONLY when the user opts into Whisper STT.
 * Stores audio briefly inside private cacheDir/skydive_audio_tmp and deletes immediately after upload.
 */
@Singleton
class AudioTempRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    fun startRecording(): File? {
        stopAndDiscard()
        val dir = File(context.cacheDir, TEMP_DIR_NAME).apply { mkdirs() }
        val outputFile = File(dir, "ptt_${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        return try {
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(16_000)
                setMaxDuration(60_000)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            activeFile = outputFile
            _isRecording.value = true
            outputFile
        } catch (t: Throwable) {
            SafeLog.w("AudioRec", "Failed to start recording: ${t.javaClass.simpleName}")
            try {
                mediaRecorder.release()
            } catch (_: Throwable) {
            }
            outputFile.delete()
            _isRecording.value = false
            null
        }
    }

    fun stopAndGetFile(): File? {
        val file = activeFile
        val current = recorder
        recorder = null
        activeFile = null
        _isRecording.value = false
        if (current != null) {
            try {
                current.stop()
            } catch (_: Throwable) {
                file?.delete()
                return null
            } finally {
                try {
                    current.release()
                } catch (_: Throwable) {
                }
            }
        }
        return file?.takeIf { it.exists() && it.length() > 0L }
    }

    fun stopAndDiscard() {
        val file = stopAndGetFile()
        file?.delete()
    }

    fun clearCacheDirectory() {
        val dir = File(context.cacheDir, TEMP_DIR_NAME)
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    companion object {
        const val TEMP_DIR_NAME = "skydive_audio_tmp"
    }
}
