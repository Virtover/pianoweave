package com.lumenchord.pianoweave

import com.lumenchord.pianoweave.billing.formatMoney
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** Every language has every text, with the same arguments, and none longer than its place on the screen. */
class TranslationsTest {
    private val english = TextFiles.read("en").filterValues { it.isTranslatable }
    private val others = Language.entries.filter { it != Language.ENGLISH }

    private fun problems(check: (Language, TextEntry, TextEntry) -> String?) = others.flatMap { language ->
        val texts = TextFiles.read(language.tag)
        english.mapNotNull { (key, source) -> texts[key]?.let { check(language, source, it) }?.let { "${language.tag} ${key.second}: $it" } }
    }

    @Test
    fun `nothing is missing or left over`() {
        for (language in others) {
            val texts = TextFiles.read(language.tag).keys
            assertEquals("missing in ${language.tag}", emptyList<Any>(), (english.keys - texts).toList())
            assertEquals("left over in ${language.tag}", emptyList<Any>(), (texts - english.keys).toList())
        }
    }

    @Test
    fun `the arguments are the same`() {
        val argument = Regex("%(\\d+\\$)?[-,.0-9]*[a-zA-Z%]")
        fun arguments(text: String) = argument.findAll(text).map { it.value }.toSortedSet()
        assertEquals(emptyList<String>(), problems { _, source, text ->
            val wanted = arguments(source.text)
            // "One song" may leave its number out
            text.forms.filter { (form, words) -> arguments(words).let { it != wanted && !(form == "one" && wanted.containsAll(it)) } }
                .takeIf { it.isNotEmpty() }?.let { "$it, not $wanted" }
        })
    }

    @Test
    fun `plurals have the forms of their language`() {
        val forms = mapOf(Language.POLISH to setOf("one", "few", "many", "other"))
        assertEquals(emptyList<String>(), problems { language, source, text ->
            if (null in source.forms) null
            else (forms[language] ?: setOf("one", "other")).minus(text.forms.keys.filterNotNull().toSet()).takeIf { it.isNotEmpty() }?.let { "no $it" }
        })
    }

    /** `<!-- fits 12 -->` right before a text: how many characters its place holds, in every language. */
    @Test
    fun `short places get short words`() {
        val limits = File("src").walkTopDown().filter { it.name.startsWith("strings") && it.parentFile.name == "values" }.flatMap { file ->
            Regex("<!-- fits (\\d+)[^>]*-->\\s*<(?:string|plurals) name=\"(\\w+)\"").findAll(file.readText()).map { it.groupValues[2] to it.groupValues[1].toInt() }
        }.toMap()
        fun tooLong(entry: TextEntry) = limits[entry.name]?.let { most ->
            entry.forms.values.filter { it.replace(Regex("%(\\d+\\$)?[a-z]"), "00").length > most }.takeIf { it.isNotEmpty() }?.let { "$it, at most $most" }
        }
        assertEquals(emptyList<String>(), english.values.mapNotNull { entry -> tooLong(entry)?.let { "en ${entry.name}: $it" } })
        assertEquals(emptyList<String>(), problems { _, _, text -> tooLong(text) })
    }

    /** What the user agrees to by tapping it, so the sentence must name the button as it is. */
    @Test
    fun `the terms name their button`() {
        for (language in Language.entries) {
            val texts = TextFiles.read(language.tag)
            fun words(name: String) = texts.getValue("main" to name).text
            assertTrue(language.tag, words("terms_agree") in words("terms_agree_sentence"))
        }
    }

    @Test
    fun `languages are listed by their own names, explained in the one set`() {
        assertEquals(listOf("Deutsch", "English", "Español", "Français", "Polski", "Português (Brasil)"), Language.byName.map { it.endonym })
        assertEquals("Niemiecki", Language.GERMAN.nameIn(Language.POLISH))
        assertEquals("Polnisch", Language.POLISH.nameIn(Language.GERMAN))
        assertEquals(null, Language.POLISH.nameIn(Language.POLISH))
    }

    @Test
    fun `the phone's language is followed, else English`() {
        fun best(vararg tags: String) = Language.best(tags.map(Locale::forLanguageTag))
        assertEquals(Language.POLISH, best("pl-PL", "en-US"))
        assertEquals(Language.PORTUGUESE, best("pt-PT"))
        assertEquals(Language.SPANISH, best("es-419"))
        assertEquals("the next one the app speaks", Language.GERMAN, best("uk-UA", "de-AT", "en-US"))
        assertEquals(Language.ENGLISH, best("ja-JP"))
        assertEquals(Language.ENGLISH, best())
    }

    @Test
    fun `numbers are in the app's language on a phone of any language`() {
        val phone = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            assertEquals("1,234.50 PLN", formatMoney(1_234_500_000, "PLN"))
            AppLanguage.formatInIt()
            assertEquals("1.5 MB, 1,000", "%.1f MB, %,d".format(1.5, 1000))
            assertEquals("the phone's own stays, for its region", "PL", Locale.getDefault().country)
        } finally {
            Locale.setDefault(phone)
        }
    }
}
