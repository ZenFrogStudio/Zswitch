package com.zenfrogstudio.zswitch

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The line to the headset. A phone in a pocket hears nothing, so sound has to go through the headset both ways,
 * and Android only turns a headset's microphone on for something that behaves like a call.
 * There is one for the whole app: Android keeps what is set here for the app, not for whoever set it.
 */
class Line(context: Context, private val onClose: () -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var hasAsked = false
    /** Whether it is we who have the line, from asking for it until letting go. */
    val isOurs get() = hasAsked
    // Claude stops talking while we listen, and may go on when we are done.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE).setAudioAttributes(ASSISTANT).build()

    /** Whether sound goes through a headset as in a call. Without one it is played like anything else, not through the phone's quiet earpiece. */
    val isCall get() = hasAsked && audio.communicationDevice?.type in HEADSETS

    fun hasHeadset() = audio.availableCommunicationDevices.any { it.type in HEADSETS }

    suspend fun open() {
        if (!hasAsked) audio.requestAudioFocus(focus)
        hasAsked = true
        if (isCall) return
        val headset = audio.availableCommunicationDevices.firstOrNull { it.type in HEADSETS } ?: return
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        if (audio.setCommunicationDevice(headset)) withTimeoutOrNull(2_500) { while (!isCall) delay(50) }
        if (!isCall) { audio.clearCommunicationDevice(); audio.mode = AudioManager.MODE_NORMAL }
    }

    /** The microphone that belongs to the headset, once the line stands. Null: the phone's own. */
    fun microphone(): AudioDeviceInfo? = if (!isCall) null else audio.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type in HEADSETS }

    /** Has to be closed before Claude starts voice, which opens a line of its own. */
    fun close() {
        if (!hasAsked) return
        onClose()
        hasAsked = false
        audio.clearCommunicationDevice()
        audio.mode = AudioManager.MODE_NORMAL
        audio.abandonAudioFocusRequest(focus)
    }

    /** Whether any app is using the microphone. While we aren't, that is Claude's voice mode. */
    fun isMicrophoneInUse() = audio.activeRecordingConfigurations.isNotEmpty()

    /** "Go ahead", and "that didn't work". */
    suspend fun cue(isGood: Boolean) {
        val tone = runCatching { ToneGenerator(if (isCall) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC, 80) }.getOrNull() ?: return
        try {
            tone.startTone(if (isGood) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK, 200)
            delay(260)
        } finally { tone.release() }
    }

    companion object {
        val CALL: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val ASSISTANT: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        private val HEADSETS = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
    }
}
