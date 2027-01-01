package com.zenfrogstudio.zswitch

import android.Manifest.permission.RECORD_AUDIO
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.zenfrogstudio.zswitch.core.Matcher
import com.zenfrogstudio.zswitch.core.Meant
import com.zenfrogstudio.zswitch.core.Project
import com.zenfrogstudio.zswitch.ui.ListenPanel
import com.zenfrogstudio.zswitch.ui.MainActivity
import com.zenfrogstudio.zswitch.ui.ZTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a long press on the headset opens: asks for a project, listens, and goes there. */
class ListenActivity : ComponentActivity() {
    private var title by mutableStateOf("One moment")
    private var detail by mutableStateOf("")
    private var isListening by mutableStateOf(false)
    private val line by lazy { app.line }
    private var job: Job? = null
    private var isGoing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.watch.note("Asked for a project (${intent.action?.substringAfterLast('.') ?: "press during a talk"})")
        setContent {
            val projects by app.store.projects.collectAsStateWithLifecycle()
            ZTheme { ListenPanel(title, detail, isListening, projects.filter { it.name.isNotBlank() }, onPick = ::pick, onClose = ::finish) }
        }
        start()
    }

    /** Pressed again while it is still open: ask again. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        start()
    }

    /** Never leave the microphone on behind another app. While the phone is being unlocked, though, this is still at work. */
    override fun onStop() {
        super.onStop()
        // Android stops and restarts a screen that is opened while the phone sleeps, so only a stop that lasts counts.
        lifecycleScope.launch {
            delay(1_500)
            if (!isGoing && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) finish()
        }
    }

    /** Android may take a while to take a closed screen down. It must not go on listening until then. */
    override fun finish() {
        if (!isGoing) { job?.cancel(); line.close() }
        super.finish()
    }

    private fun start() {
        val projects = app.store.named
        // With a single project there is nothing to ask, so nothing to listen for either.
        val only = projects.singleOrNull()
        if (projects.isEmpty() || only == null && checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        job?.cancel()
        isGoing = false
        job = lifecycleScope.launch {
            try { if (only != null) go(only) else ask(projects) } catch (stopped: CancellationException) { throw stopped } catch (problem: Exception) {
                Log.e("ZSwitch", "Couldn't ask", problem)
                fail(if (only != null) "I couldn't open ${only.name}." else "I can't use the microphone right now.")
            }
        }
    }

    private suspend fun ask(projects: List<Project>) {
        Jump.stop()
        app.speaker.warm()
        line.open()
        var choice = projects
        repeat(TRIES) { round ->
            val matcher = Matcher(choice)
            val heard = app.ears.hear(line, matcher.phrases, if (round == 0) intent.getStringExtra("sample") else null) { title = "Which project?"; isListening = true; line.cue(true) }
            isListening = false
            Log.i("ZSwitch", "Heard: $heard")
            if (heard == null) return fail("I didn't hear anything.")
            detail = listOf(heard.strict.replace("[unk]", "").trim(), heard.free).firstOrNull { it.isNotEmpty() }.orEmpty()
            when (val meant = matcher.find(heard.strict, heard.free)) {
                is Meant.One -> return go(meant.project)
                Meant.NewChat -> return go(null)
                Meant.Cancel -> return finish()
                is Meant.Several -> { choice = meant.projects; say("Which one: ${meant.projects.joinToString(", or ") { it.name }}?") }
                Meant.Unclear -> if (round < TRIES - 1) say("Which project?")
            }
        }
        fail("I didn't get that. Hold your earbud to try again.")
    }

    /** Pressed on the screen instead of said. */
    private fun pick(project: Project) {
        job?.cancel()
        job = lifecycleScope.launch { go(project) }
    }

    private suspend fun go(project: Project?) {
        title = project?.name ?: "New chat"
        detail = "Opening"
        isListening = false
        isGoing = true
        if (!Jump.go(this, project)) isGoing = false
        finish()
    }

    private suspend fun say(text: String) { title = text; app.speaker.say(text) }
    private suspend fun fail(text: String) { title = text; line.cue(false); app.speaker.say(text); finish() }

    private companion object { const val TRIES = 3 }
}
