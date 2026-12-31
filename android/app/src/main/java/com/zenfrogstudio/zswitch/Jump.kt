package com.zenfrogstudio.zswitch

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import com.zenfrogstudio.zswitch.core.Project
import kotlin.coroutines.resume
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** Goes to a project in Claude and starts voice there. */
object Jump {
    private var running: Job? = null

    /** Calls off a jump that is still on its way. Has to come before asking anew, or it would start voice in the project before. */
    suspend fun stop() { running?.cancelAndJoin(); running = null }

    /** Opens a project's page, or a new chat for null. False if there is no Claude app to do it. */
    fun open(from: Context, project: Project?): Boolean {
        // Afresh, so that a chat that was open in another project is gone and can't be mistaken for this one.
        val afresh = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        val link = Intent(Intent.ACTION_VIEW, (project?.link ?: "https://claude.ai/new").toUri()).setPackage(CLAUDE).addFlags(afresh)
        // Without a project, the app's own first page is as good.
        val ways = listOfNotNull(link, if (project == null) from.packageManager.getLaunchIntentForPackage(CLAUDE)?.addFlags(afresh) else null)
        return ways.any { way -> try { from.startActivity(way); true } catch (_: ActivityNotFoundException) { false } }
    }

    /** [to] is null for a new chat outside any project. Returns once Claude was asked to open; the rest goes on without [from]. */
    suspend fun go(from: Activity, to: Project?): Boolean {
        val app = from.app
        val name = to?.name ?: "New chat"
        stop()
        val lock = from.getSystemService(KeyguardManager::class.java)
        if (lock.isDeviceLocked) app.speaker.say("Unlock your phone to open $name.")
        if (lock.isKeyguardLocked && !unlock(from, lock)) return false
        val saying = app.scope.launch { app.speaker.say(name) }
        if (!open(from, to)) {
            saying.join()
            app.speaker.say("I can't open the Claude app.")
            return false
        }
        running = app.scope.launch {
            val problem = try {
                val hands = Hands.current.value
                if (hands == null) "$name is open. To start voice for you, ZSwitch has to be switched on in the accessibility settings."
                else when (hands.startVoice(to?.name, app.store) { saying.join(); app.line.close() }.also { Log.i("ZSwitch", "Jump to $name: $it") }) {
                    Hands.Outcome.DONE -> null
                    Hands.Outcome.NOT_OPEN -> "Claude didn't open."
                    Hands.Outcome.WRONG_PLACE -> "Claude isn't showing $name, so I didn't start voice."
                    Hands.Outcome.NO_BUTTON -> "$name is open, but I can't find the voice button. Show it to me again in ZSwitch, under Voice button."
                    Hands.Outcome.NOT_STARTED -> "$name is open and I pressed the voice button, but voice didn't start."
                }
            } finally { saying.cancel(); app.line.close() }
            if (problem != null) app.speaker.say(problem)
        }
        return true
    }

    private suspend fun unlock(from: Activity, lock: KeyguardManager): Boolean = suspendCancellableCoroutine { wait ->
        lock.requestDismissKeyguard(from, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { if (wait.isActive) wait.resume(true) }
            override fun onDismissCancelled() { if (wait.isActive) wait.resume(false) }
            override fun onDismissError() { if (wait.isActive) wait.resume(!lock.isKeyguardLocked) }
        })
    }
}
