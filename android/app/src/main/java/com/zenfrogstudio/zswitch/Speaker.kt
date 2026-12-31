package com.zenfrogstudio.zswitch

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull

/** Says short things aloud with whichever voice the phone has. A phone without one still works: the cues and the screen remain. */
class Speaker(private val context: Context, private val line: Line) {
    private var engine: TextToSpeech? = null
    private var start = CompletableDeferred<Boolean>()
    private var count = 0
    /** What is being said now, and who waits for its end. */
    @Volatile private var saying: Pair<String, CompletableDeferred<Boolean>>? = null

    private val _canSpeak = MutableStateFlow<Boolean?>(null)
    /** Null while that isn't known yet. */
    val canSpeak: StateFlow<Boolean?> = _canSpeak

    fun warm() {
        if (engine != null) return
        val started = CompletableDeferred<Boolean>()
        start = started
        engine = TextToSpeech(context) { status -> started.complete(status == TextToSpeech.SUCCESS); _canSpeak.value = status == TextToSpeech.SUCCESS }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) = end(id, true)
                @Deprecated("Android still calls it") override fun onError(id: String?) = end(id, false)
                override fun onStop(id: String?, wasInterrupted: Boolean) = end(id, false)
            })
        }
    }

    /** Only the end of what is being said now counts, not that of something it cut short. */
    private fun end(id: String?, isSaid: Boolean) { saying?.takeIf { it.first == id }?.second?.complete(isSaid) }

    private fun drop() { engine?.shutdown(); engine = null }

    /** Looks again whether there is a voice, after the user may have installed or chosen one. */
    fun lookAgain() { if (_canSpeak.value != true) { drop(); warm() } }

    /** Comes back when it has been said. */
    suspend fun say(text: String): Boolean {
        Log.i("ZSwitch", "Says: $text")
        // The voice is another app, which can stop at any time. A second try gets a new one.
        return speak(text) ?: run { drop(); speak(text) } ?: false
    }

    /** Null when there is no voice to say it. */
    private suspend fun speak(text: String): Boolean? {
        warm()
        if (withTimeoutOrNull(2_000) { start.await() } != true) return null
        val voice = engine ?: return null
        val mine = "zswitch-${++count}" to CompletableDeferred<Boolean>()
        saying = mine
        voice.setAudioAttributes(if (line.isCall) Line.CALL else Line.ASSISTANT)
        if (voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, mine.first) != TextToSpeech.SUCCESS) return null
        try { return withTimeoutOrNull(8_000) { mine.second.await() } ?: false } finally {
            // Called off: be quiet at once, unless something else is being said already.
            if (saying === mine) { if (!mine.second.isCompleted) voice.stop(); saying = null }
        }
    }
}
