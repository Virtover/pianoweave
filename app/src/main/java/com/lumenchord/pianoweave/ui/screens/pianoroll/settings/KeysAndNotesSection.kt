package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.lumenchord.pianoweave.sheet.ChartLyrics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.sheet.MusicPart
import com.lumenchord.pianoweave.ui.components.SettingToggleRow
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.screens.pianoroll.noteName
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.theme.goldLeaf
import com.lumenchord.pianoweave.ui.theme.onKeyButton
import com.lumenchord.pianoweave.ui.viewmodel.KeyboardRange
import com.lumenchord.pianoweave.ui.viewmodel.MusicAnswer
import com.lumenchord.pianoweave.ui.viewmodel.RollView
import com.lumenchord.pianoweave.R
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.ui.viewmodel.PIANO_HIGHEST
import com.lumenchord.pianoweave.ui.viewmodel.PIANO_LOWEST
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import androidx.annotation.StringRes
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * The song map's switch, under the loop it shows. Its subtitle carries the loop button's gesture, as the speed
 * menu carries the metronome's.
 */
@Composable
fun SongMapToggle(viewModel: PianoWeaveViewModel, context: Context) {
    SettingToggleRow(
        title = stringResource(R.string.roll_songmap),
        subtitle = stringResource(R.string.roll_songmap_help),
        checked = viewModel.isSongMapEnabled,
        onCheckedChange = { viewModel.setSongMapEnabled(context, it) },
        accent = LocalAppTheme.current.primaryColor
    )
}

/** One line for the Music & keyboard row, so the page needn't be opened to check it. */
@Composable
fun keysAndNotesSummary(viewModel: PianoWeaveViewModel): String = when (viewModel.rollView) {
    RollView.SHEET_MUSIC -> stringResource(R.string.view_sheet_music)
    RollView.CHORDS -> stringResource(R.string.view_chord_chart)
    RollView.FALLING_NOTES -> stringResource(if (viewModel.isNoteNamesEnabled) R.string.roll_keys_summary_names_on else R.string.roll_keys_summary_names_off, viewModel.keyboardRange.label)
}

/** [view]'s icon and short word in the switch, and the whole name a screen reader says. */
private class ViewFace(val icon: ImageVector, val word: Int, val name: Int)

private fun face(view: RollView): ViewFace = when (view) {
    RollView.FALLING_NOTES -> ViewFace(Icons.Outlined.Piano, R.string.view_notes_short, R.string.view_falling_notes)
    RollView.SHEET_MUSIC -> ViewFace(Icons.Outlined.MusicNote, R.string.view_score_short, R.string.view_sheet_music)
    RollView.CHORDS -> ViewFace(Icons.AutoMirrored.Outlined.Notes, R.string.view_chord_chart, R.string.view_chord_chart)
}

/**
 * The Music & keyboard page: the view first (falling notes, sheet music or chords), and under it, in one card, only
 * what that view has to set.
 */
@Composable
fun KeysAndNotesSection(viewModel: PianoWeaveViewModel, context: Context) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Setting(stringResource(R.string.view_setting_title), stringResource(R.string.view_setting_help)) {
            PillChoice(
                options = RollView.entries,
                selected = viewModel.rollView,
                label = { stringResource(face(it).word) },
                icon = { face(it).icon },
                description = { stringResource(face(it).name) },
                onSelect = { viewModel.setRollView(context, it) }
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            when (viewModel.rollView) {
                RollView.FALLING_NOTES -> NotesSettings(viewModel, context)
                RollView.SHEET_MUSIC -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val hasLyrics = viewModel.openSongMusic?.hasLyrics != false
                    if (hasLyrics) ChoiceSetting(ChartChoices.SHEET_LYRICS, listOf(false, true), viewModel.showLyricsInSheet, stringResource(R.string.lyrics_setting_help)) {
                        viewModel.setShowLyrics(context, RollView.SHEET_MUSIC, it)
                    } else NoLyricsYet()
                    if (hasLyrics && viewModel.showLyricsInSheet && viewModel.isSheetLyricsApproximate) ApproximateLyricsNote()
                    MusicVersionSetting(viewModel, MusicPart.SCORE)
                }
                RollView.CHORDS -> ChordsSettings(viewModel, context)
            }
        }
    }
}

