package com.zenfrogstudio.zswitch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTest {
    private val a = "00000000-0000-4000-8000-0000000000a1"; private val b = "00000000-0000-4000-8000-0000000000b2"

    @Test fun `links with and without names`() {
        assertEquals(listOf(Project(a, "")), Links.read("https://claude.ai/project/$a"))
        assertEquals(listOf(Project(a, "Caldera")), Links.read("https://claude.ai/project/$a?x=1", "Caldera - Claude"))
        assertEquals(listOf(Project(a, "Caldera"), Project(b, "GameNight")), Links.read("- Caldera: https://claude.ai/project/$a\n- [GameNight](https://claude.ai/project/$b)\n"))
        assertEquals(listOf(Project(a, "I, Commander")), Links.read("I, Commander\nclaude.ai/project/$a"))
        assertEquals(emptyList<Project>(), Links.read("https://claude.ai/chat/$a and https://example.com/project/$a"))
        for (path in listOf("code/projects/proj_01AbCdEfGhIjKlMn", "code/project/$a", "projects/$a")) {
            val one = Links.read("Master https://claude.ai/$path?tab=overview").single()
            assertEquals("Master", one.name); assertEquals("https://claude.ai/$path", one.link)
        }
        assertEquals("the list of projects is none", emptyList<Project>(), Links.read("https://claude.ai/code/projects/browse"))
    }

    private val send = Spot("", "Send message", "Button", .93f, .9f); private val dictate = Spot("", "Dictate with voice input", "Button", .8f, .9f)
    private val voice = Spot("", "Start voice mode", "Button", .93f, .9f)
    @Test fun `the voice button by its label`() {
        assertEquals(voice, Spots.voiceButton(listOf(send, dictate, voice)))
        assertNull(Spots.voiceButton(listOf(send, dictate, voice.copy(label = "End voice mode"), voice.copy(label = "Voice settings"), voice.copy(label = "Voice mode for the Android app"), voice.copy(label = "Use voice input"))))
        for (label in listOf("Voice mode", "voice", "Use voice mode", "Talk to Claude", "Start a voice chat")) assertEquals(label, Spots.voiceButton(listOf(send, voice.copy(label = label)))?.label)
        assertNull(Spots.endButton(listOf(send, voice))); assertEquals("End voice mode", Spots.endButton(listOf(send, voice.copy(label = "End voice mode")))?.label)
    }
    @Test fun `a project's own page`() {
        val mine = listOf("Caldera", "Caldera Pro", "GameNight")
        assertTrue(Pages.isPageOf("Caldera", mine, listOf("Back", "Caldera", "Fix the Caldera login bug", "Reply to Claude")))
        assertTrue(Pages.isPageOf("GameNight", mine, listOf("Project GameNight")))
        assertFalse("another project", Pages.isPageOf("Caldera", mine, listOf("Caldera Pro", "Reply to Claude")))
        assertFalse("a chat about it", Pages.isPageOf("Caldera", mine, listOf("Fix the Caldera login bug")))
        assertFalse("a list of projects", Pages.isPageOf("Caldera", mine, listOf("Projects", "Caldera", "GameNight")))
        assertTrue(Pages.isPageOf(null, mine, listOf("How can I help?"))); assertFalse(Pages.isPageOf(null, mine, listOf("Caldera")))
    }
    @Test fun `a taught button that moved, was renamed or is gone`() {
        val moved = voice.copy(x = .2f, y = .1f)
        assertEquals(moved, Spots.again(voice, listOf(send, moved)))
        assertNull("another button stands there now", Spots.again(voice, listOf(send, dictate)))
        val bare = Spot("", "", "View", .5f, .5f)
        assertEquals(bare.copy(x = .51f), Spots.again(bare, listOf(send, bare.copy(x = .51f)))); assertNull(Spots.again(bare, listOf(bare.copy(x = .7f))))
        val byId = Spot("voice", "Voice", "Button", .5f, .5f)
        assertEquals(byId.copy(label = "Talk"), Spots.again(byId, listOf(send, byId.copy(label = "Talk"))))
        assertNull(Spots.again(byId, listOf(byId.copy(label = "x"), byId.copy(label = "y"))))
    }
}
