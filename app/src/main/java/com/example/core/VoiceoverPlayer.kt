package com.example.core

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceoverState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeSceneIndex: Int? = null,
    val error: String? = null,
)

class VoiceoverPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var pendingQueue: List<Pair<Int, String>> = emptyList()
    private var queueCursor: Int = 0
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f

    private val _state = MutableStateFlow(VoiceoverState())
    val state: StateFlow<VoiceoverState> = _state.asStateFlow()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val localeResult = engine.setLanguage(Locale.US)
                if (localeResult == TextToSpeech.LANG_MISSING_DATA || localeResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault())
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("scene_")?.toIntOrNull()
                        _state.value = _state.value.copy(isSpeaking = true, activeSceneIndex = idx, error = null)
                    }

                    override fun onDone(utteranceId: String?) {
                        playNextInQueue()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(
                            isSpeaking = false,
                            activeSceneIndex = null,
                            error = "Voiceover playback failed.",
                        )
                    }
                })
                _state.value = _state.value.copy(isReady = true, error = null)
            } else {
                _state.value = _state.value.copy(
                    isReady = false,
                    error = "Text-to-Speech engine unavailable on this device.",
                )
            }
        }
    }

    fun updateVoiceParams(rate: Float, pitch: Float) {
        speechRate = rate.coerceIn(0.5f, 2.0f)
        speechPitch = pitch.coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
    }

    fun speakScene(sceneIndex: Int, text: String) {
        if (text.isBlank()) return
        pendingQueue = listOf(sceneIndex to text)
        queueCursor = 0
        playNextInQueue()
    }

    fun speakAll(scenes: List<Pair<Int, String>>) {
        val valid = scenes.filter { it.second.isNotBlank() }
        if (valid.isEmpty()) return
        pendingQueue = valid
        queueCursor = 0
        playNextInQueue()
    }

    fun speakPreview(text: String) {
        speakScene(-1, text)
    }

    private fun playNextInQueue() {
        val engine = tts ?: return
        if (queueCursor >= pendingQueue.size) {
            _state.value = _state.value.copy(isSpeaking = false, activeSceneIndex = null)
            return
        }
        val (idx, narration) = pendingQueue[queueCursor]
        queueCursor += 1
        engine.setSpeechRate(speechRate)
        engine.setPitch(speechPitch)
        engine.speak(narration, TextToSpeech.QUEUE_FLUSH, null, "scene_$idx")
        _state.value = _state.value.copy(isSpeaking = true, activeSceneIndex = idx, error = null)
    }

    fun stop() {
        pendingQueue = emptyList()
        queueCursor = 0
        tts?.stop()
        _state.value = _state.value.copy(isSpeaking = false, activeSceneIndex = null)
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
