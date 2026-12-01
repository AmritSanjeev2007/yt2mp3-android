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
    /** The Update yt-dlp screen's own status line. */
    var updateStatus by mutableStateOf<String?>(null)
        private set
    var ytDlpVersion by mutableStateOf<String?>(null)
        private set
    /** When yt-dlp was last checked for updates, in epoch ms (0 = never). */
    var lastUpdateCheck by mutableStateOf(0L)
        private set
    /** The file name of the last finished download, for "Play it". */
    var lastDownload by mutableStateOf<String?>(null)
        private set

    // Declared before setup, which reads it from another thread straight away.
    private val prefs = app.getSharedPreferences("settings", Application.MODE_PRIVATE)

    init {
        lastUpdateCheck = prefs.getLong(LAST_UPDATE_CHECK, 0)
    }

    /**
     * Unpacking yt-dlp takes a few seconds on first run, so start straight away.
     * The yt-dlp built into the APK soon falls behind YouTube's changes, which
     * shows up as "HTTP Error 403: Forbidden", so also update it once a day.
     */
    private val setup = viewModelScope.async(Dispatchers.IO) {
        runCatching {
            Downloader.init(app)
            withContext(Dispatchers.Main) { ytDlpVersion = Downloader.version(app) }
            autoUpdate(app)
        }
    }

    private suspend fun autoUpdate(app: Application) {
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(LAST_UPDATE_CHECK, 0) < UPDATE_INTERVAL_MS) return
        val previous = status
        status("Checking for a yt-dlp update...")
        val updated = runCatching { Downloader.update(app) }
        // An offline phone shouldn't block downloads; the old yt-dlp may still work.
        withContext(Dispatchers.Main) {
            updated.onSuccess { checked(now) }
            ytDlpVersion = Downloader.version(app)
            status = if (updated.getOrNull() == true) "yt-dlp updated to $ytDlpVersion." else previous
            if (updated.getOrNull() == true) updateStatus = "Updated automatically to $ytDlpVersion."
        }
    }

    private fun checked(time: Long) {
        lastUpdateCheck = time
        prefs.edit().putLong(LAST_UPDATE_CHECK, time).apply()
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
        lastDownload = null
        status = "Starting download..."

        viewModelScope.launch {
            val app = getApplication<Application>()
            // yt-dlp writes into a scratch folder, so its temporary files
            // never show up in the library; the finished MP3 then moves there.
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
                    Library.get(app).add(mp3).name
                }.also { workDir.deleteRecursively() }
            }
            processId = null
            downloading = false
            progress = null
            status = result.fold(
                onSuccess = {
                    lastDownload = it
                    "Done! Saved $it to your library."
                },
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
        updateStatus = "Updating yt-dlp..."
        viewModelScope.launch {
            val app = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ready()
                    Downloader.update(app) to Downloader.version(app)
                }
            }
            updating = false
            result.onSuccess { (_, version) ->
                ytDlpVersion = version
                checked(System.currentTimeMillis())
            }
            updateStatus = result.fold(
                onSuccess = { (updated, version) ->
                    if (updated) "Updated to $version." else "Already up to date."
                },
                onFailure = { "Error: ${it.message}" },
            )
        }
    }
}
