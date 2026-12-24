package com.lumenchord.pianoweave.util

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lumenchord.pianoweave.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BibleVersesTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.isDirectory }

    private fun read(name: String): JsonObject = JsonParser.parseString(File(assets, name).readText()).asJsonObject

    private fun JsonObject.verses() = getAsJsonArray("verses").map { it.asJsonObject }

    @Test
    fun `every language has every verse, clean and credited`() {
        val english = read("bible_verses.json").verses()
        for (language in Language.entries - Language.ENGLISH) {
            val file = read("bible_verses_${language.tag}.json")
            val verses = file.verses()
            assertEquals(language.tag, english.size, verses.size)
            assertTrue(language.tag, file["credit"].asString.isNotBlank() && file["source"].asString.isNotBlank())
            assertTrue(language.tag, File(assets, "licenses/Bible-translations.txt").readText().contains(file["credit"].asString))
            verses.forEachIndexed { i, verse ->
                val where = "${language.tag} $i"
                val text = verse["text"].asString
                assertTrue("$where: $text", text.length > 15 && text.first().let { it.isUpperCase() || it in "«“„¡¿" })
                assertTrue("$where: $text", text.last() in ".!?»”“")
                assertTrue("$where: $text", text.none { it in "[]" } && !text.contains("Yahv") && !text.contains("Yahweh"))
                for ((open, close) in listOf('«' to '»', '„' to '“'))
                    assertEquals("$where: $text", text.count { it == open }, if (open == '„' && language != Language.GERMAN) 0 else text.count { it == close })
                // The same chapter, or the next verse number where a translation counts them differently
                val chapter = Regex("""(\d+)[:,]""")
                assertEquals(where, chapter.find(english[i]["ref"].asString)?.groupValues?.get(1), chapter.find(verse["ref"].asString)?.groupValues?.get(1))
            }
        }
    }
}
