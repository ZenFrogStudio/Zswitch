package com.zenfrogstudio.zswitch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatcherTest {
    private fun p(name: String, vararg spoken: String) = Project(name, name, spoken.toList())
    private val caldera = p("Caldera"); private val pro = p("Caldera Pro"); private val game = p("GameNight"); private val cine = p("Cinestorm")
    private val op = p("Studio 2048"); private val spo = p("SpoKreate"); private val commander = p("I, Commander")
    private val truck = p("2008 Montana Maintenance Log"); private val computer = p("Computer Maintenance")
    private val all = listOf(caldera, game, cine, op, spo, commander, truck, computer)
    private val matcher = Matcher(all)
    private fun one(project: Project, vararg heard: String) = assertEquals(Meant.One(project), matcher.find(*heard))

    @Test fun `a name alone or in a sentence`() {
        one(caldera, "caldera"); one(caldera, "go to caldera"); one(caldera, "open up my caldera project please"); one(game, "switch to game night")
        one(commander, "i commander"); one(commander, "jump to commander")
    }
    @Test fun `numbers as people read them`() {
        one(op, "studio twenty forty eight"); one(op, "studio two thousand forty eight"); one(op, "studio"); one(op, "twenty forty eight")
        assertEquals(listOf(listOf("two", "thousand", "eight"), listOf("twenty", "oh", "eight")), Names.numbers("2008"))
        assertEquals(listOf(listOf("one", "thousand", "nine", "hundred", "ninety", "nine"), listOf("nineteen", "ninety", "nine")), Names.numbers("1999"))
        assertEquals(listOf(listOf("seven")), Names.numbers("7")); assertEquals(listOf(listOf("zero", "seven")), Names.numbers("07"))
    }
    @Test fun `one telling word is enough`() { one(truck, "montana"); one(truck, "open the montana"); one(computer, "computer") }
    @Test fun `a shared word asks which`() {
        val several = matcher.find("maintenance") as Meant.Several
        assertEquals(setOf(truck, computer), several.projects.toSet())
        one(computer, "computer maintenance"); one(truck, "montana maintenance")
    }
    @Test fun `the longer name wins, the shorter stays reachable`() {
        val both = Matcher(listOf(caldera, pro))
        assertEquals(Meant.One(pro), both.find("open caldera pro")); assertEquals(Meant.One(caldera), both.find("open caldera"))
    }
    @Test fun `made-up names by their sound`() {
        one(spo, "[unk]", "spoke create"); one(spo, "", "spoke rate"); one(spo, "[unk]", "go to spoke create"); one(cine, "[unk]", "sin a storm"); one(cine, "", "sinister m")
    }
    @Test fun `noise heard as a number names nothing`() {
        // Heard by the real speech model: "create" comes out as "eight".
        val few = Matcher(listOf(spo, op, caldera))
        assertEquals(Meant.One(spo), few.find("go to spo [unk] eight", "go to smoke create"))
        assertEquals(Meant.Unclear, few.find("[unk] eight", "")); assertEquals(Meant.One(op), few.find("twenty forty eight", ""))
        assertTrue("eight" !in few.phrases && "twenty forty eight" in few.phrases)
    }
    @Test fun `a taught way to say it`() = assertEquals(Meant.One(p("Z3N", "zen")), Matcher(listOf(p("Z3N", "zen"), caldera)).find("open zen"))
    @Test fun `the strict listener wins, the free one fills in`() { one(caldera, "caldera", "called era"); one(caldera, "[unk]", "caldera") }
    @Test fun `other things to say`() {
        assertEquals(Meant.Cancel, matcher.find("never mind")); assertEquals(Meant.NewChat, matcher.find("claude")); assertEquals(Meant.NewChat, matcher.find("open a new chat"))
        assertEquals(Meant.Unclear, matcher.find("[unk]", "what's the weather tomorrow")); assertEquals(Meant.Unclear, matcher.find("", "")); assertEquals(Meant.Unclear, matcher.find("open"))
    }
    @Test fun `what is worth keeping of a recorded name`() {
        assertEquals("zen", Matcher.saying("zen")); assertEquals("zen", Matcher.saying("go to zen please"))
        for (nothing in listOf("go to", "the", "open", "never mind", "claude", "", "[unk]", "go to the")) assertEquals(nothing, null, Matcher.saying(nothing))
    }
    @Test fun `no projects`() { assertEquals(Meant.Unclear, Matcher(emptyList()).find("caldera")); assertEquals(Meant.Unclear, Matcher(listOf(p(""))).find("caldera")) }
    @Test fun `the strict listener is told all of it`() {
        assertTrue(matcher.phrases.containsAll(listOf("caldera", "game night", "studio twenty forty eight", "montana", "go to", "never mind", "new chat")))
    }
}