/** A setting: its name, its choice, and, under it, a word of help. */
@Composable
internal fun Setting(title: String, help: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
        content()
        if (help != null) Text(help, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontSize = 12.sp, lineHeight = 16.sp)
    }
}

/** [choice] as a setting. */
@Composable
private fun <T> ChoiceSetting(choice: ChartChoice<T>, options: List<T>, selected: T, help: String? = null, onSelect: (T) -> Unit) =
    Setting(stringResource(choice.title), help) {
        PillChoice(options, selected, label = { stringResource(choice.label(it)) }, description = { stringResource(choice.spoken(it)) }, onSelect = onSelect)
    }

/** Instead of the lyrics' choice for a song that has none. */
@Composable
private fun NoLyricsYet() = Setting(stringResource(R.string.lyrics_setting), stringResource(R.string.lyrics_none_yet)) { }

/** Beside the switch of a sheet music's lyrics that couldn't be matched to its notes. */
@Composable
internal fun ApproximateLyricsNote() =
    Text(stringResource(R.string.lyrics_approximate), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontSize = 12.sp, lineHeight = 16.sp)

/** The chords' settings, with what they make of a few lines shown above them. */
@Composable
private fun ChordsSettings(viewModel: PianoWeaveViewModel, context: Context) {
    // Only what changes something in the open song; without one, everything
    val song = viewModel.openSongMusic
    val isMetered = song?.isMetered != false
    val hasLyrics = song?.hasLyrics != false
    val lyrics = ChartLyrics.of(viewModel.showLyricsInChords, viewModel.chordPosition, isMetered)
    ChordChartPreview(if (hasLyrics) lyrics else ChartLyrics.OFF, viewModel.isChordChartSimple)
    if (hasLyrics) ChoiceSetting(ChartChoices.LYRICS, ChartLyrics.choices(isMetered), lyrics) { viewModel.setChartLyrics(context, it, isMetered) }
    else NoLyricsYet()
    ChoiceSetting(ChartChoices.NAMES, listOf(false, true), viewModel.isChordChartSimple) { viewModel.setChordChartSimple(context, it) }
    if (song?.hasRepeats != false) ChoiceSetting(ChartChoices.REPEATS, listOf(false, true), viewModel.isChordChartFoldingRepeats, stringResource(R.string.chords_repeats_help)) {
        viewModel.setChordChartFoldingRepeats(context, it)
    }
    MusicVersionSetting(viewModel, MusicPart.CHART)
}

/** The open song's version of [part], only where there is another: the newer one to use, or the one before to go back to. */
@Composable
private fun MusicVersionSetting(viewModel: PianoWeaveViewModel, part: MusicPart) {
    val song = viewModel.openSongMusic ?: return
    val isNewer = part in song.updates.available
    val isUndoable = part in song.updates.undoable
    if (!isNewer && !isUndoable) return
    val isChords = part == MusicPart.CHART
    Setting(stringResource(R.string.music_version), stringResource(R.string.music_version_help)) {
        if (isNewer) VersionButton(stringResource(if (isChords) R.string.music_version_chords_refresh else R.string.music_version_score_refresh), Icons.Default.Refresh) { song.answer(MusicAnswer.UPDATE, setOf(part)) }
        if (isUndoable) VersionButton(stringResource(if (isChords) R.string.music_version_chords_back else R.string.music_version_score_back), Icons.AutoMirrored.Filled.Undo) { song.answer(MusicAnswer.UNDO, setOf(part)) }
    }
}

@Composable
private fun VersionButton(text: String, icon: ImageVector, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    Text(text, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 18.sp)
}

