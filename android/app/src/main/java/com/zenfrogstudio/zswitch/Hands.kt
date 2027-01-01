package com.zenfrogstudio.zswitch

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.zenfrogstudio.zswitch.core.Pages
import com.zenfrogstudio.zswitch.core.Spot
import com.zenfrogstudio.zswitch.core.Spots
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Presses Claude's voice button. It looks at the screen only in the seconds after a project was asked for, or while being taught. */
class Hands : AccessibilityService() {
    enum class Outcome { DONE, NOT_OPEN, WRONG_PLACE, NO_BUTTON, NOT_STARTED }

    override fun onServiceConnected() {
        _current.value = this
        // Android keeps this app running from here on, so everything can be ready before it is needed.
        app.scope.launch { runCatching { app.ears.warm() }.onFailure { Log.e("ZSwitch", "The speech model didn't load", it) } }
        app.speaker.warm()
        app.watch.start(this)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onDestroy() {
        endTeaching(null)
        app.watch.stop()
        if (_current.value === this) _current.value = null
        super.onDestroy()
    }

    private class Thing(val spot: Spot, val node: AccessibilityNodeInfo, val bounds: Rect)
    private class Screen(val things: List<Thing>, val texts: List<String>)

    fun isClaudeInFront() = windows.any { it.root?.packageName == CLAUDE }

    /** What Claude shows now. Null while something else is in front. */
    private fun look(): Screen? {
        val root = rootInActiveWindow?.takeIf { it.packageName == CLAUDE } ?: windows.firstNotNullOfOrNull { window -> window.root?.takeIf { it.packageName == CLAUDE } } ?: return null
        val frame = Rect().also(root::getBoundsInScreen)
        if (frame.isEmpty) return null
        val things = mutableListOf<Thing>()
        val texts = mutableListOf<String>()
        val waiting = ArrayDeque(listOf(root))
        var seen = 0
        while (waiting.isNotEmpty() && seen++ < 4_000) {
            val node = waiting.removeFirst()
            for (n in 0 until node.childCount) node.getChild(n)?.let(waiting::add)
            if (!node.isVisibleToUser) continue
            node.text?.let { texts += it.toString() }
            node.contentDescription?.let { texts += it.toString() }
            if (!node.isEnabled || !(node.isClickable || node.actionList.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK))) continue
            val bounds = Rect().also(node::getBoundsInScreen)
            if (bounds.isEmpty) continue
            things += Thing(Spot(node.viewIdResourceName.orEmpty(), label(node), node.className?.toString().orEmpty(), (bounds.exactCenterX() - frame.left) / frame.width(), (bounds.exactCenterY() - frame.top) / frame.height()), node, bounds)
        }
        return Screen(things, texts)
    }

