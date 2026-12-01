package com.amritsanjeev.yt2mp3

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** How long to wait after the link stops changing before fetching its info. */
private const val FETCH_DELAY_MS = 600L

private const val LAST_UPDATE_CHECK = "last_ytdlp_update_check"
private const val UPDATE_INTERVAL_MS = 24 * 60 * 60 * 1000L

class MainViewModel(app: Application) : AndroidViewModel(app) {
    var url by mutableStateOf("")
        private set
    var info by mutableStateOf<VideoInfo?>(null)
        private set
    var loadingInfo by mutableStateOf(false)
        private set
    var downloading by mutableStateOf(false)
        private set
    /** 0..1, or null when yt-dlp hasn't reported a percentage yet. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var status by mutableStateOf("Paste a YouTube link and press Download.")
        private set
    var updating by mutableStateOf(false)
        private set

    /**
     * Unpacking yt-dlp takes a few seconds on first run, so start straight away.
     * The yt-dlp built into the APK soon falls behind YouTube's changes, which
     * shows up as "HTTP Error 403: Forbidden", so also update it once a day.
     */
    private val setup = viewModelScope.async(Dispatchers.IO) {
        runCatching {
            Downloader.init(app)
            autoUpdate(app)
        }
    }

    private suspend fun autoUpdate(app: Application) {
        val prefs = app.getSharedPreferences("settings", Application.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(LAST_UPDATE_CHECK, 0) < UPDATE_INTERVAL_MS) return
        val previous = status
        status("Checking for a yt-dlp update...")
        val updated = runCatching { Downloader.update(app) }
        updated.onSuccess { prefs.edit().putLong(LAST_UPDATE_CHECK, now).apply() }
        // An offline phone shouldn't block downloads; the old yt-dlp may still work.
        status(
            if (updated.getOrNull() == true) "yt-dlp updated to ${Downloader.version(app)}." else previous,
        )
    }

    private var fetchJob: Job? = null
    private var processId: String? = null

    fun onUrlChange(text: String) {
        url = text
        val link = text.trim()
        if (link == infoUrl) return
        fetchJob?.cancel()
        info = null
        infoUrl = ""
        loadingInfo = false
        if (link.isEmpty()) return
        fetchJob = viewModelScope.launch {
            delay(FETCH_DELAY_MS)
            fetchInfo(link)
        }
    }

    /** A link shared from another app replaces the current one and loads at once. */
    fun onShared(text: String) {
        if (downloading) return
        val link = findLink(text) ?: text.trim()
        url = link
        fetchJob?.cancel()
        info = null
        infoUrl = ""
        fetchJob = viewModelScope.launch { fetchInfo(link) }
    }

    /** The link the preview shows, or is being fetched for. */
    private var infoUrl = ""

    private suspend fun fetchInfo(link: String) {
        infoUrl = link
        loadingInfo = true
        val result = withContext(Dispatchers.IO) {
            ready()
            runCatching { Downloader.fetchInfo(link) }
        }
        if (link != infoUrl) return
        loadingInfo = false
        result
            .onSuccess { info = it }
            .onFailure { status = "Couldn't load video info: ${it.message}" }
    }

    private suspend fun ready() {
        setup.await().getOrElse { throw it }
    }

    fun download() {
        val link = url.trim()
        if (downloading || link.isEmpty()) return
        val id = UUID.randomUUID().toString()
        processId = id
        downloading = true
        progress = null
        status = "Starting download..."

        viewModelScope.launch {
            val app = getApplication<Application>()
            // yt-dlp writes into the app's private cache, then the MP3 is
            // copied into Music, where yt-dlp itself can't write.
            val workDir = File(app.cacheDir, "downloads/$id")
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ready()
                    val mp3 = Downloader.downloadMp3(link, workDir, id) { percent, line ->
                        viewModelScope.launch(Dispatchers.Main) {
                            if (percent >= 0) progress = percent / 100f
                            if (line.isNotBlank()) status = line.trim()
                        }
                    }
                    status("Saving to Music...")
                    saveToMusic(app, mp3)
                    mp3.name
                }.also { workDir.deleteRecursively() }
            }
            processId = null
            downloading = false
            progress = null
            status = result.fold(
                onSuccess = { "Done! Saved $it to $MUSIC_FOLDER_LABEL" },
                onFailure = { "Error: ${it.message}" },
            )
        }
    }

    private suspend fun status(text: String) = withContext(Dispatchers.Main) { status = text }

    fun cancel() {
        processId?.let(Downloader::cancel)
    }

    fun updateYtDlp() {
        if (updating || downloading) return
        updating = true
        status = "Updating yt-dlp..."
        viewModelScope.launch {
            val app = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ready()
                    val updated = Downloader.update(app)
                    updated to Downloader.version(app)
                }
            }
            updating = false
            status = result.fold(
                onSuccess = { (updated, version) ->
                    if (updated) "yt-dlp updated to $version." else "yt-dlp is up to date ($version)."
                },
                onFailure = { "Error: ${it.message}" },
            )
        }
    }
}
