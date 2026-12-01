package com.amritsanjeev.yt2mp3

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

/** An MP3 somewhere on the phone's shared storage, found through MediaStore. */
data class DeviceSong(
    val uri: Uri,
    val fileName: String,
    val title: String,
    val artist: String?,
    val durationMs: Long?,
    /** e.g. "Download/" or "Music/YouTube to MP3/". */
    val folder: String,
)

/**
 * Lists every MP3 Android has indexed on the phone. Needs READ_MEDIA_AUDIO
 * (Android 13+) or READ_EXTERNAL_STORAGE (Android 10-12). The app's own
 * library folder isn't indexed, so it never appears here.
 */
fun findDeviceMp3s(context: Context): List<DeviceSong> {
    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.RELATIVE_PATH,
    )
    val selection = "${MediaStore.Audio.Media.MIME_TYPE} = ? OR ${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ?"
    val args = arrayOf("audio/mpeg", "%.mp3")
    val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

    val songs = mutableListOf<DeviceSong>()
    context.contentResolver.query(collection, projection, selection, args, sort)?.use { c ->
        val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val name = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
        val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val duration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val path = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
        while (c.moveToNext()) {
            val fileName = c.getString(name) ?: continue
            songs += DeviceSong(
                uri = ContentUris.withAppendedId(collection, c.getLong(id)),
                fileName = fileName,
                title = c.getString(title)?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.'),
                // MediaStore reports a missing artist as "<unknown>".
                artist = c.getString(artist)?.takeIf { it.isNotBlank() && it != "<unknown>" },
                durationMs = c.getLong(duration).takeIf { it > 0 },
                folder = c.getString(path).orEmpty(),
            )
        }
    }
    return songs
}

/** The display name of a file picked with the system file picker. */
fun displayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
        ?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { return it } }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "song.mp3"
}
