package com.zenfrogstudio.zswitch.core

import java.io.File
import javax.sound.sampled.AudioSystem
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.vosk.Model
import org.vosk.Recognizer

/** The real speech model listens to recordings, and the right project has to come out. Each recording's name says which: "caldera~go to caldera.wav". */
class HearingTest {
    private val projects = listOf("Caldera", "GameNight", "Cinestorm", "Studio 2048", "SpoKreate", "I, Commander", "2008 Montana Maintenance Log", "Computer Maintenance").map { Project(it, it) }

    @Test fun `spoken names`() {
        val model = System.getenv("ZSWITCH_MODEL")?.let(::File)
        val samples = System.getenv("ZSWITCH_SAMPLES")?.let(::File)?.listFiles { file -> file.name.contains('~') }?.sorted().orEmpty()
        assumeTrue(model?.isDirectory == true && samples.isNotEmpty())
        val matcher = Matcher(projects)
        val grammar = (matcher.phrases + "[unk]").joinToString(",", "[", "]") { "\"$it\"" }
        val wrong = mutableListOf<String>()
        Model(model!!.path).use { mind ->
            for (sample in samples) {
                val strict = hear(Recognizer(mind, 16_000f, grammar), sample)
                val free = hear(Recognizer(mind, 16_000f), sample)
                val meant = when (val it = matcher.find(strict, free)) { is Meant.One -> it.project.name; is Meant.Several -> "Several"; else -> it.toString() }
                val wanted = sample.name.substringBefore('~')
                val line = "$wanted <- \"${sample.nameWithoutExtension.substringAfter('~')}\": strict \"$strict\", free \"$free\" = $meant"
                println((if (meant == wanted) "ok    " else "WRONG ") + line)
                if (meant != wanted) wrong += line
            }
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    private fun hear(recognizer: Recognizer, sample: File): String = recognizer.use {
        AudioSystem.getAudioInputStream(sample).use { sound ->
            val piece = ByteArray(3_200)
            while (true) { val size = sound.read(piece); if (size <= 0) break; it.acceptWaveForm(piece, size) }
        }
        Regex("\"text\"\\s*:\\s*\"(.*)\"").find(it.finalResult)!!.groupValues[1]
    }
}
