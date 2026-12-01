package com.amritsanjeev.yt2mp3

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The library's songs and playlists, and the player that plays them. */
class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val library = Library.get(app)
    private val store = PlaylistStore(File(app.filesDir, "playlists.json"))

    var songs by mutableStateOf<List<Song>>(emptyList())
        private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    /** null shows every song; otherwise the name of the open playlist. */
    var openPlaylist by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    // What the player is doing, for the now-playing bar.
    var currentSong by mutableStateOf<String?>(null)
        private set
    var currentTitle by mutableStateOf<String?>(null)
        private set
    var currentArtist by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var hasNext by mutableStateOf(false)
        private set
    var hasPrevious by mutableStateOf(false)
        private set
    var durationMs by mutableStateOf(0L)
        private set

    private var controller: MediaController? = null
    private val saveDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = syncPlayer()
    }

    init {
        refresh()
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            controller = runCatching { future.get() }.getOrNull()?.also {
                it.addListener(listener)
                syncPlayer()
            }
        }, ContextCompat.getMainExecutor(app))
    }

    /** Songs in the open playlist, or the whole library. */
    val visibleSongs: List<Song>
        get() {
            val name = openPlaylist ?: return songs
            val byName = songs.associateBy { it.name }
            return playlists.find { it.name == name }?.songs?.mapNotNull(byName::get).orEmpty()
        }

    fun refresh() {
        viewModelScope.launch {
            val (found, lists) = withContext(Dispatchers.IO) {
                val found = library.songs()
                // Forget playlist entries whose files were deleted outside the app.
                val lists = store.load().keepingOnly(found.map { it.name }.toSet())
                found to lists
            }
            songs = found
            playlists = lists
            if (openPlaylist != null && lists.none { it.name == openPlaylist }) openPlaylist = null
            loading = false
        }
    }

    fun open(playlist: String?) {
        openPlaylist = playlist
    }

    // Playlists

    private fun editPlaylists(edit: (List<Playlist>) -> List<Playlist>) {
        val updated = edit(playlists)
        if (updated == playlists) return
        playlists = updated
        // One writer at a time, in order, so the file always ends with the latest edit.
        viewModelScope.launch(saveDispatcher) { store.save(updated) }
    }

    /** Returns false if the name is empty or already used. */
    fun createPlaylist(name: String): Boolean {
        val before = playlists
        editPlaylists { it.withPlaylist(name) }
        return playlists != before
    }

    fun renamePlaylist(old: String, new: String): Boolean {
        val before = playlists
        editPlaylists { it.renamed(old, new) }
        if (playlists == before) return false
        if (openPlaylist == old) openPlaylist = new.trim()
        return true
    }

    fun deletePlaylist(name: String) {
        editPlaylists { it.without(name) }
        if (openPlaylist == name) openPlaylist = null
    }

    fun addToPlaylist(playlist: String, song: Song) {
        editPlaylists { it.withSong(playlist, song.name) }
        message = "Added to $playlist"
    }

    fun removeFromPlaylist(playlist: String, song: Song) =
        editPlaylists { it.withoutSong(playlist, song.name) }

    /** Deletes the MP3 file itself, and takes it out of every playlist. */
    fun deleteSong(song: Song) {
        controller?.let { c ->
            for (i in c.mediaItemCount - 1 downTo 0) {
                if (c.getMediaItemAt(i).mediaId == song.name) c.removeMediaItem(i)
            }
        }
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) { library.delete(song) }
            if (deleted) {
                songs = songs - song
                editPlaylists { it.forgetting(song.name) }
            } else {
                message = "Couldn't delete ${song.title}"
            }
        }
    }

    // Player

    /** Plays [list] from [index], then the songs after it. */
    fun play(list: List<Song>, index: Int) {
        val c = controller ?: return
        val items = list.map { song ->
            MediaItem.Builder()
                .setMediaId(song.name)
                .setUri(Uri.fromFile(song.file))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist(song.artist)
                        .build(),
                )
                .build()
        }
        c.setMediaItems(items, index, 0)
        c.prepare()
        c.play()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() = controller?.seekToNextMediaItem()
    fun previous() = controller?.seekToPrevious()
    fun seekTo(ms: Long) = controller?.seekTo(ms)
    fun positionMs(): Long = controller?.currentPosition ?: 0L

    private fun syncPlayer() {
        val c = controller ?: return
        val item = c.currentMediaItem
        currentSong = item?.mediaId
        currentTitle = item?.mediaMetadata?.title?.toString()
        currentArtist = item?.mediaMetadata?.artist?.toString()
        isPlaying = c.isPlaying
        hasNext = c.hasNextMediaItem()
        hasPrevious = item != null
        durationMs = c.duration.takeIf { it > 0 } ?: 0L
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    // Importing

    /** Copies picked or found MP3s into the library. */
    fun import(items: List<Pair<Uri, String>>, onDone: (Int) -> Unit = {}) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val failures = withContext(Dispatchers.IO) {
                items.mapNotNull { (uri, name) ->
                    runCatching { library.import(app, uri, name) }.exceptionOrNull()?.let { name }
                }
            }
            val copied = items.size - failures.size
            message = when {
                failures.isEmpty() -> "Copied $copied ${if (copied == 1) "song" else "songs"} to your library"
                else -> "Copied $copied; couldn't copy ${failures.joinToString()}"
            }
            refresh()
            onDone(copied)
        }
    }
}
