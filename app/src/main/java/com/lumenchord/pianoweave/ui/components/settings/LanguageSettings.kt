package com.lumenchord.pianoweave.ui.components.settings

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.billing.APP_LOCALE
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.theme.AppTheme

/**
 * The app's language, a section of its own: its heading, the row, and the choice it opens. The row says the language in
 * its own words, so it is found by someone who can't read the one set now.
 */
@Composable
fun LanguageSettings(activity: Activity, previewTheme: AppTheme) {
    var isChoosing by remember { mutableStateOf(false) }
    val chosen = AppLanguage.chosen
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = str(R.string.language_title).uppercase(APP_LOCALE),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LinkRow(
            icon = Icons.Default.Language,
            iconDescription = str(R.string.language_title),
            title = AppLanguage.current.endonym,
            subtitle = if (chosen == null) str(R.string.language_system) else "",
            previewTheme = previewTheme,
            onClick = { isChoosing = true },
            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
        )
    }
    if (isChoosing) {
        LanguageDialog(chosen, previewTheme, onDismiss = { isChoosing = false }) { language ->
            isChoosing = false
            if (language != chosen) {
                AppLanguage.choose(activity, language)
                // The settings stay open over it (MainActivity saves that), now in the new language
                activity.recreate()
            }
        }
    }
}

/** The phone's language first, then all by name; a tap chooses. [chosen] null: the phone's. */
@Composable
internal fun LanguageDialog(chosen: Language?, previewTheme: AppTheme, onDismiss: () -> Unit, onChoose: (Language?) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        DialogSurface(
            light = previewTheme.primaryColor,
            modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogHeader(
                    title = str(R.string.language_title),
                    icon = Icons.Default.Language,
                    onClose = onDismiss,
                    titleColor = previewTheme.primaryColor
                )
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    LanguageChoice(str(R.string.language_system), AppLanguage.ofPhone().endonym, null, chosen == null, previewTheme) { onChoose(null) }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    Language.byName.forEach { language ->
                        LanguageChoice(language.endonym, language.nameIn(AppLanguage.current), language, language == chosen, previewTheme) { onChoose(language) }
                    }
                }
            }
        }
    }
}

/**
 * A language in its own words, so it is found by someone who can't read the one set now, and read aloud in them; under it
 * [detail], its name in the language set now.
 */
@Composable
private fun LanguageChoice(name: String, detail: String?, language: Language?, isSelected: Boolean, previewTheme: AppTheme, onSelect: () -> Unit) {
    val accent = previewTheme.primaryColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 50.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = LocalTextStyle.current.merge(TextStyle(localeList = language?.let { LocaleList(it.tag) })),
                fontSize = 15.sp,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface
            )
            if (detail != null) Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Its place is kept where there is none, so every name has the same room
        if (isSelected) Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        else Spacer(Modifier.size(20.dp))
    }
}
