package com.zenfrogstudio.zswitch.core

/** What somebody meant. */
sealed interface Meant {
    data class One(val project: Project) : Meant
    data class Several(val projects: List<Project>) : Meant
    /** Claude itself, in a new chat outside any project. */
    data object NewChat : Meant
    data object Cancel : Meant
    data object Unclear : Meant
}

/** Finds the project somebody said. */
class Matcher(private val projects: List<Project>) {
    private val forms = projects.associateWith { Names.forms(it) }

    /** In how many projects' names a word is. A word that is in one only is enough to name it. */
    private val spread: Map<String, Int> = forms.values.flatMap { of -> of.flatten().toSet() }.groupingBy { it }.eachCount()

    /** All that the strict listener should expect. The more it knows of what can be said, the less it mishears. */
    val phrases: List<String> = buildSet {
        forms.values.flatten().forEach { add(it.joinToString(" ")) }
        spread.keys.filter { it.length > 3 && it !in small && it !in Names.numberWords }.forEach { add(it) }
        // A number may stand for the project, but only whole.
        forms.values.flatten().forEach { form -> form.filter { it in Names.numberWords }.takeIf { it.size > 1 }?.let { add(it.joinToString(" ")) } }
        openers.forEach { add(it.joinToString(" ")) }
        (cancels + newChats).forEach { add(it.joinToString(" ")) }
    }.toList()

    /** [heard] holds what each listener made of the same words, the most reliable first. */
    fun find(vararg heard: String): Meant {
        val all = heard.map { text -> Names.words(text.replace("[unk]", " ")) }.filter { it.isNotEmpty() }
        val answers = all.map { byWords(it) }
        return answers.firstOrNull { it != Meant.Unclear && it !is Meant.Several }
            ?: answers.firstOrNull { it is Meant.Several }
            ?: all.map { bySound(it) }.firstOrNull { it != Meant.Unclear }
            ?: Meant.Unclear
    }

    private fun byWords(words: List<String>): Meant {
        val core = withoutOpener(words)
        // A project's whole name comes first, in case one is called "Cancel" or "Claude". The longest wins: "Caldera Pro" also holds "Caldera".
        val whole = forms.mapNotNull { (project, ways) -> ways.filter { words.holds(it) }.maxOfOrNull { it.size }?.let { project to it } }
        whole.maxOfOrNull { it.second }?.let { longest -> return oneOf(whole.filter { it.second == longest }.map { it.first }) }
        if (core in cancels) return Meant.Cancel
        if (core in newChats) return Meant.NewChat

        val telling = core.toSet().filter { it !in small }
        val scores = forms.mapValues { (_, ways) -> ways.maxOfOrNull { way -> telling.filter { it in way }.sumOf { weight(it) } } ?: 0.0 }.filterValues { it >= 0.5 }
        val best = scores.values.maxOrNull() ?: return Meant.Unclear
        val top = scores.filterValues { it > best - 0.01 }.keys.toList()
        return oneOf(top)
    }

    /** A word that one project has names it. One word of a number hardly does: they are short, and noise is easily heard as "eight". */
    private fun weight(word: String) = (if (word in Names.numberWords) 0.3 else 1.0) / spread.getValue(word)

    private fun bySound(words: List<String>): Meant {
        val said = Names.sound(withoutOpener(words))
        if (said.length < 3) return Meant.Unclear
        val near = forms.map { (project, ways) -> project to (ways.maxOfOrNull { likeness(said, Names.sound(it)) } ?: 0.0) }.sortedByDescending { it.second }
        val (first, likeness) = near.firstOrNull() ?: return Meant.Unclear
        if (likeness < 0.72) return Meant.Unclear
        val close = near.filter { it.second > likeness - 0.1 }.map { it.first }
        return if (close.size == 1) Meant.One(first) else Meant.Several(close)
    }

    private fun oneOf(found: List<Project>) = if (found.size == 1) Meant.One(found[0]) else Meant.Several(found)

    private fun withoutOpener(words: List<String>): List<String> {
        var rest = words
        do {
            val opener = openers.filter { rest.size > it.size && rest.take(it.size) == it }.maxByOrNull { it.size }
            if (opener != null) rest = rest.drop(opener.size)
        } while (opener != null)
        while (rest.size > 1 && rest.last() in endings) rest = rest.dropLast(1)
        return rest
    }

    private fun List<String>.holds(part: List<String>) = part.size <= size && (0..size - part.size).any { subList(it, it + part.size) == part }

    private fun likeness(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1)
            next[0] = i + 1
            for (j in b.indices) next[j + 1] = minOf(next[j] + 1, row[j + 1] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
            row = next
        }
        return 1.0 - row[b.length].toDouble() / maxOf(a.length, b.length)
    }

    companion object {
        /** What is worth keeping of a recorded way to say a project: null if it is only "go to" or "never mind", which would take those words away from every other project. */
        fun saying(heard: String): String? = Matcher(emptyList()).withoutOpener(Names.words(heard.replace("[unk]", " ")))
            .takeIf { words -> words !in cancels && words !in newChats && words !in openers && words.any { it !in small } }?.joinToString(" ")

        private fun list(vararg phrases: String) = phrases.map { it.split(" ") }
        private val openers = list("open", "open up", "go to", "go back to", "back to", "switch to", "switch over to", "jump to", "take me to", "let's go to", "work on", "the", "my", "project", "please")
        private val cancels = list("cancel", "never mind", "nevermind", "stop", "nothing")
        private val newChats = list("claude", "new chat", "a new chat", "new claude chat")
        private val endings = setOf("project", "please", "now")
        /** Too small to name a project by. */
        private val small = setOf("the", "a", "an", "of", "and", "to", "in", "on", "for", "my", "i", "project", "open", "go", "switch", "jump", "back", "please", "with", "oh", "thousand", "hundred")
    }
}
