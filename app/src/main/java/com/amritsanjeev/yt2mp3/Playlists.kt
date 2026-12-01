package com.amritsanjeev.yt2mp3

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A named, ordered list of library songs, referred to by file name. */
data class Playlist(val name: String, val songs: List<String> = emptyList())

// Playlist edits return a new list, so the screen state and the file stay in step.

/** Adds an empty playlist called [name], unless one with that name (any case) exists. */
fun List<Playlist>.withPlaylist(name: String): List<Playlist> {
    val trimmed = name.trim()
    if (trimmed.isEmpty() || any { it.name.equals(trimmed, ignoreCase = true) }) return this
    return this + Playlist(trimmed)
}

fun List<Playlist>.renamed(old: String, new: String): List<Playlist> {
    val trimmed = new.trim()
    if (trimmed.isEmpty() || any { it.name != old && it.name.equals(trimmed, ignoreCase = true) }) {
        return this
    }
    return map { if (it.name == old) it.copy(name = trimmed) else it }
}

fun List<Playlist>.without(name: String): List<Playlist> = filterNot { it.name == name }

/** Adds [song] to the end of playlist [name], if it isn't already in it. */
fun List<Playlist>.withSong(name: String, song: String): List<Playlist> =
    map { if (it.name == name && song !in it.songs) it.copy(songs = it.songs + song) else it }

fun List<Playlist>.withoutSong(name: String, song: String): List<Playlist> =
    map { if (it.name == name) it.copy(songs = it.songs - song) else it }

/** Removes [song] from every playlist, e.g. after it's deleted from the library. */
fun List<Playlist>.forgetting(song: String): List<Playlist> =
    map { it.copy(songs = it.songs - song) }

/** Drops songs whose files are no longer in the library. */
fun List<Playlist>.keepingOnly(existing: Set<String>): List<Playlist> =
    map { p -> p.copy(songs = p.songs.filter { it in existing }) }

/**
 * Stores playlists in playlists.json:
 * `{"version":1,"playlists":[{"name":"Road trip","songs":["a.mp3","b.mp3"]}]}`
 */
class PlaylistStore(private val file: File) {
    fun load(): List<Playlist> =
        if (file.exists()) runCatching { decode(file.readText()) }.getOrDefault(emptyList()) else emptyList()

    /**
     * Writes to a temporary file, then swaps it in, so a crash can't leave
     * half a file. Synchronized so two quick edits can't interleave.
     */
    @Synchronized
    fun save(playlists: List<Playlist>) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(encode(playlists))
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    companion object {
        fun encode(playlists: List<Playlist>): String {
            val array = JSONArray()
            for (p in playlists) {
                array.put(JSONObject().put("name", p.name).put("songs", JSONArray(p.songs)))
            }
            return JSONObject().put("version", 1).put("playlists", array).toString(2)
        }

        fun decode(text: String): List<Playlist> {
            val array = JSONObject(text).optJSONArray("playlists") ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val songs = obj.optJSONArray("songs")
                Playlist(name, (0 until (songs?.length() ?: 0)).map { songs!!.getString(it) }.distinct())
            }
        }
    }
}
