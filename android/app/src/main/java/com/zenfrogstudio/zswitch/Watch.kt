package com.zenfrogstudio.zswitch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Notices a press on the headset while somebody is talking to Claude. To Android that is a call, and during a call it doesn't pass a long press on.
 * What a headset can still do is hang up. That closes the line to it while Claude goes on listening, and that is what this looks for.
 */
class Watch(private val app: App) {
    private val audio = app.getSystemService(AudioManager::class.java)
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
    private var hands: Hands? = null
    private var isMicrophoneInUse = false
    private var isClaudeListening = false
    private var isOurs = false
    private var pending: Job? = null
    private var ignoreUntil = 0L

    private val _log = MutableStateFlow<List<String>>(emptyList())
    /** What reached the phone from the headset, newest first. Kept only while the app runs, and never what was said. */
    val log: StateFlow<List<String>> = _log

    fun note(what: String) {
        Log.i("ZSwitch", "Headset: $what")
        _log.value = (listOf("${LocalTime.now().format(clock)}  $what") + _log.value).take(20)
    }
    fun clear() { _log.value = emptyList() }

    /** Our own line opens and closes too. That is no press. */
    fun ignoreForNow() { pending?.cancel(); ignoreUntil = SystemClock.elapsedRealtime() + 2_500 }

    private val recordings = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            val now = configs.isNotEmpty()
            if (now == isMicrophoneInUse) return
            isMicrophoneInUse = now
            if (now) isOurs = app.ears.isListening
            // Android doesn't say which app it is. Claude is the one if it is in front at the start; later the screen may go dark.
            isClaudeListening = now && !isOurs && hands?.isClaudeInFront() == true
            if (!isOurs) note(if (!now) "Nothing uses the microphone any more" else if (isClaudeListening) "Claude started listening" else "Another app started listening")
        }
    }
    private val lines = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (isInitialStickyBroadcast) return
            when (intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, AudioManager.SCO_AUDIO_STATE_ERROR)) {
                AudioManager.SCO_AUDIO_STATE_CONNECTED -> note("The line to the headset opened")
                AudioManager.SCO_AUDIO_STATE_DISCONNECTED -> lineClosed()
            }
        }
    }

    private fun lineClosed() {
        val wasListening = isClaudeListening
        note(if (wasListening) "The line to the headset closed while Claude was listening" else "The line to the headset closed")
        // With a single project there is nowhere else to go, and starting over would only cut the talk off.
        if (!wasListening || app.store.named.size < 2 || app.line.isOurs || SystemClock.elapsedRealtime() < ignoreUntil) return
        pending?.cancel()
        pending = app.scope.launch {
            // At the end of a talk the line closes too, but then Claude stops listening as well. And a headset in its case can't have been pressed.
            delay(500)
            if (!isClaudeListening || !app.line.hasHeadset() || audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_RINGTONE) return@launch
            note("That was a press: asking for a project")
            hands?.startActivity(Intent(app, ListenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun start(from: Hands) {
        stop()
        hands = from
        isMicrophoneInUse = audio.activeRecordingConfigurations.isNotEmpty()
        audio.registerAudioRecordingCallback(recordings, Handler(Looper.getMainLooper()))
        ContextCompat.registerReceiver(app, lines, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun stop() {
        if (hands == null) return
        hands = null
        pending?.cancel()
        audio.unregisterAudioRecordingCallback(recordings)
        app.unregisterReceiver(lines)
    }
}
