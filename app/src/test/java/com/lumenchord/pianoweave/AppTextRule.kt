package com.lumenchord.pianoweave

import org.junit.rules.ExternalResource
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The texts of [language] ("en", "pl") for a unit test, from the XML files: `@get:Rule val text = AppTextRule()`. */
class AppTextRule(private val language: String = "en") : ExternalResource() {
    override fun before() {
        AppText.source = XmlText(language)
    }
}

/** One text or plural of the resources, unescaped as Android does. */
class TextEntry(val name: String, val forms: Map<String?, String>, val isTranslatable: Boolean, val file: String) {
    val text: String get() = forms[null] ?: forms.getValue("other")
}

object TextFiles {
    private val sourceSets = listOf("main", "googlePlayBilling", "stripeBilling", "googlePlayUpdates", "githubUpdates")

    fun folder(language: String) = when (language) { "en" -> "values"; "pt-BR" -> "values-pt-rBR"; else -> "values-$language" }

    /** Every text of a language, by source set and name (the two billing source sets may use the same name). */
    fun read(language: String): Map<Pair<String, String>, TextEntry> = sourceSets.flatMap { set ->
        File("src/$set/res/${folder(language)}").listFiles { file -> file.name.startsWith("strings") }.orEmpty().sorted().flatMap { file ->
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
            (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }.map { element ->
                val forms: Map<String?, String> = if (element.tagName == "plurals") {
                    val items = element.getElementsByTagName("item")
                    (0 until items.length).associate { i -> (items.item(i) as Element).let { it.getAttribute("quantity") to unescape(it.textContent) } }
                } else mapOf(null to unescape(element.textContent))
                val name = element.getAttribute("name")
                (set to name) to TextEntry(name, forms, element.getAttribute("translatable") != "false", "$set/${file.name}")
            }
        }
    }.also { all ->
        val twice = all.groupBy { it.first }.filter { it.value.size > 1 }.keys
        check(twice.isEmpty()) { "Defined twice in $language: $twice" }
    }.toMap()

    private fun unescape(raw: String): String {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
        return Regex("""\\(u[0-9a-fA-F]{4}|.)""").replace(collapsed) {
            when (val c = it.groupValues[1]) { "n" -> "\n"; "t" -> "\t"; else -> if (c.length == 5) c.drop(1).toInt(16).toChar().toString() else c }
        }
    }
}

private class XmlText(language: String) : AppText.Source {
    private val language = Language.of(language)!!
    private val english = TextFiles.read("en").mapKeys { it.key.second }
    private val texts = english + if (language == "en") emptyMap() else TextFiles.read(language).mapKeys { it.key.second }
    private val names = listOf(R.string::class.java, R.plurals::class.java).flatMap { it.fields.toList() }.associate { it.getInt(null) to it.name }

    private fun entry(id: Int) = texts.getValue(names.getValue(id))

    override fun string(id: Int, args: Array<out Any>): String =
        entry(id).text.let { if (args.isEmpty()) it else it.format(language.locale, *args) }

    override fun plural(id: Int, count: Int, args: Array<out Any>): String =
        entry(id).forms.let { it[form(count)] ?: it.getValue("other") }.format(language.locale, *args)

    /** CLDR's rules for whole numbers in the app's languages (without the million forms). */
    private fun form(n: Int) = when (language) {
        Language.POLISH -> when {
            n == 1 -> "one"
            n % 10 in 2..4 && n % 100 !in 12..14 -> "few"
            else -> "many"
        }
        Language.FRENCH, Language.PORTUGUESE -> if (n in 0..1) "one" else "other"
        else -> if (n == 1) "one" else "other"
    }
}
