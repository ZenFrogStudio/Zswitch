package com.zenfrogstudio.zswitch.ui

import android.Manifest.permission.RECORD_AUDIO
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.zenfrogstudio.zswitch.Hands
import com.zenfrogstudio.zswitch.Jump
import com.zenfrogstudio.zswitch.R
import com.zenfrogstudio.zswitch.app
import com.zenfrogstudio.zswitch.core.Links
import com.zenfrogstudio.zswitch.core.Matcher
import com.zenfrogstudio.zswitch.core.Project
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What still has to be allowed or chosen in Android before it all works. */
private data class Ready(val microphone: Boolean = false, val assistant: Boolean = false, val headset: Boolean = false)

class MainActivity : ComponentActivity() {
    private var ready by mutableStateOf(Ready())
    /** The project whose way of being said is being recorded. */
    private var learning by mutableStateOf<Project?>(null)
    private var isHearing by mutableStateOf(false)
    private val askMicrophone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
        check()
        // Android asks only twice. After that it can only be allowed in the settings.
        if (!isAllowed && !shouldShowRequestPermissionRationale(RECORD_AUDIO)) openAppInfo()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) takeShared(intent)
        setContent { ZTheme { Screen() } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); takeShared(intent) }
    override fun onResume() { super.onResume(); check(); app.speaker.lookAgain() }

    private fun check() {
        ready = Ready(
            microphone = checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED,
            assistant = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT),
            headset = packageManager.resolveActivity(Intent(Intent.ACTION_VOICE_COMMAND), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName,
        )
    }

    private fun takeShared(intent: Intent?) {
        // Reopening from the list of recent apps hands over the same text again.
        if (intent?.action != Intent.ACTION_SEND || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        add(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty(), intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty())
    }

    private fun add(text: String, subject: String = ""): Boolean {
        val found = Links.read(text, subject)
        app.store.add(found)
        tell(when (found.size) { 0 -> "There is no Claude project link in that."; 1 -> "Added ${found[0].name.ifBlank { "a project. Give it its name." }}"; else -> "Added ${found.size} projects" })
        return found.isNotEmpty()
    }

    private fun tell(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    private fun open(action: String) = try { startActivity(Intent(action)) } catch (_: ActivityNotFoundException) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    private fun openAppInfo() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))

    private fun go(project: Project) { lifecycleScope.launch { Jump.go(this@MainActivity, project) } }

    /** Records how a project's name is said, for names that no dictionary has. */
    private fun learn(project: Project) {
        if (!ready.microphone) return askMicrophone.launch(RECORD_AUDIO)
        learning = project
        lifecycleScope.launch {
            val line = app.line
            try {
                line.open()
                val said = app.ears.hear(line, null) { isHearing = true; line.cue(true) }?.free
                val saying = said?.let(Matcher::saying)
                if (saying == null) tell(if (said == null) "I didn't hear anything." else "I heard \"$said\", which can't stand for a project. Try again.")
                else { app.store.change(project.copy(spoken = (project.spoken + saying).distinct())); tell("Heard as: $saying") }
            } catch (stopped: CancellationException) { throw stopped } catch (_: Exception) { tell("I can't use the microphone right now.") } finally { line.close(); isHearing = false; learning = null }
        }
    }

    private fun teachButton(hands: Hands, project: Project) {
        hands.teach { steps ->
            if (steps != null) app.store.teach(steps)
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
if (!Jump.open(this, project)) { hands.stopTeaching(); tell("I can't open the Claude app.") }
    }

    @Composable
    private fun Screen() {
        val projects by app.store.projects.collectAsStateWithLifecycle()
        val hands by Hands.current.collectAsStateWithLifecycle()
        Column(
            Modifier.fillMaxSize().background(shades.ground).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp),
        ) {
            Text("ZSwitch", color = shades.text, style = Type.title)
            Section("Set up") {
                if (projects.size != 1) Need("Microphone", "To hear which project you say. It stays on the phone. With a single project it isn't needed.", ready.microphone, "Allow") { askMicrophone.launch(RECORD_AUDIO) }
                Need("Start voice for you", "Switch on \"ZSwitch: start voice in Claude\". If Android calls it a restricted setting, open App info, press the three dots at the top, and allow restricted settings.", hands != null, "Open settings") { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
                if (hands == null) PillButton("App info") { openAppInfo() }
                Need("Phone's assistant", "Choose ZSwitch as the digital assistant app.", ready.assistant, "Choose") { open(Settings.ACTION_VOICE_INPUT_SETTINGS) }
                Need("Earbud long press", "If Android asks which app to use, choose ZSwitch and Always. If Claude opens instead, clear its defaults in Claude's App info.", ready.headset, "Choose") { open(Intent.ACTION_VOICE_COMMAND) }
                val canSpeak by app.speaker.canSpeak.collectAsStateWithLifecycle()
                Need("Spoken answers", "Without a voice, ZSwitch only beeps: it can't say which project it opens or ask which one you meant. Any speech engine will do, such as RHVoice or eSpeak.", canSpeak == true, "Choose a voice") { open("com.android.settings.TTS_SETTINGS") }
                if (canSpeak == true) PillButton("Hear it") { lifecycleScope.launch { app.speaker.say("Which project?") } }
            }
            Section("Projects") {
                if (projects.isEmpty()) Note("Share a project's link to ZSwitch, or paste one or more here. The name has to be the one it has in Claude.")
                projects.forEach { ProjectRow(it, isOnly = projects.size == 1) }
                if (projects.size == 1) Note("Holding the earbud goes straight to this project. Add another, and ZSwitch asks which one.")
                AddProject()
            }
            Section("Voice button") { VoiceButton(projects, hands) }
            if (projects.size > 1) Section("Headset check") { HeadsetCheck(hands) }
        }
    }

    @Composable
    private fun Need(title: String, how: String, isDone: Boolean, action: String, onClick: () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), shades.text, style = Type.strong)
                if (isDone) StatusPill("Ready", shades.good) else StatusPill("Needed", shades.warn)
            }
            if (!isDone) { Note(how); PillButton(action, isMain = true, onClick = onClick) }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun ColumnScope.ProjectRow(project: Project, isOnly: Boolean) {
        var isAsking by remember { mutableStateOf(false) }
        var name by rememberSaveable(project.id, project.name) { mutableStateOf(project.name) }
        Column(Modifier.fillMaxWidth().background(shades.stripe, CardShape).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (project.name.isBlank()) Field(name, "Its name in Claude", Modifier.weight(1f)) { name = it }
                else Text(project.name, Modifier.weight(1f), shades.text, style = Type.strong)
                if (project.name.isBlank()) IconButton(R.drawable.ic_check, "Keep the name", shades.accent) { if (name.isNotBlank()) app.store.change(project.copy(name = name.trim())) }
                IconButton(R.drawable.ic_trash, "Remove ${project.name}") { isAsking = true }
            }
            if (project.spoken.isNotEmpty()) Note("Also heard as: ${project.spoken.joinToString(", ")}")
            FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                PillButton("Try", isEnabled = project.name.isNotBlank()) { go(project) }
                if (!isOnly) PillButton(if (learning?.id != project.id) "Say its name" else if (isHearing) "Listening" else "One moment", isEnabled = learning == null) { learn(project) }
                if (project.spoken.isNotEmpty()) PillButton("Forget sayings") { app.store.change(project.copy(spoken = emptyList())) }
            }
        }
        if (isAsking) AlertDialog(
            { isAsking = false }, { PillButton("Remove") { isAsking = false; app.store.remove(project) } }, dismissButton = { PillButton("Cancel") { isAsking = false } },
            title = { Text("Remove ${project.name}?") }, text = { Text("Only from ZSwitch. The project in Claude stays.") }, containerColor = shades.card,
        )
    }

    @Composable
    private fun AddProject() {
        var text by rememberSaveable { mutableStateOf("") }
        Field(text, "Paste a project link, or a list of names and links") { text = it }
        PillButton("Add", isMain = true, isEnabled = text.isNotBlank()) { if (add(text)) text = "" }
    }

    @Composable
    private fun HeadsetCheck(hands: Hands?) {
        val log by app.watch.log.collectAsStateWithLifecycle()
        Note("Talk to Claude through your headset, press it the way you want to switch projects, then look here. It shows what reached the phone, never what was said.")
        if (hands == null) Note("First switch on \"Start voice for you\" above.")
        else if (log.isEmpty()) Note("Nothing yet.")
        log.forEach { Text(it, color = shades.text, style = Type.small) }
        if (log.isNotEmpty()) PillButton("Clear") { app.watch.clear() }
    }

    @Composable
    private fun VoiceButton(projects: List<Project>, hands: Hands?) {
        val steps by app.store.steps.collectAsStateWithLifecycle()
        val project = projects.firstOrNull { it.name.isNotBlank() }
        Note(if (steps.isEmpty()) "ZSwitch looks for Claude's voice button by its name. If it can't find it, or a Claude update moves things around, show it once here."
            else "Shown by you: ${steps.joinToString(", then ") { it.label.ifBlank { "a button without a name" } }}")
        PillButton(if (steps.isEmpty()) "Show it the button" else "Show it again", isMain = true, isEnabled = hands != null && project != null) { teachButton(hands!!, project!!) }
        if (steps.isNotEmpty()) PillButton("Forget it") { app.store.teach(emptyList()) }
        if (hands == null || project == null) Note("First finish the set-up and add a project.")
    }
}
