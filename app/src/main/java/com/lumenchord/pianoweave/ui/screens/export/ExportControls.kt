package com.lumenchord.pianoweave.ui.screens.export

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.theme.goldLeaf
import com.lumenchord.pianoweave.ui.theme.onKeyButton
import com.lumenchord.pianoweave.ui.viewmodel.transpositionWords

// The export screen's small controls: as wide as their words, a row of them under the page. Each is touched on 48 dp
// and drawn a little lower.
private val TOUCH = 48.dp
private val INSET = 4.dp

@Composable
private fun well(): Color = LocalAppTheme.current.let { if (it.isLight) MaterialTheme.colorScheme.tertiaryContainer else Color.Black.copy(alpha = 0.28f) }

@Composable
private fun outline(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

/** A choice of a few words; [title] is said before it, [spoken] instead of a short [label]. */
@Composable
internal fun <T> Segments(
    options: List<T>,
    selected: T,
    title: String,
    isEnabled: Boolean = true,
    label: @Composable (T) -> String,
    spoken: @Composable (T) -> String = label,
    onSelect: (T) -> Unit
) {
    val theme = LocalAppTheme.current
    Row(
        Modifier
            .alpha(if (isEnabled) 1f else 0.45f)
            .selectableGroup()
            .semantics { contentDescription = title },
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((index, option) in options.withIndex()) {
            val isSelected = option == selected
            val name = spoken(option)
            Box(
                Modifier
                    .heightIn(min = TOUCH)
                    .selectable(isSelected, enabled = isEnabled, role = Role.RadioButton) { onSelect(option) }
                    .semantics { contentDescription = name }
                    .padding(vertical = INSET)
                    .background(well(), PillShape.ends(index == 0, index == options.lastIndex))
                    .padding(3.dp)
                    .then(if (isSelected) Modifier.goldLeaf(theme, glowStrength = 0.4f) else Modifier)
                    .clip(PillShape)
                    .heightIn(min = 34.dp)
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label(option), Modifier.clearAndSetSemantics { }, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) theme.onKeyButton else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun RoundedCornerShape.ends(first: Boolean, last: Boolean): RoundedCornerShape {
    val none = CornerSize(0.dp)
    return copy(topStart = if (first) topStart else none, bottomStart = if (first) bottomStart else none, topEnd = if (last) topEnd else none, bottomEnd = if (last) bottomEnd else none)
}

/** Something to have or not: ticked and lit while it is had. */
@Composable
internal fun ToggleChip(label: String, isOn: Boolean, spoken: String = label, onChange: (Boolean) -> Unit) {
    val theme = LocalAppTheme.current
    val ink = if (isOn) theme.onKeyButton else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .heightIn(min = TOUCH)
            .toggleable(isOn, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = spoken }
            .padding(vertical = INSET)
            .then(if (isOn) Modifier.goldLeaf(theme, glowStrength = 0.4f) else Modifier.background(well(), PillShape))
            .clip(PillShape)
            .border(1.dp, if (isOn) Color.Transparent else outline(), PillShape)
            .heightIn(min = 40.dp)
            .padding(start = 9.dp, end = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // The tick's room is kept, so the row doesn't move
        Icon(Icons.Default.Check, null, Modifier.size(15.dp).alpha(if (isOn) 1f else 0.25f), tint = ink)
        Text(label, Modifier.clearAndSetSemantics { }, fontSize = 13.sp, fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium, color = ink, maxLines = 1, softWrap = false)
    }
}

/** The key the music is written in, a semitone down or up at a time, up to [most]; a tap on the number goes back to the song's own. [key] is said with it. */
@Composable
internal fun TransposeStepper(semitones: Int, most: Int, key: String, onChange: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    @Composable
    fun Step(icon: ImageVector, name: Int, to: Int) = IconButton(onClick = { onChange(to) }, enabled = to in -most..most, modifier = Modifier.size(TOUCH)) {
        Icon(icon, stringResource(name), Modifier.size(18.dp), tint = ink.copy(alpha = if (to in -most..most) 1f else 0.3f))
    }
    val title = stringResource(R.string.export_transpose)
    val back = stringResource(R.string.export_key_back)
    val said = "$title: ${if (semitones == 0) stringResource(R.string.export_key_original) else transpositionWords(semitones)}, $key"
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().padding(vertical = INSET).background(well(), PillShape).border(1.dp, outline(), PillShape))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Step(Icons.Default.Remove, R.string.export_transpose_down, semitones - 1)
            Box(
                Modifier
                    .heightIn(min = TOUCH)
                    .widthIn(min = 30.dp)
                    .then(if (semitones == 0) Modifier else Modifier.clickable { onChange(0) })
                    .clearAndSetSemantics {
                        contentDescription = said
                        liveRegion = LiveRegionMode.Polite
                        if (semitones != 0) onClick(back) { onChange(0); true }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (semitones > 0) "+$semitones" else if (semitones < 0) "\u2212${-semitones}" else "0", color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
            }
            Step(Icons.Default.Add, R.string.export_transpose_up, semitones + 1)
        }
    }
}
