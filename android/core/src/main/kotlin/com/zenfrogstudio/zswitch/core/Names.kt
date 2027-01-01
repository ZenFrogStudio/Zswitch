package com.zenfrogstudio.zswitch.core

import java.text.Normalizer

/** A project in Claude. [name] is the name it has there; [spoken] holds other ways its owner says it. There is more than one kind of project, each with links of its own, so [link] is kept as it was given. */
data class Project(val id: String, val name: String, val spoken: List<String> = emptyList(), val link: String = "https://claude.ai/project/$id")

/** Turns written names into words as they are said. */
object Names {
    private val seams = Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Za-z])(?=[0-9])|(?<=[0-9])(?=[A-Za-z])")
    private val notWords = Regex("[^a-z0-9']+")

    /** "GameNight" becomes game, night. */
    fun words(text: String): List<String> = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        .replace('’', '\'').replace("&", " and ").replace(seams, " ").lowercase()
        .split(notWords).map { it.trim('\'') }.filter { it.isNotEmpty() }

    /** Every way to say a project: its name, with each way to read a number in it, and what its owner added. */
    fun forms(project: Project): List<List<String>> =
        (listOf(project.name) + project.spoken).flatMap { read(words(it)) }.filter { it.isNotEmpty() }.distinct()

    private fun read(words: List<String>): List<List<String>> = words.fold(listOf(emptyList())) { all, word ->
        val ways = if (word.all { it.isDigit() }) numbers(word) else listOf(listOf(word))
        all.flatMap { start -> ways.map { start + it } }.take(12)
    }

    private val ones = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ")
    private val tens = "- - twenty thirty forty fifty sixty seventy eighty ninety".split(" ")

    /** Every word a number is said with. */
    val numberWords: Set<String> = (ones + tens + listOf("hundred", "thousand", "oh")).toSet() - "-"

    /** 2048 is "twenty forty eight" to one and "two thousand forty eight" to another. */
    fun numbers(digits: String): List<List<String>> {
        val each = digits.map { ones[it.digitToInt()] }
        if (digits.length > 6 || (digits.length > 1 && digits[0] == '0')) return listOf(each)
        val ways = mutableListOf(count(digits.toInt()))
        if (digits.length == 4) {
            val (first, last) = digits.take(2).toInt() to digits.drop(2).toInt()
            if (first % 10 != 0 || last >= 10) ways += count(first) + when (last) { 0 -> listOf("hundred"); in 1..9 -> listOf("oh", ones[last]); else -> count(last) }
            if (first % 10 == 0 && last in 1..9) ways += count(first) + listOf("oh", ones[last])
        }
        return ways.distinct()
    }

    private fun count(n: Int): List<String> = when {
        n < 20 -> listOf(ones[n])
        n < 100 -> listOf(tens[n / 10]) + rest(n % 10)
        n < 1000 -> listOf(ones[n / 100], "hundred") + rest(n % 100)
        else -> count(n / 1000) + "thousand" + rest(n % 1000)
    }
    private fun rest(n: Int) = if (n == 0) emptyList() else count(n)

    /** Roughly how words sound, so that "spoke create" and "SpoKreate" come out the same. */
    fun sound(words: List<String>): String = words.joinToString("") { word ->
        var w = word.replace("'", "")
        if (w.length > 3) w = w.removeSuffix("e")
        w.replace("ph", "f").replace("ck", "k").replace("gh", "").replace("wr", "r").replace(Regex("^kn"), "n")
            .replace(Regex("c(?=[eiy])"), "s").replace("ch", "%").replace('c', 'k').replace('q', 'k').replace("x", "ks").replace('z', 's')
    }.replace(Regex("[aeiouy]+"), "a").replace(Regex("(.)\\1+"), "$1")
}
