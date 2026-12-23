package com.lumenchord.pianoweave

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import android.text.format.DateFormat
import com.lumenchord.pianoweave.util.AppPrefs
import java.util.Locale

/** The app's process; only keeps what the app writes in its own language ([AppLanguage]). */
class PianoWeaveApp : Application() {
    /** The app's resources in its language now: a base context's stay as they were when the process started. */
    private var localized: Resources? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applyLanguage()
    }

    override fun getResources(): Resources = localized ?: super.getResources()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The system has just set the locale to the phone's again, and the phone's may be another now
        applyLanguage()
    }

    /** At start, and whenever the language was changed in the settings. */
    fun applyLanguage() {
        AppLanguage.load(baseContext)
        baseContext.createConfigurationContext(AppLanguage.override()).resources.let {
            localized = it
            AppText.source = ResourceText(it)
        }
        AppLanguage.formatInIt()
    }
}

/** A language the app is translated to; [tag] names its `values` folder, [endonym] is its name in itself. */
enum class Language(val tag: String, val endonym: String) {
    ENGLISH("en", "English"),
    POLISH("pl", "Polski"),
    GERMAN("de", "Deutsch"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    PORTUGUESE("pt-BR", "Português (Brasil)");

    val locale: Locale = Locale.forLanguageTag(tag)

    /** Its name in [other], such as "Niemiecki" for German in Polish; null in itself. The region is in [endonym]. */
    fun nameIn(other: Language): String? =
        if (this == other) null else locale.getDisplayLanguage(other.locale).replaceFirstChar { it.titlecase(other.locale) }

    companion object {
        /** In the order to list them: by their own names, the same whatever the language set. */
        val byName: List<Language> = entries.sortedBy { it.endonym }

        fun of(tag: String?): Language? = entries.firstOrNull { it.tag == tag }

        /** The first of the phone's languages the app speaks (any Portuguese, any Spanish), else English. */
        fun best(phone: List<Locale>): Language =
            phone.firstNotNullOfOrNull { wanted -> entries.firstOrNull { it.locale.language == wanted.language } } ?: ENGLISH
    }
}

/**
 * The language the app speaks: the one chosen in its settings, else the phone's if the app has it, else English. What it
 * writes beside its words, plurals, numbers, dates, is in it too, whatever the phone's language. The phone's languages
 * stay behind it (for how names and lyrics in them are drawn). What goes by the phone's own region or habits (the
 * currency, the clock) asks [phone]: the process's default is the app's once a screen is open.
 */
object AppLanguage {
    /** Chosen in the settings; null follows the phone. */
    var chosen: Language? = null
        private set

    /** What the app speaks now. English until the app has started (unit tests). Set only here and by tests on a device. */
    var current: Language = Language.ENGLISH
        internal set

    fun load(context: Context) {
        chosen = Language.of(AppPrefs.get(context).getString(AppPrefs.LANGUAGE, null))
        current = chosen ?: Language.best(phones())
    }

    /** For the settings; the screen is made again by the caller. Written at once: the app may be closed right after. */
    fun choose(context: Context, language: Language?) {
        AppPrefs.get(context).edit().putString(AppPrefs.LANGUAGE, language?.tag).commit()
        (context.applicationContext as PianoWeaveApp).applyLanguage()
    }

    /** What following the phone gives, for the settings to name. */
    fun ofPhone(): Language = Language.best(phones())

    /** For a context: its resources in the app's language, all else as the phone has it. */
    fun override() = Configuration().apply {
        setLocales(LocaleList(*(listOf(current.locale) + phones().filter { it != current.locale }).toTypedArray()))
    }

    private fun phones(): List<Locale> = Resources.getSystem().configuration.locales.let { all -> (0 until all.size()).map(all::get) }

    /** The language and region the phone is set to. */
    fun phone(): Locale = runCatching { phones().firstOrNull() }.getOrNull() ?: Locale.getDefault()

    /** `"%d".format`, number and date formats without a locale of their own. */
    fun formatInIt() = Locale.setDefault(Locale.Category.FORMAT, current.locale)

    /** The phone's own 12 or 24-hour clock: a habit, not a language. Where the user never chose, as their language has it. */
    fun is24Hour(context: Context): Boolean =
        DateFormat.is24HourFormat(context.createConfigurationContext(Configuration().apply { setLocale(phone()) }))
}
