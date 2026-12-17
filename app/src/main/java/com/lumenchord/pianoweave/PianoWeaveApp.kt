package com.lumenchord.pianoweave

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import android.text.format.DateFormat
import com.lumenchord.pianoweave.billing.APP_LOCALE
import java.util.Locale

/** The app's process; only keeps what the app writes in its own language ([AppLanguage]). */
class PianoWeaveApp : Application() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.createConfigurationContext(AppLanguage.override()))

    override fun onCreate() {
        super.onCreate()
        AppLanguage.formatInIt()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The system has just set it to the phone's again
        AppLanguage.formatInIt()
    }
}

/**
 * The app speaks English only for now ([APP_LOCALE]), so what it writes beside its words, plurals, numbers, dates, is
 * English too, whatever the phone's language: no "16 gru 2026" or other digits in an English line. The phone's languages
 * stay behind it (for how names and lyrics in them are drawn). What goes by the phone's own language or region (the
 * currency, the clock, announcements) asks [phone]: the process's default is the app's once a screen is open.
 */
object AppLanguage {
    /** For a context: its resources in the app's language, all else as the phone has it. */
    fun override() = Configuration().apply {
        setLocales(LocaleList(*(listOf(APP_LOCALE) + phones().filter { it != APP_LOCALE }).toTypedArray()))
    }

    private fun phones(): List<Locale> = Resources.getSystem().configuration.locales.let { all -> (0 until all.size()).map(all::get) }

    /** The language and region the phone is set to. */
    fun phone(): Locale = runCatching { phones().firstOrNull() }.getOrNull() ?: Locale.getDefault()

    /** `"%d".format`, number and date formats without a locale of their own. */
    fun formatInIt() = Locale.setDefault(Locale.Category.FORMAT, APP_LOCALE)

    /** The phone's own 12 or 24-hour clock: a habit, not a language. Where the user never chose, as their language has it. */
    fun is24Hour(context: Context): Boolean =
        DateFormat.is24HourFormat(context.createConfigurationContext(Configuration().apply { setLocale(phone()) }))
}
