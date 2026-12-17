package com.lumenchord.pianoweave

import com.lumenchord.pianoweave.billing.formatMoney
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Locale

/** The app speaks English only for now: a translation is a decision, not something that comes with a change. */
class OneLanguageTest {
    @Test
    fun `no folder of translated resources`() {
        val language = Regex("values-(b\\+.+|[a-z]{2,3}(-r[A-Z]{2})?)")
        val found = File("src").walkTopDown().filter { it.isDirectory && it.parentFile?.name == "res" && language.matches(it.name) && it.name != "values-car" }.map { it.path }.toList()
        assertEquals("Remove this test once the app is to be translated whole", emptyList<String>(), found)
    }

    @Test
    fun `numbers beside English words are English on a phone of any language`() {
        val phone = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            assertEquals("1,234.50 PLN", formatMoney(1_234_500_000, "PLN"))
            AppLanguage.formatInIt()
            assertEquals("1.5 MB, 1,000", "%.1f MB, %,d".format(1.5, 1000))
            assertEquals("the phone's own stays, for its region and announcements", "PL", Locale.getDefault().country)
        } finally {
            Locale.setDefault(phone)
        }
    }
}
