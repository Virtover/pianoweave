package com.lumenchord.pianoweave.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.ui.theme.AppThemeManager
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme

/** The songs on this iPhone, a way to add more, and the theme. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    songs: List<StoredSong>,
    messages: SnackbarHostState,
    onOpen: (StoredSong) -> Unit,
    onImport: () -> Unit,
    onDelete: (StoredSong) -> Unit,
    themeId: String,
    onTheme: (String) -> Unit
) {
    val theme = LocalAppTheme.current
    var deleting by remember { mutableStateOf<StoredSong?>(null) }
    var choosingTheme by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = theme.palette.background,
        snackbarHost = { SnackbarHost(messages) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Piano Weave",
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Light,
                        color = theme.primaryColor
                    )
                },
                actions = {
                    IconButton(onClick = { choosingTheme = true }) {
                        Icon(Icons.Outlined.Palette, contentDescription = "Theme", tint = theme.palette.text)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = theme.palette.background)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onImport,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add MIDI") },
                containerColor = theme.primaryColor,
                contentColor = if (theme.isLightAccent) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        if (songs.isEmpty()) {
            EmptyLibrary(Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(songs, key = { it.path }) { song ->
                    SongRow(song, onOpen = { onOpen(song) }, onDelete = { deleting = song })
                }
            }
        }
    }

    deleting?.let { song ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${song.title}”?") },
            text = { Text("The song is removed from this iPhone.") },
            confirmButton = {
                TextButton(onClick = { onDelete(song); deleting = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }

    if (choosingTheme) {
        AlertDialog(
            onDismissRequest = { choosingTheme = false },
            title = { Text("Theme") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(AppThemeManager.themes, key = { it.id }) { option ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { onTheme(option.id); choosingTheme = false }
                                .background(if (option.id == themeId) option.primaryColor.copy(alpha = 0.15f) else androidx.compose.ui.graphics.Color.Transparent)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(option.primaryColor))
                            Spacer(Modifier.width(14.dp))
                            Text(option.name, color = theme.palette.text)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosingTheme = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun SongRow(song: StoredSong, onOpen: () -> Unit, onDelete: () -> Unit) {
    val theme = LocalAppTheme.current
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        color = theme.palette.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(theme.primaryColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = theme.primaryColor)
            }
            Spacer(Modifier.width(14.dp))
            Text(
                song.title,
                modifier = Modifier.weight(1f),
                color = theme.palette.text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = theme.palette.muted)
            }
        }
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier) {
    val theme = LocalAppTheme.current
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = theme.primaryColor, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            "No songs yet",
            style = MaterialTheme.typography.headlineSmall,
            color = theme.palette.text
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Add a MIDI file with the button below, or open one in Piano Weave from Files, AirDrop or Mail. " +
                "Songs from the Android app's library play here too, with their difficulty levels.",
            textAlign = TextAlign.Center,
            color = theme.palette.muted
        )
    }
}
