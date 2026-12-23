package com.lumenchord.pianoweave.ui.components.settings

import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.ui.theme.AppTheme

/** The app's language: the row in the settings, and the choice it opens. */
@Composable
fun LanguageSettings(activity: Activity, previewTheme: AppTheme) {
    var isChoosing by remember { mutableStateOf(false) }
    val chosen = AppLanguage.chosen
    LinkRow(
        icon = Icons.Default.Language,
        title = str(R.string.language_title),
        subtitle = chosen?.endonym ?: str(R.string.language_of_phone, AppLanguage.current.endonym),
        previewTheme = previewTheme,
        onClick = { isChoosing = true },
        trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
    )
    if (!isChoosing) return
    AlertDialog(
        onDismissRequest = { isChoosing = false },
        title = { Text(str(R.string.language_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                (listOf(null) + Language.entries).forEach { language ->
                    LanguageChoice(
                        // Each in its own words, so it is found by someone who can't read the language set now
                        name = language?.endonym ?: str(R.string.language_system),
                        detail = if (language == null) AppLanguage.ofPhone().endonym else null,
                        isSelected = language == chosen,
                        previewTheme = previewTheme
                    ) {
                        isChoosing = false
                        if (language != chosen) {
                            AppLanguage.choose(activity, language)
                            activity.recreate()
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { isChoosing = false }) { Text(str(R.string.common_close)) } }
    )
}

@Composable
private fun LanguageChoice(name: String, detail: String?, isSelected: Boolean, previewTheme: AppTheme, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = previewTheme.primaryColor),
            modifier = Modifier.padding(end = 12.dp)
        )
        Column {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
