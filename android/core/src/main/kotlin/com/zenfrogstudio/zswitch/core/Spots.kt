package com.zenfrogstudio.zswitch.core

import kotlin.math.hypot

/** Something on the screen that can be pressed. [x] and [y] are its middle, as shares of the screen. */
data class Spot(val id: String, val label: String, val kind: String, val x: Float, val y: Float)

/**
 * Finds the button to press. Names count before places: Claude's layout changes more often than what its buttons are called,
 * and another button may stand where the right one used to be.
 */
object Spots {
    // The whole label has to fit. A chat can be called "Voice mode for the Android app", and pressing that would open the chat.
    private val start = Regex("""((start|use|open|begin|enter|turn on|switch to) )?(a |the )?(new )?voice( (mode|chat|conversation|session))?( with claude)?( button)?|(talk|speak) (to|with) claude|start (speaking|talking)""", RegexOption.IGNORE_CASE)
    private val end = Regex("""(end|stop|exit|leave|close|quit) (the )?(voice|call|conversation|speaking|talking)( (mode|chat|conversation|session))?|hang up""", RegexOption.IGNORE_CASE)

    /** The button that starts voice, for as long as its label says so. The lowest on the screen is the one at the text field. */
    fun voiceButton(spots: List<Spot>): Spot? = spots.filter { start.matches(it.label.trim()) }.maxByOrNull { it.y }

    /** The button that ends voice. While it is there, voice is on. */
    fun endButton(spots: List<Spot>): Spot? = spots.firstOrNull { end.matches(it.label.trim()) }

    /** The button that was shown to the app before, wherever it is now. */
    fun again(taught: Spot, spots: List<Spot>): Spot? {
        fun far(it: Spot) = hypot(it.x - taught.x, it.y - taught.y)
        val label = taught.label.trim()
        if (label.isNotEmpty()) spots.filter { it.label.trim().equals(label, ignoreCase = true) }.minByOrNull(::far)?.let { return it }
        // An id is worth something only if few things share it: lists use one id for every line.
        if (taught.id.isNotEmpty()) spots.filter { it.id == taught.id }.takeIf { it.size == 1 }?.let { return it[0] }
        // It never had a name: only the same kind of thing in the same place will do.
        if (label.isEmpty() && taught.id.isEmpty()) return spots.filter { it.kind == taught.kind && it.label.isBlank() && far(it) < 0.04f }.minByOrNull(::far)
        return null
    }
}

/** Tells a project's own page from others that also show its name. */
object Pages {
    /**
     * [name] is null for a new chat outside any project. The name has to stand alone: "Caldera" is not the page of "Caldera Pro", nor a chat
     * about Caldera. And no other project may be named, because then it is a list of projects.
     */
    fun isPageOf(name: String?, projects: List<String>, texts: List<String>): Boolean {
        val shown = texts.map(::plain).toSet()
        val others = projects.map(::plain).filter { it.isNotEmpty() && it != name?.let(::plain) }
        return (name == null || plain(name) in shown) && others.none { it in shown }
    }

    private fun plain(text: String) = Names.words(text).let { words -> if (words.size > 1) words.dropLastWhile { it == "project" }.dropWhile { it == "project" } else words }.joinToString(" ")
}
