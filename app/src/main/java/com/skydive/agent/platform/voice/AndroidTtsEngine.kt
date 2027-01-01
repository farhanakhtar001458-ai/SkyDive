package com.skydive.agent.platform.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.domain.model.VoiceLanguage
import com.skydive.agent.domain.service.TextToSpeechEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class AndroidTtsEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : TextToSpeechEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingUtterance: Triple<String, VoiceLanguage, Float>? = null
    private var pendingDone: (() -> Unit)? = null
    private var activeDoneCallback: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    override fun speak(
        text: String,
        language: VoiceLanguage,
        speechRate: Float,
        onDone: (() -> Unit)?
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onDone?.invoke()
            return
        }
        mainHandler.post {
            if (tts == null) {
                pendingUtterance = Triple(clean, language, speechRate)
                pendingDone = onDone
                initTts()
                return@post
            }
            if (!isInitialized) {
                pendingUtterance = Triple(clean, language, speechRate)
                pendingDone = onDone
                return@post
            }
            speakInternal(clean, language, speechRate, onDone)
        }
    }

    override fun stop() {
        mainHandler.post {
            pendingUtterance = null
            pendingDone = null
            activeDoneCallback = null
            try {
                tts?.stop()
            } catch (_: Throwable) {
                // Safe stop
            }
            _isSpeaking.value = false
        }
    }

    override fun shutdown() {
        mainHandler.post {
            stop()
            try {
                tts?.shutdown()
            } catch (_: Throwable) {
                // Safe shutdown
            }
            tts = null
            isInitialized = false
        }
    }

    private fun initTts() {
        tts = TextToSpeech(context) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    tts?.setOnUtteranceProgressListener(progressListener)
                    val pending = pendingUtterance
                    val done = pendingDone
                    pendingUtterance = null
                    pendingDone = null
                    if (pending != null) {
                        speakInternal(pending.first, pending.second, pending.third, done)
                    }
                } else {
                    SafeLog.w("TTS", "TextToSpeech init failed with status=$status")
                    isInitialized = false
                    pendingDone?.invoke()
                    pendingUtterance = null
                    pendingDone = null
                }
            }
        }
    }

    private fun speakInternal(
        text: String,
        language: VoiceLanguage,
        speechRate: Float,
        onDone: (() -> Unit)?
    ) {
        val engine = tts ?: return
        val locale = selectLocale(text, language)
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.ENGLISH)
        }
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.8f))
        activeDoneCallback = onDone
        val utteranceId = UUID.randomUUID().toString()
        _isSpeaking.value = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun selectLocale(text: String, language: VoiceLanguage): Locale {
        // Automatically switch to hi-IN if Devanagari characters are present
        val hasDevanagari = text.any { ch -> ch in '\u0900'..'\u097F' }
        if (hasDevanagari || language == VoiceLanguage.HINDI) {
            return Locale.forLanguageTag("hi-IN")
        }
        return when (language) {
            VoiceLanguage.ENGLISH_US -> Locale.US
            VoiceLanguage.HINGLISH, VoiceLanguage.AUTO -> Locale.forLanguageTag("en-IN")
            VoiceLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            _isSpeaking.value = true
        }

        override fun onDone(utteranceId: String?) {
            mainHandler.post {
                _isSpeaking.value = false
                val cb = activeDoneCallback
                activeDoneCallback = null
                cb?.invoke()
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            mainHandler.post {
                _isSpeaking.value = false
                val cb = activeDoneCallback
                activeDoneCallback = null
                cb?.invoke()
            }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            mainHandler.post {
                _isSpeaking.value = false
                val cb = activeDoneCallback
                activeDoneCallback = null
                cb?.invoke()
            }
        }
    }
}
