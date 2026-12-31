package com.zenfrogstudio.zswitch.core

/** Reads project links out of whatever was pasted or shared: one link, or a list with names. */
object Links {
    private val link = Regex("""(?:https?://)?(?:www\.)?claude\.ai/project/([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})[^\s)\]>]*""")
    private val edges = Regex("""^[\s\-–—:|•*#\[\]()<>,"“”]+|[\s\-–—:|•*#\[\]()<>,"“”]+$""")
    private val pageTitle = Regex("""\s*[-–—|\\]\s*Claude\s*$""")

    /** The name is empty where the text gives none. */
    fun read(text: String, subject: String = ""): List<Project> {
        val found = mutableListOf<Project>()
        var above = ""
        for (line in text.lines()) {
            val hits = link.findAll(line).toList()
            if (hits.isEmpty()) { above = clean(line); continue }
            var from = 0
            for (hit in hits) {
                val before = clean(line.substring(from, hit.range.first))
                from = hit.range.last + 1
                val name = before.ifEmpty { if (hits.size == 1) clean(line.substring(from)) else "" }.ifEmpty { above }
                found += Project(hit.groupValues[1].lowercase(), name)
                above = ""
            }
        }
        val single = found.singleOrNull()
        if (single != null && single.name.isEmpty()) return listOf(single.copy(name = clean(subject)))
        return found.distinctBy { it.id }
    }

    private fun clean(text: String) = text.replace(pageTitle, "").replace(edges, "").trim()
}
