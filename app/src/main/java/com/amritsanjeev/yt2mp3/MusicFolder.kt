package com.amritsanjeev.yt2mp3

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/** Where downloads appear on the phone, relative to its shared storage. */
const val MUSIC_SUBFOLDER = "YouTube to MP3"
val MUSIC_FOLDER_LABEL = "${Environment.DIRECTORY_MUSIC}/$MUSIC_SUBFOLDER"

/**
 * Moves [file] into Music/YouTube to MP3 through MediaStore, so music apps
 * find it. Needs no storage permission on Android 10 and later.
 */
fun saveToMusic(context: Context, file: File): Uri {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
        put(MediaStore.Audio.Media.RELATIVE_PATH, MUSIC_FOLDER_LABEL)
        put(MediaStore.Audio.Media.IS_PENDING, 1)
    }
    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = resolver.insert(collection, values)
        ?: throw IOException("couldn't create the file in $MUSIC_FOLDER_LABEL")
    try {
        val out = resolver.openOutputStream(uri)
            ?: throw IOException("couldn't write to $MUSIC_FOLDER_LABEL")
        out.use { file.inputStream().use { input -> input.copyTo(it) } }
        values.clear()
        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
    file.delete()
    return uri
}
