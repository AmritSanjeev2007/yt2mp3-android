package com.amritsanjeev.yt2mp3

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** An MP3 in the app's library. */
data class Song(
    val file: File,
    val title: String,
    val artist: String?,
    val durationMs: Long?,
) {
    /** The file name, which playlists use to refer to the song. */
    val name: String get() = file.name
}

/**
 * The app's own music folder, Android/data/<app>/files/Music on shared
 * storage. Downloads and imported MP3s are kept here, and the app needs no
 * storage permission to read, write or delete them. Android deletes the
 * folder when the app is uninstalled (but not when it's updated).
 */
class Library private constructor(context: Context) {
    val dir: File =
        (context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: File(context.filesDir, "music"))
            .apply { mkdirs() }

    /** Tag reads are slow, so remember them until the file changes. */
    private val cache = ConcurrentHashMap<String, Pair<Long, Song>>()

    /** Every MP3 in the library, sorted by title. Reads tags, so call off the main thread. */
    fun songs(): List<Song> {
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("mp3", ignoreCase = true) }
            .orEmpty()
        cache.keys.retainAll(files.map { it.path }.toSet())
        return files.map(::song).sortedBy { it.title.lowercase() }
    }

    fun contains(fileName: String): Boolean = File(dir, fileName).exists()

    private fun song(file: File): Song {
        val modified = file.lastModified()
        cache[file.path]?.let { (time, song) -> if (time == modified) return song }
        val song = MediaMetadataRetriever().use { mmr ->
            runCatching { mmr.setDataSource(file.path) }
            Song(
                file = file,
                title = mmr.text(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: file.nameWithoutExtension,
                artist = mmr.text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                durationMs = mmr.text(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
            )
        }
        cache[file.path] = modified to song
        return song
    }

    private fun MediaMetadataRetriever.text(key: Int): String? =
        runCatching { extractMetadata(key) }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    /** The cover art embedded in [file], if any. */
    fun cover(file: File): ByteArray? = MediaMetadataRetriever().use { mmr ->
        runCatching {
            mmr.setDataSource(file.path)
            mmr.embeddedPicture
        }.getOrNull()
    }

    /** Moves a finished download into the library and returns its new place. */
    fun add(source: File): File {
        val target = freeFile(source.name)
        if (!source.renameTo(target)) {
            // The download folder can be on another volume, where rename fails.
            source.copyTo(target)
            source.delete()
        }
        return target
    }

    /** Copies the MP3 at [uri] (from another app or the file picker) into the library. */
    fun import(context: Context, uri: Uri, fileName: String): File {
        val target = freeFile(fileName)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("couldn't open $fileName")
            input.use { inp -> target.outputStream().use { inp.copyTo(it) } }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return target
    }

    fun delete(song: Song): Boolean = song.file.delete()

    /** [name] in the library folder, or "name (2).mp3" and so on if it's taken. */
    private fun freeFile(name: String): File {
        val clean = safeFileName(name)
        val base = clean.substringBeforeLast('.')
        val ext = clean.substringAfterLast('.', "mp3")
        var file = File(dir, "$base.$ext")
        var n = 2
        while (file.exists()) file = File(dir, "$base ($n).$ext").also { n++ }
        return file
    }

    companion object {
        @Volatile
        private var instance: Library? = null

        fun get(context: Context): Library =
            instance ?: synchronized(this) {
                instance ?: Library(context.applicationContext).also { instance = it }
            }
    }
}

/** Replaces characters that aren't allowed in Android file names. */
fun safeFileName(name: String): String {
    val cleaned = name.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_").trim().trimStart('.')
    val withExt = if (cleaned.contains('.')) cleaned else "$cleaned.mp3"
    return withExt.ifBlank { "song.mp3" }
}
