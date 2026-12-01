package com.amritsanjeev.yt2mp3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The songs in the library or one playlist; tap a song to play it. */
@Composable
fun LibraryScreen(vm: LibraryViewModel, onFind: () -> Unit, modifier: Modifier = Modifier) {
    // Pick up downloads and imports made since the screen was last shown.
    LaunchedEffect(Unit) { vm.refresh() }

    var naming by remember { mutableStateOf<NameRequest?>(null) }
    var addingSong by remember { mutableStateOf<Song?>(null) }
    var deleting by remember { mutableStateOf<Song?>(null) }
    var deletingPlaylist by remember { mutableStateOf<String?>(null) }

    Column(modifier.fillMaxSize()) {
        PlaylistBar(
            vm = vm,
            onNew = { naming = NameRequest.New(addAfter = null) },
            onRename = { naming = NameRequest.Rename(it) },
            onDelete = { deletingPlaylist = it },
        )
        HorizontalDivider()

        val songs = vm.visibleSongs
        when {
            vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            songs.isEmpty() -> EmptyLibrary(vm.openPlaylist, onFind)
            else -> LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(songs, key = { _, s -> s.name }) { index, song ->
                    SongRow(
                        song = song,
                        playing = song.name == vm.currentSong,
                        playlist = vm.openPlaylist,
                        onPlay = { vm.play(songs, index) },
                        onAddToPlaylist = { addingSong = song },
                        onRemoveFromPlaylist = { vm.openPlaylist?.let { vm.removeFromPlaylist(it, song) } },
                        onDelete = { deleting = song },
                    )
                }
            }
        }
    }

    addingSong?.let { song ->
        PickPlaylistDialog(
            playlists = vm.playlists.map { it.name },
            onPick = {
                vm.addToPlaylist(it, song)
                addingSong = null
            },
            onNew = {
                naming = NameRequest.New(addAfter = song)
                addingSong = null
            },
            onDismiss = { addingSong = null },
        )
    }

    naming?.let { request ->
        NameDialog(
            title = if (request is NameRequest.Rename) "Rename playlist" else "New playlist",
            initial = (request as? NameRequest.Rename)?.old.orEmpty(),
            onConfirm = { name ->
                val ok = when (request) {
                    is NameRequest.Rename -> vm.renamePlaylist(request.old, name)
                    is NameRequest.New -> vm.createPlaylist(name).also { ok ->
                        if (ok) request.addAfter?.let { vm.addToPlaylist(name.trim(), it) }
                    }
                }
                if (ok) naming = null
                ok
            },
            onDismiss = { naming = null },
        )
    }

    deleting?.let { song ->
        ConfirmDialog(
            title = "Delete song?",
            text = "\"${song.title}\" will be deleted from your phone and removed from every playlist.",
            confirm = "Delete",
            onConfirm = {
                vm.deleteSong(song)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }

    deletingPlaylist?.let { name ->
        ConfirmDialog(
            title = "Delete playlist?",
            text = "\"$name\" will be deleted. Its songs stay in your library.",
            confirm = "Delete",
            onConfirm = {
                vm.deletePlaylist(name)
                deletingPlaylist = null
            },
            onDismiss = { deletingPlaylist = null },
        )
    }
}

private sealed interface NameRequest {
    /** [addAfter] is a song to add to the new playlist once it's made. */
    data class New(val addAfter: Song?) : NameRequest
    data class Rename(val old: String) : NameRequest
}

@Composable
private fun PlaylistBar(
    vm: LibraryViewModel,
    onNew: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            FilterChip(
                selected = vm.openPlaylist == null,
                onClick = { vm.open(null) },
                label = { Text("All songs (${vm.songs.size})") },
            )
            for (p in vm.playlists) {
                FilterChip(
                    selected = vm.openPlaylist == p.name,
                    onClick = { vm.open(p.name) },
                    label = { Text("${p.name} (${p.songs.size})") },
                    leadingIcon = { Icon(AppIcons.Playlist, contentDescription = null) },
                )
            }
            TextButton(onClick = onNew) {
                Icon(AppIcons.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("New playlist")
            }
        }
        vm.openPlaylist?.let { name ->
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(AppIcons.More, contentDescription = "Playlist options")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Rename playlist") }, onClick = { menu = false; onRename(name) })
                    DropdownMenuItem(text = { Text("Delete playlist") }, onClick = { menu = false; onDelete(name) })
                }
            }
        }
    }
}

@Composable
private fun SongRow(
    song: Song,
    playing: Boolean,
    playlist: String?,
    onPlay: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (playing) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onPlay)
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        CoverArt(song.file, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal,
            )
            val details = listOfNotNull(song.artist, song.durationMs?.let { formatDuration(it / 1000) })
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(AppIcons.More, contentDescription = "Song options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Add to playlist") }, onClick = { menu = false; onAddToPlaylist() })
                if (playlist != null) {
                    DropdownMenuItem(
                        text = { Text("Remove from $playlist") },
                        onClick = { menu = false; onRemoveFromPlaylist() },
                    )
                }
                DropdownMenuItem(text = { Text("Delete from phone") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

@Composable
private fun EmptyLibrary(playlist: String?, onFind: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (playlist != null) {
            Text("\"$playlist\" is empty.", style = MaterialTheme.typography.titleMedium)
            Text("Open All songs and use a song's menu to add it here.")
        } else {
            Text("No songs yet.", style = MaterialTheme.typography.titleMedium)
            Text("Download one, or copy MP3s that are already on your phone.")
            TextButton(onClick = onFind) { Text("Find MP3s on this phone") }
        }
    }
}

@Composable
private fun PickPlaylistDialog(
    playlists: List<String>,
    onPick: (String) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            Column {
                if (playlists.isEmpty()) Text("You have no playlists yet.")
                for (name in playlists) {
                    Text(
                        name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(name) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onNew) { Text("New playlist") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Asks for a playlist name; [onConfirm] returns false if the name is taken. */
@Composable
private fun NameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = false },
                singleLine = true,
                label = { Text("Name") },
                isError = error,
                supportingText = { if (error) Text("Enter a name that isn't already used.") },
            )
        },
        confirmButton = {
            TextButton(onClick = { if (!onConfirm(name)) error = true }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
