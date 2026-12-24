package com.lumenchord.pianoweave.util

import android.content.Context
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.Language
import org.json.JSONObject

/** A verse in the app's language, paired with a name of God that fits it. */
data class BibleVerse(
    val ref: String,
    val text: String,
    val godName: String,
    val godNameHebrew: String,
    val godNameMeaning: String
)

object BibleVerses {
    /**
     * English, with the names of God. Every other language has bible_verses_<tag>.json: the same verses in the same
     * order, from a real translation, never our own. Which one, its licence and what was changed: its "credit" and
     * "source", assets/licenses/Bible-translations.txt and THIRD_PARTY_NOTICES.md, which the licences ask for.
     */
    private const val ASSET = "bible_verses.json"

    private fun asset(language: Language) =
        if (language == Language.ENGLISH) ASSET else "bible_verses_${language.tag}.json"

    /** Reads every verse from the bundled asset. Does disk IO; call off the main thread. */
    fun load(context: Context, language: Language = AppLanguage.current): List<BibleVerse> {
        fun read(asset: String) = JSONObject(context.assets.open(asset).bufferedReader().use { it.readText() })
        val verses = read(ASSET).getJSONArray("verses")
        val translated = read(asset(language)).getJSONArray("verses")
        return (0 until verses.length()).map { i ->
            val verse = verses.getJSONObject(i)
            val name = verse.getJSONObject("godName")
            BibleVerse(
                ref = translated.getJSONObject(i).getString("ref"),
                text = translated.getJSONObject(i).getString("text"),
                godName = name.getString("name"),
                godNameHebrew = name.optString("hebrew"),
                godNameMeaning = name.optString("meaning")
            )
        }
    }
}
