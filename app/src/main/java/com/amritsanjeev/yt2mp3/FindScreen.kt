package com.amritsanjeev.yt2mp3

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AUDIO_PERMISSION =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

/** The MP3s found on the phone, and which ones are ticked. */
class FindViewModel(app: Application) : AndroidViewModel(app) {
    var found by mutableStateOf<List<DeviceSong>?>(null)
        private set
    var scanning by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var selected by mutableStateOf<Set<DeviceSong>>(emptySet())
        private set
    /** File names already in the library, so those songs can be marked. */
    var inLibrary by mutableStateOf<Set<String>>(emptySet())
        private set

    val visible: List<DeviceSong>
        get() {
            val all = found.orEmpty()
            val q = query.trim()
            if (q.isEmpty()) return all
            return all.filter {
                it.title.contains(q, true) || it.fileName.contains(q, true) ||
                    it.artist?.contains(q, true) == true || it.folder.contains(q, true)
            }
        }

    fun scan() {
        if (scanning) return
        scanning = true
        viewModelScope.launch {
            val app = getApplication<Application>()
            val (songs, names) = withContext(Dispatchers.IO) {
                val songs = runCatching { findDeviceMp3s(app) }.getOrDefault(emptyList())
                songs to Library.get(app).songs().map { it.name }.toSet()
            }
            found = songs
            inLibrary = names
            selected = selected.filter { it in songs }.toSet()
            scanning = false
        }
    }

    fun toggle(song: DeviceSong) {
        selected = if (song in selected) selected - song else selected + song
    }

    fun selectAllVisible() {
        selected = selected + visible
    }

    fun clearSelection() {
        selected = emptySet()
    }
}

/** Finds MP3s elsewhere on the phone and copies the chosen ones into the library. */
@Composable
fun FindScreen(library: LibraryViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vm: FindViewModel = viewModel()
    var granted by androidx.compose.runtime.remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        if (it) vm.scan()
    }
    // The system file picker needs no permission, so it always works.
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        library.import(uris.map { it to displayName(context, it) }) { vm.scan() }
    }

    LaunchedEffect(granted) { if (granted && vm.found == null) vm.scan() }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { pickFiles.launch(arrayOf("audio/mpeg")) }) { Text("Pick files") }
            if (granted) {
                OutlinedButton(onClick = vm::scan, enabled = !vm.scanning) { Text("Scan again") }
            }
        }

        if (!granted) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("To list every MP3 on this phone, the app needs permission to read your music files.")
                Text(
                    "It only copies the songs you choose into its own folder. Pick files works without it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { askPermission.launch(AUDIO_PERMISSION) }) { Text("Allow access to music") }
            }
            return@Column
        }

        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = { Text("Search by title, artist, file or folder") },
            leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )

        val songs = vm.visible
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    vm.found == null -> ""
                    else -> "${songs.size} of ${vm.found.orEmpty().size} MP3s"
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            if (songs.isNotEmpty()) {
                androidx.compose.material3.TextButton(onClick = vm::selectAllVisible) { Text("Select all") }
            }
            if (vm.selected.isNotEmpty()) {
                androidx.compose.material3.TextButton(onClick = vm::clearSelection) { Text("Clear") }
            }
        }
        HorizontalDivider()

        Box(Modifier.weight(1f)) {
            when {
                vm.scanning && vm.found == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                songs.isEmpty() -> Text(
                    if (vm.found.isNullOrEmpty()) "No MP3s found on this phone." else "No MP3s match.",
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(songs, key = { it.uri.toString() }) { song ->
                        DeviceSongRow(
                            song = song,
                            checked = song in vm.selected,
                            inLibrary = song.fileName in vm.inLibrary,
                            onToggle = { vm.toggle(song) },
                        )
                    }
                }
            }
        }

        if (vm.selected.isNotEmpty()) {
            HorizontalDivider()
            Button(
                onClick = {
                    library.import(vm.selected.map { it.uri to it.fileName }) {
                        vm.clearSelection()
                        vm.scan()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                val n = vm.selected.size
                Text("Copy $n ${if (n == 1) "song" else "songs"} to library")
            }
        }
    }
}

@Composable
private fun DeviceSongRow(song: DeviceSong, checked: Boolean, inLibrary: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(
                song.artist,
                song.durationMs?.let { formatDuration(it / 1000) },
                song.folder.trimEnd('/').ifEmpty { null },
            )
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (inLibrary) {
            Text(
                "In library",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
