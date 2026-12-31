package com.zenfrogstudio.zswitch.standin

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Opens a project's link the way Claude may: the page comes later than the app, chats have tempting names, and voice outlives the page it was started on.
 * The end of the link says which page comes. How the real app behaves can only be seen on a real phone.
 */
class StandIn : Activity() {
    private lateinit var page: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 300, 40, 40) }
        setContentView(page)
        text("Loading")
        val id = intent.data?.lastPathSegment.orEmpty()
        page.postDelayed({
            page.removeAllViews()
            when (id.last()) {
                '1' -> project("Caldera") { voice("Caldera") }
                '2' -> project("SpoKreate") { voice("SpoKreate") }
                // The link didn't work, and what opened instead is a list of projects with a text field below.
                '3' -> { text("Projects"); button("Caldera", "a list"); button("Cinestorm", "a list"); voice("a list") }
                '4' -> project("Computer Maintenance") { button("Start voice mode", "Computer Maintenance") }
                '5' -> project("Studio 2048") { button("Go live", "Studio 2048") }
                '6' -> project("GameNight") { voice("GameNight") }
                else -> { text("How can I help?"); voice("New chat") }
            }
        }, if (id.endsWith('6')) 6_000 else 1_500)
    }

    private fun project(name: String, rest: () -> Unit) {
        text(name)
        button("Voice mode for the Android app", name)
        button("Fix the Caldera login bug", name)
        button("Dictate", name)
        rest()
    }

    private fun voice(where: String) {
        val home = LinearLayout(this).also(page::addView)
        fun show() {
            home.removeAllViews()
            if (talkingIn != null) button("End voice mode", talkingIn!!, home) { talkingIn = null; show() }
            else button("Start voice mode", where, home) { talkingIn = where; show() }
        }
        show()
    }

    private fun text(words: String) = page.addView(TextView(this).apply { text = words })
    private fun button(label: String, where: String, into: LinearLayout = page, then: () -> Unit = {}) =
        into.addView(Button(this).apply { contentDescription = label; text = "•"; setOnClickListener { Log.i("StandIn", "Pressed '$label' in $where"); then() } })

    private companion object { var talkingIn: String? = null }
}
