package com.lumenchord.pianoweave

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * The app's words in its language ([AppLanguage]), for all code: composables, view models, and rules without a context.
 * The screen is made again when the language changes, so composables need nothing more to follow it.
 */
fun str(@StringRes id: Int, vararg args: Any): String = AppText.source.string(id, args)

/** The form of [id] for [count], which is also the first argument: "1 song", "3 songs", "5 utworów". */
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String = AppText.source.plural(id, count, arrayOf(count, *args))

/** Where [str] and [plural] read: the app's resources, or in unit tests the XML files (`AppTextRule`). */
object AppText {
    interface Source {
        fun string(id: Int, args: Array<out Any>): String
        fun plural(id: Int, count: Int, args: Array<out Any>): String
    }

    @Volatile
    lateinit var source: Source
}

internal class ResourceText(private val resources: Resources) : AppText.Source {
    // Without arguments nothing is formatted, so a "%" in such a text is only a "%"
    override fun string(id: Int, args: Array<out Any>): String =
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)

    override fun plural(id: Int, count: Int, args: Array<out Any>): String = resources.getQuantityString(id, count, *args)
}
