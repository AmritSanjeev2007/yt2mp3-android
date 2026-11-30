package com.amritsanjeev.yt2mp3

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/**
 * Downloads YouTube audio as MP3 with yt-dlp and ffmpeg, which
 * youtubedl-android bundles into the app (the PC version needs them on PATH).
 */
object Downloader {
    private val ytdl get() = YoutubeDL.getInstance()

    @Volatile
    private var ready = false

    /** Unpacks Python, yt-dlp and ffmpeg. Slow the first time the app runs. */
    @Synchronized
    fun init(context: Context) {
        if (ready) return
        try {
            ytdl.init(context.applicationContext)
            FFmpeg.getInstance().init(context.applicationContext)
        } catch (e: YoutubeDLException) {
            throw DownloadException("couldn't set up yt-dlp: ${e.message}")
        }
        ready = true
    }

    /** Fetches the title, thumbnail and stats of the video at [url] without downloading it. */
    fun fetchInfo(url: String): VideoInfo {
        val request = YoutubeDLRequest(url)
            .addOption("--dump-json")
            .addOption("--no-playlist")
            .addOption("--skip-download")
        val response = run(request, processId = null, onProgress = null)
        return try {
            VideoInfo.parse(response.out)
        } catch (e: org.json.JSONException) {
            throw DownloadException("couldn't read yt-dlp's video info: ${e.message}")
        }
    }

    /**
     * Downloads the audio of [url] as an MP3 into [outputDir] and returns the file.
     * [onProgress] gets yt-dlp's percentage (0-100, or -1 when unknown) and output line.
     * [processId] lets [cancel] stop it.
     */
    fun downloadMp3(
        url: String,
        outputDir: File,
        processId: String,
        onProgress: (Float, String) -> Unit,
    ): File {
        outputDir.mkdirs()
        val request = YoutubeDLRequest(url)
            .addOption("-x")
            .addOption("--audio-format", "mp3")
            .addOption("--audio-quality", "0")
            .addOption("--no-playlist")
            .addOption("--newline")
            .addOption("--encoding", "utf-8")
            // Tag the MP3 with the title and artist, and use the thumbnail,
            // cropped from 16:9 to a centred square, as its cover art.
            .addOption("--embed-metadata")
            .addOption("--embed-thumbnail")
            .addOption("--convert-thumbnails", "jpg")
            .addOption(
                "--ppa",
                "ThumbnailsConvertor+FFmpeg_o:-c:v mjpeg -vf \"crop='min(iw,ih)':'min(iw,ih)'\"",
            )
            .addOption("-P", outputDir.absolutePath)
            .addOption("-o", "%(title)s.%(ext)s")
        run(request, processId, onProgress)

        return outputDir.listFiles { f -> f.extension.equals("mp3", ignoreCase = true) }
            ?.maxByOrNull { it.lastModified() }
            ?: throw DownloadException("yt-dlp finished but no MP3 was made")
    }

    /** Stops the download started with [processId]. */
    fun cancel(processId: String) {
        ytdl.destroyProcessById(processId)
    }

    /** Updates the bundled yt-dlp. Returns true if a newer version was installed. */
    fun update(context: Context): Boolean = try {
        ytdl.updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel._STABLE) ==
            YoutubeDL.UpdateStatus.DONE
    } catch (e: YoutubeDLException) {
        throw DownloadException("couldn't update yt-dlp: ${lastLine(e.message)}")
    }

    fun version(context: Context): String? = ytdl.versionName(context.applicationContext)

    private fun run(
        request: YoutubeDLRequest,
        processId: String?,
        onProgress: ((Float, String) -> Unit)?,
    ) = try {
        ytdl.execute(request, processId, false) { progress, _, line ->
            onProgress?.invoke(progress, line)
        }
    } catch (e: YoutubeDL.CanceledException) {
        throw DownloadException("cancelled")
    } catch (e: YoutubeDLException) {
        throw DownloadException(lastLine(e.message) ?: "yt-dlp failed")
    }

    /** yt-dlp's useful error is the last non-empty line of its output. */
    private fun lastLine(text: String?): String? =
        text?.lineSequence()?.map(String::trim)?.lastOrNull { it.isNotEmpty() }
}

class DownloadException(message: String) : Exception(message)
