package com.zenfrogstudio.zswitch

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/** What was said, as two listeners heard it: one that knows only the projects, and one that knows all of English but not the made-up names. */
data class Heard(val strict: String, val free: String)

/** Turns speech into words on the phone itself. */
class Ears(private val context: Context) {
    private val lock = Mutex()
    private var model: Model? = null
    /** Whether the microphone is in use by us. */
    @Volatile var isListening = false
        private set

    /** Loads the speech model, which takes about a second the first time. */
    suspend fun warm(): Model = lock.withLock {
        model ?: withContext(Dispatchers.IO) { Model(unpack().path) }.also { model = it }
    }

    /** The speech library reads real files, so the model has to come out of the app once. */
    private fun unpack(): File {
        val home = File(context.filesDir, "model-${BuildConfig.VERSION_CODE}")
        if (home.isDirectory) return home
        context.filesDir.listFiles { file -> file.name.startsWith("model") }?.forEach { it.deleteRecursively() }
        val half = File(context.filesDir, "model.half")
        copy("model", half)
        check(half.renameTo(home)) { "Couldn't put the speech model in place" }
        return home
    }

    private fun copy(from: String, to: File) {
        val inside = context.assets.list(from).orEmpty()
        if (inside.isEmpty()) context.assets.open(from).use { source -> to.outputStream().use { source.copyTo(it) } }
        else { to.mkdirs(); inside.forEach { copy("$from/$it", File(to, it)) } }
    }

    /** Listens for one thing said, until a pause after it. Null when nothing was said. [phrases] is what to expect; without it anything goes. */
    @SuppressLint("MissingPermission") // Whoever calls has checked it.
    suspend fun hear(line: Line, phrases: List<String>?, sample: String? = null, onListening: suspend () -> Unit): Heard? {
        val model = warm()
        val strict = phrases?.let { Recognizer(model, RATE.toFloat(), JSONArray(it + "[unk]").toString()) }
        val free = Recognizer(model, RATE.toFloat())
        try {
            if (BuildConfig.TRIAL && sample != null) {
                onListening()
                return withContext(Dispatchers.Default) { context.assets.open("samples/$sample").use { listen(recording(it), strict, free) } }
            }
            // While Claude's voice mode holds the microphone, Android gives other apps silence. The one exception is an app with an accessibility
            // service that is in front and listens for speech recognition, which is what this is. Without that service, being as private as a call helps.
            val record = AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION).setPrivacySensitive(true)
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                .setBufferSizeInBytes(RATE * 2).build()
            try {
                line.microphone()?.let { record.preferredDevice = it }
                isListening = true
                record.startRecording()
                check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Another app holds the microphone" }
                onListening()
                return withContext(Dispatchers.Default) {
                    // What came in during the beep is the beep.
                    val spare = ShortArray(RATE)
                    record.read(spare, 0, spare.size, AudioRecord.READ_NON_BLOCKING)
                    listen({ record.read(it, 0, it.size) }, strict, free)
                }
            } finally { record.release(); isListening = false }
        } finally { strict?.close(); free.close() }
    }

    private suspend fun listen(read: (ShortArray) -> Int, strict: Recognizer?, free: Recognizer): Heard? = withContext(Dispatchers.Default) {
        val piece = ShortArray(RATE / 10)
        var strictSaid = ""
        var freeSaid = ""
        var strictDone = strict == null
        var freeDone = false
        var left = PATIENCE
        while (left-- > 0) {
            ensureActive()
            val size = read(piece)
            if (size <= 0) break
            if (!strictDone && strict!!.acceptWaveForm(piece, size)) { strictSaid = text(strict.result); strictDone = strictSaid.isNotEmpty() }
            if (!freeDone && free.acceptWaveForm(piece, size)) { freeSaid = text(free.result); freeDone = freeSaid.isNotEmpty() }
            // They notice the pause at slightly different moments. Once one has, the other gets a moment more.
            if (strictDone && freeDone) break
            if ((strict != null && strictDone || freeDone) && left > GRACE) left = GRACE
        }
        if (!strictDone) strictSaid = text(strict!!.finalResult)
        if (!freeDone) freeSaid = text(free.finalResult)
        Heard(strictSaid, freeSaid).takeIf { strictSaid.isNotBlank() || freeSaid.isNotBlank() }
    }

    private fun text(json: String) = JSONObject(json).optString("text").trim()

    private fun recording(wav: InputStream): (ShortArray) -> Int {
        val data = DataInputStream(wav.buffered()).apply { skipBytes(44) }
        return { piece ->
            var size = 0
            while (size < piece.size) {
                val low = data.read(); val high = data.read()
                if (high < 0) break
                piece[size++] = (high shl 8 or low).toShort()
            }
            // Then silence, as after somebody stops talking.
            piece.fill(0, size); piece.size
        }
    }

    private companion object {
        const val RATE = 16_000
        /** In tenths of a second: how long to wait for something to be said, and for the second listener. */
        const val PATIENCE = 80
        const val GRACE = 6
    }
}
