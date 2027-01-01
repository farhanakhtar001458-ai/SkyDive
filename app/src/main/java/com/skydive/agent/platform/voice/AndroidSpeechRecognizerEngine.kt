package com.skydive.agent.platform.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.domain.model.VoiceLanguage
import com.skydive.agent.domain.model.VoiceState
import com.skydive.agent.domain.service.SpeechRecognizerEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps Android's SpeechRecognizer strictly on the main looper.
 * Audio is processed ONLY during an explicit user-triggered listening session.
 */
@Singleton
class AndroidSpeechRecognizerEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : SpeechRecognizerEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    override val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    override fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    override fun startListening(language: VoiceLanguage) {
        mainHandler.post {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                _state.value = VoiceState.Error("Microphone permission is required for voice commands.")
                return@post
            }

            if (!isAvailable()) {
                _state.value = VoiceState.Unavailable
                return@post
            }

            destroyInternal()

            val instance = try {
                SpeechRecognizer.createSpeechRecognizer(context)
            } catch (t: Throwable) {
                SafeLog.w("Speech", "Unable to create SpeechRecognizer: ${t.javaClass.simpleName}")
                _state.value = VoiceState.Unavailable
                return@post
            }

            recognizer = instance
            instance.setRecognitionListener(listener)

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.tag)
                if (language == VoiceLanguage.HINGLISH || language == VoiceLanguage.AUTO) {
                    putExtra(
                        RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES,
                        arrayListOf("en-IN", "hi-IN", "en-US")
                    )
                }
            }

            try {
                _rmsLevel.value = 0f
                _state.value = VoiceState.Listening
                instance.startListening(intent)
            } catch (t: Throwable) {
                SafeLog.w("Speech", "startListening failed: ${t.javaClass.simpleName}")
                _state.value = VoiceState.Error("Could not start speech recognition on this device.")
                destroyInternal()
            }
        }
    }

    override fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (_: Throwable) {
                // Ignore race if recognizer already stopped
            }
            _rmsLevel.value = 0f
        }
    }

    override fun cancel() {
        mainHandler.post {
            destroyInternal()
            _rmsLevel.value = 0f
            _state.value = VoiceState.Idle
        }
    }

    override fun resetState() {
        if (_state.value !is VoiceState.Listening) {
            _state.value = VoiceState.Idle
            _rmsLevel.value = 0f
        }
    }

    private fun destroyInternal() {
        recognizer?.let { rec ->
            try {
                rec.cancel()
                rec.destroy()
            } catch (_: Throwable) {
                // Safe cleanup
            }
        }
        recognizer = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _state.value = VoiceState.Listening
        }

        override fun onBeginningOfSpeech() {
            _state.value = VoiceState.Listening
        }

        override fun onRmsChanged(rmsdB: Float) {
            // Typical Android RMS ranges from ~ -2 dB (quiet) to 10+ dB (loud speech)
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _rmsLevel.value = normalized
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _rmsLevel.value = 0f
        }

        override fun onError(error: Int) {
            _rmsLevel.value = 0f
            val (message, recoverable) = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone availability." to true
                SpeechRecognizer.ERROR_CLIENT -> "Speech recognition session stopped." to true
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is missing." to false
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition." to true
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Try speaking clearly." to true
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Please try again." to true
                SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error." to true
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the mic to try again." to true
                else -> "Speech recognition unavailable (code $error)." to true
            }
            _state.value = VoiceState.Error(message, recoverable)
            destroyInternal()
        }

        override fun onResults(results: Bundle?) {
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
            _state.value = if (transcript.isNotEmpty()) {
                VoiceState.Final(transcript)
            } else {
                VoiceState.Error("No words recognized. Please try again.")
            }
            destroyInternal()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                _state.value = VoiceState.Partial(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