    /** A button's own name, or that of the picture or text inside it. */
    private fun label(node: AccessibilityNodeInfo, depth: Int = 3): String {
        (node.contentDescription ?: node.text)?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
        if (depth > 0) for (n in 0 until node.childCount) node.getChild(n)?.let { label(it, depth - 1) }?.takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    private suspend fun <T : Any> waitFor(time: Long, find: () -> T?): T? {
        val end = System.nanoTime() + time * 1_000_000
        while (true) {
            find()?.let { return it }
            if (System.nanoTime() > end) return null
            delay(150)
        }
    }

    /** Waits until the button is there and has stopped moving, so that the press doesn't land beside it. [isRight] is asked of the same look at the screen. */
    private suspend fun settle(time: Long, isRight: (Screen) -> Boolean = { true }, pick: (List<Spot>) -> Spot?): Thing? {
        var before: Rect? = null
        return waitFor(time) {
            val screen = look()?.takeIf(isRight)
            val thing = screen?.let { pick(it.things.map(Thing::spot)) }?.let { spot -> screen.things.first { it.spot === spot } }
            thing.takeIf { it != null && it.bounds == before }.also { before = thing?.bounds }
        }
    }

    /**
     * Starts voice on the page that is opening. That has to be [name]'s own page, still so at the moment of the press:
     * talking into the wrong project without noticing would be worse than not starting. [name] is null for a new chat outside any project.
     */
    suspend fun startVoice(name: String?, store: Store, before: suspend () -> Unit): Outcome {
        val projects = store.projects.value.map { it.name }
        fun isRight(screen: Screen) = Pages.isPageOf(name, projects, screen.texts)
        if (waitFor(12_000) { look()?.takeIf(::isRight) } == null) return if (look() == null) Outcome.NOT_OPEN else Outcome.WRONG_PLACE
        before()
        // Voice from the project before can outlive its page. It has to end first, or it would go on listening there.
        look()?.let { screen -> Spots.endButton(screen.things.map { it.spot })?.let { spot -> press(screen.things.first { it.spot === spot }); delay(500) } }
        val steps = store.steps.value
        for ((n, step) in steps.withIndex()) {
            // Only the first press is on the project's page. What it opens may not show the name.
            if (!press(settle(6_000, { n > 0 || isRight(it) }) { Spots.again(step, it) })) return byName(::isRight, 1_500)
            delay(300)
        }
        return if (steps.isEmpty()) byName(::isRight, 8_000) else hasStarted()
    }

    /** Goes by what the button is called. That is also what is left when Claude was laid out anew since it was taught. */
    private suspend fun byName(isRight: (Screen) -> Boolean, time: Long): Outcome {
        if (press(settle(time, isRight, Spots::voiceButton))) return hasStarted()
        return if (look()?.let(isRight) == false) Outcome.WRONG_PLACE else Outcome.NO_BUTTON
    }

    /** A press can also open a question first, or nothing. Voice is on when it can be ended, or when something listens. */
    private suspend fun hasStarted(): Outcome {
        val isOn = waitFor(6_000) { true.takeIf { app.line.isMicrophoneInUse() || look()?.let { screen -> Spots.endButton(screen.things.map { it.spot }) } != null } }
        return if (isOn == true) Outcome.DONE else Outcome.NOT_STARTED
    }

    private fun press(thing: Thing?): Boolean {
        if (thing == null) return false
        Log.i("ZSwitch", "Presses: ${thing.spot}")
        if (thing.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val path = Path().apply { moveTo(thing.bounds.exactCenterX(), thing.bounds.exactCenterY()) }
        return dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build(), null, null)
    }

    // Teaching: a sheet of glass over Claude. It sees where the user presses, remembers what is there, and passes the press on.

    private var glass: List<View> = emptyList()
    private var onTaught: ((List<Spot>?) -> Unit)? = null

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n") // The glass is for a finger; it is gone again after a few presses.
    fun teach(done: (List<Spot>?) -> Unit) {
        endTeaching(null)
        onTaught = done
        val steps = mutableListOf<Spot>()
        val screen = getSystemService(WindowManager::class.java)
        val words = TextView(this).apply { text = "Press what starts voice in Claude, as you always do. When voice has started, press Done."; setTextColor(Color.WHITE); textSize = 16f }
        val sheet = View(this).apply {
            setBackgroundColor(0x331A7E94)
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    val thing = look()?.things?.filter { it.bounds.contains(event.rawX.toInt(), event.rawY.toInt()) }?.minByOrNull { it.bounds.width().toLong() * it.bounds.height() }
                    // Not through a tap of our own, which would land on this glass again.
                    if (thing?.node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { steps += thing.spot; words.text = "Got it: ${thing.spot.label.ifBlank { "a button without a name" }}. Press Done if voice has started, or go on." }
                    else words.text = "There is nothing to press there. Try again."
                }
                true
            }
        }
        val pad = (16 * resources.displayMetrics.density).toInt()
        fun button(label: String, onPress: () -> Unit) = Button(this).apply { text = label; setOnClickListener { onPress() } }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad / 2)
            background = GradientDrawable().apply { setColor(0xFF17232A.toInt()); cornerRadius = pad.toFloat() }
            addView(words)
            addView(LinearLayout(context).apply { gravity = Gravity.END; addView(button("Cancel") { endTeaching(null) }); addView(button("Done") { endTeaching(steps.toList().ifEmpty { null }) }) })
        }
        fun place(height: Int) = LayoutParams(LayoutParams.MATCH_PARENT, height, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        screen.addView(sheet, place(LayoutParams.MATCH_PARENT))
        screen.addView(panel, place(LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.TOP; y = pad * 5; horizontalMargin = 0.04f })
        glass = listOf(sheet, panel)
    }

    fun stopTeaching() { onTaught = null; endTeaching(null) }

    private fun endTeaching(steps: List<Spot>?) {
        glass.forEach { getSystemService(WindowManager::class.java).removeView(it) }
        glass = emptyList()
        onTaught?.also { onTaught = null }?.invoke(steps)
    }

    companion object {
        private val _current = MutableStateFlow<Hands?>(null)
        /** Null until the user has switched it on in Android's accessibility settings. */
        val current: StateFlow<Hands?> = _current
    }
}
