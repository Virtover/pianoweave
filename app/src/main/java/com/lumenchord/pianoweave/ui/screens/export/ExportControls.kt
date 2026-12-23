package com.lumenchord.pianoweave.ui.screens.export

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.ChartChoice
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.theme.goldLeaf
import com.lumenchord.pianoweave.ui.theme.onKeyButton
import com.lumenchord.pianoweave.ui.viewmodel.transpositionWords

// The export screen's controls: the settings' choices ([PillChoice]) as wide as their words need, several to a row. Each
// is touched on 48 dp and drawn a little lower.
private val TOUCH = 48.dp
private val INSET = 4.dp

/** The recessed well a control stands in. */
@Composable
private fun Modifier.well(): Modifier {
    val color = LocalAppTheme.current.let { if (it.isLight) MaterialTheme.colorScheme.tertiaryContainer else Color.Black.copy(alpha = 0.28f) }
    return padding(vertical = INSET).background(color, PillShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), PillShape)
}

/**
 * [content] in rows, as many to a row as fit at their own width, [gap] apart; every row is filled, each taking the same
 * share of what is left, so the rows' sides line up and no label is cut.
 */
@Composable
internal fun JustifiedRows(modifier: Modifier, gap: Dp, content: @Composable () -> Unit) = Layout(content, modifier) { children, room ->
    val between = gap.roundToPx()
    val rows = ArrayList<MutableList<Pair<Measurable, Int>>>()
    var used = 0
    for (child in children) {
        val wide = child.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(room.maxWidth)
        if (rows.isEmpty() || used + between + wide > room.maxWidth) { rows.add(ArrayList()); used = wide } else used += between + wide
        rows.last().add(child to wide)
    }
    // Asked how wide it would like to be: one row of them
    val width = if (room.hasBoundedWidth) room.maxWidth else used
    val placed = rows.map { row ->
        val spare = width - row.sumOf { it.second } - between * (row.size - 1)
        row.mapIndexed { i, (child, wide) -> child.measure(Constraints.fixedWidth(wide + spare * (i + 1) / row.size - spare * i / row.size)) }
    }
    layout(width, placed.sumOf { row -> row.maxOf { it.height } }) {
        var y = 0
        for (row in placed) {
            val high = row.maxOf { it.height }
            var x = 0
            for (item in row) { item.place(x, y + (high - item.height) / 2); x += item.width + between }
            y += high
        }
    }
}

/** [choice]'s [options] in a well, after its title. */
@Composable
internal fun <T> Segments(options: List<T>, selected: T, choice: ChartChoice<T>, onSelect: (T) -> Unit) {
    val theme = LocalAppTheme.current
    val title = stringResource(choice.title)
    Box(propagateMinConstraints = true, modifier = Modifier.selectableGroup().semantics { contentDescription = title }) {
        Box(Modifier.matchParentSize().well())
        Row(Modifier.padding(end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.widthIn(max = 96.dp).padding(start = 11.dp, end = 5.dp).clearAndSetSemantics { }, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2)
        JustifiedRows(Modifier.weight(1f), gap = 2.dp) {
            for (option in options) {
                val isSelected = option == selected
                val name = stringResource(choice.spoken(option))
                Box(
                    Modifier
                        .heightIn(min = TOUCH)
                        .selectable(isSelected, interactionSource = null, indication = null, role = Role.RadioButton) { onSelect(option) }
                        .semantics { contentDescription = name }
                        .padding(vertical = INSET + 3.dp)
                        .then(if (isSelected) Modifier.goldLeaf(theme) else Modifier)
                        .clip(PillShape)
                        .heightIn(min = 34.dp)
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(choice.label(option)), Modifier.clearAndSetSemantics { }, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) theme.onKeyButton else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
        }
        }
    }
}

/**
 * The key the music is written in ([key], [spokenKey] as said), a semitone down or up at a time, up to [most]; a tap on it
 * goes back to the song's own.
 */
@Composable
internal fun TransposeStepper(semitones: Int, most: Int, key: String, spokenKey: String, onChange: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    @Composable
    fun Step(icon: ImageVector, name: Int, to: Int) = Box(
        Modifier.size(TOUCH).clip(PillShape).clickable(enabled = to in -most..most, role = Role.Button) { onChange(to) }, contentAlignment = Alignment.Center
    ) {
        Icon(icon, stringResource(name), Modifier.size(18.dp), tint = ink.copy(alpha = if (to in -most..most) 1f else 0.3f))
    }
    val back = stringResource(R.string.export_key_back)
    val said = "${stringResource(R.string.export_transpose)}: ${if (semitones == 0) stringResource(R.string.export_key_original) else transpositionWords(semitones)}, $spokenKey"
    Box(propagateMinConstraints = true) {
        Box(Modifier.matchParentSize().well())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Step(Icons.Default.Remove, R.string.export_transpose_down, semitones - 1)
            Column(
                Modifier
                    .heightIn(min = TOUCH)
                    .widthIn(min = 38.dp)
                    .then(if (semitones == 0) Modifier else Modifier.clip(PillShape).clickable { onChange(0) })
                    .clearAndSetSemantics {
                        contentDescription = said
                        liveRegion = LiveRegionMode.Polite
                        if (semitones != 0) onClick(back) { onChange(0); true }
                    },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text(key, color = ink, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Text(if (semitones > 0) "+$semitones" else if (semitones < 0) "\u2212${-semitones}" else stringResource(R.string.export_key_label),
                    color = ink, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false)
            }
            Step(Icons.Default.Add, R.string.export_transpose_up, semitones + 1)
        }
    }
}