/** The falling notes' settings: which keys are shown, and names on the notes and keys. */
@Composable
private fun NotesSettings(viewModel: PianoWeaveViewModel, context: Context) {
    val theme = LocalAppTheme.current
    Setting(stringResource(R.string.roll_keyboard), stringResource(rangeHelp(viewModel.keyboardRange))) {
        PillChoice(
            options = KeyboardRange.entries,
            selected = viewModel.keyboardRange,
            label = { it.label },
            onSelect = { viewModel.setKeyboardRange(context, it) }
        )
    }

    AnimatedVisibility(
        visible = viewModel.keyboardRange == KeyboardRange.Custom,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        // Dragged locally, saved when let go, so the roll doesn't redraw its keyboard on every step
        var range by remember(viewModel.customRangeLow, viewModel.customRangeHigh) {
            mutableStateOf(viewModel.customRangeLow.toFloat()..viewModel.customRangeHigh.toFloat())
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RangeSlider(
                value = range,
                onValueChange = { range = it },
                onValueChangeFinished = {
                    viewModel.setCustomRange(context, range.start.toInt(), range.endInclusive.toInt())
                },
                valueRange = PIANO_LOWEST.toFloat()..PIANO_HIGHEST.toFloat(),
                steps = PIANO_HIGHEST - PIANO_LOWEST - 1,
                colors = SliderDefaults.colors(
                    thumbColor = theme.primaryColor,
                    activeTrackColor = theme.primaryColor,
                    inactiveTrackColor = MaterialTheme.colorScheme.tertiaryContainer,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.roll_range_from, noteName(range.start.toInt())), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.roll_range_to, noteName(range.endInclusive.toInt())), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    SettingToggleRow(
        title = stringResource(R.string.roll_note_names),
        subtitle = stringResource(R.string.roll_note_names_help),
        checked = viewModel.isNoteNamesEnabled,
        onCheckedChange = { viewModel.setNoteNamesEnabled(context, it) },
        accent = theme.primaryColor
    )
}

@StringRes
private fun rangeHelp(range: KeyboardRange): Int = when (range) {
    KeyboardRange.All -> R.string.roll_range_help_all
    KeyboardRange.Song -> R.string.roll_range_help_song
    KeyboardRange.Follow -> R.string.roll_range_help_follow
    KeyboardRange.Custom -> R.string.roll_range_help_custom
}

/** A few choices as a recessed well with the chosen one lifted, like Link / File / Mic. */
@Composable
internal fun <T> PillChoice(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    /** Beside the label; and what a screen reader says instead of it. */
    icon: ((T) -> ImageVector)? = null,
    description: (@Composable (T) -> String)? = null,
    onSelect: (T) -> Unit
) {
    val theme = LocalAppTheme.current
    val well = if (theme.isLight) MaterialTheme.colorScheme.tertiaryContainer else Color.Black.copy(alpha = 0.28f)
    // One size for every label, on one line: smaller icons before smaller words, and words never below 11 sp
    val labels = options.map { label(it) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = LocalTextStyle.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val (labelSize, isTight) = remember(labels, maxWidth, density, style, icon != null) {
        val segment = (maxWidth - 6.dp - 3.dp * (options.size - 1)) / options.size - 12.dp
        fun fits(size: Float, beside: Dp) = labels.all {
            with(density) { measurer.measure(it, style.copy(fontSize = size.sp, fontWeight = FontWeight.Bold), maxLines = 1).size.width.toDp() } + beside <= segment
        }
        val sizes = listOf(13f, 12.5f, 12f, 11.5f, 11f)
        val roomy = if (icon == null) 0.dp else 22.dp
        val tight = if (icon == null) 0.dp else 18.dp
        sizes.take(3).firstOrNull { fits(it, roomy) }?.let { it to false }
            ?: sizes.firstOrNull { fits(it, tight) }?.let { it to true }
            ?: (null to true)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .height(IntrinsicSize.Min)
            .clip(PillShape)
            .background(well, PillShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), PillShape)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (isSelected) Modifier.goldLeaf(theme) else Modifier)
                    .clip(PillShape)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option) }),
                contentAlignment = Alignment.Center
            ) {
                val color = if (isSelected) theme.onKeyButton else MaterialTheme.colorScheme.onSurfaceVariant
                val spoken = description?.invoke(option)
                Row(
                    modifier = if (spoken == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = spoken },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (isTight) 4.dp else 6.dp)
                ) {
                icon?.let { Icon(it(option), contentDescription = null, tint = color, modifier = Modifier.size(if (isTight) 14.dp else 16.dp)) }
                Text(
                    text = label(option),
                    modifier = Modifier.padding(vertical = 4.dp),
                    fontSize = (labelSize ?: 13f).sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = color,
                    // In large type, where one line has no room, a second line instead of a cut word
                    maxLines = if (labelSize != null) 1 else 2,
                    softWrap = labelSize == null,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = if (labelSize != null) null else wholeWords(13.sp)
                )
                }
            }
        }
    }
    }
}
