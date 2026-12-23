package com.lumenchord.pianoweave.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.platform.app.InstrumentationRegistry
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.AppText
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.PianoWeaveApp
import com.lumenchord.pianoweave.ResourceText
import org.junit.rules.ExternalResource

/** The app's words in one language while a test runs, whatever the phone's language and the one chosen; no setting changes. */
class AppSpeaks(private val first: Language = Language.ENGLISH) : ExternalResource() {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as PianoWeaveApp

    /** A context whose resources are in the language spoken. */
    lateinit var context: Context
        private set

    fun speak(language: Language) {
        AppLanguage.current = language
        context = app.createConfigurationContext(AppLanguage.override())
        AppText.source = ResourceText(context.resources)
        AppLanguage.formatInIt()
    }

    override fun before() = speak(first)

    override fun after() = app.applyLanguage()

    /** For `stringResource`, which reads the screen's own context: the test's activity is in the phone's language. */
    @Composable
    fun Words(content: @Composable () -> Unit) = CompositionLocalProvider(LocalContext provides context, content = content)
}

/** The row of the language list that starts with [name]; another may have it as its second line. */
fun languageRow(name: String) = SemanticsMatcher("the choice \"$name\"") {
    SemanticsProperties.Selected in it.config && it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == name
}
