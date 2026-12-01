package com.amritsanjeev.yt2mp3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PlaylistsTest {
    private val start = listOf(Playlist("Road trip", listOf("a.mp3", "b.mp3")), Playlist("Chill"))

    @Test
    fun createSkipsDuplicateNamesInAnyCase() {
        assertSame(start, start.withPlaylist("road TRIP"))
        assertSame(start, start.withPlaylist("   "))
        assertEquals(listOf("Road trip", "Chill", "Gym"), start.withPlaylist(" Gym ").map { it.name })
    }

    @Test
    fun renameRefusesNamesInUse() {
        assertSame(start, start.renamed("Chill", "road trip"))
        assertEquals("Calm", start.renamed("Chill", "Calm")[1].name)
        // Changing only the case of a playlist's own name is allowed.
        assertEquals("CHILL", start.renamed("Chill", "CHILL")[1].name)
    }

    @Test
    fun addAndRemoveSongs() {
        val added = start.withSong("Chill", "a.mp3").withSong("Chill", "a.mp3")
        assertEquals(listOf("a.mp3"), added[1].songs)
        assertEquals(listOf("b.mp3"), added.withoutSong("Road trip", "a.mp3")[0].songs)
        val forgotten = added.forgetting("a.mp3")
        assertEquals(listOf("b.mp3"), forgotten[0].songs)
        assertEquals(emptyList<String>(), forgotten[1].songs)
    }

    @Test
    fun dropsMissingFiles() {
        assertEquals(listOf("b.mp3"), start.keepingOnly(setOf("b.mp3"))[0].songs)
    }

    @Test
    fun jsonRoundTrip() {
        val withUnicode = start + Playlist("Säkkijärven \"polkka\"", listOf("x ｜ y.mp3"))
        assertEquals(withUnicode, PlaylistStore.decode(PlaylistStore.encode(withUnicode)))
    }

    @Test
    fun storeKeepsTheLatestOfManyQuickSaves() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        try {
            val store = PlaylistStore(java.io.File(dir, "playlists.json"))
            val threads = (1..20).map { n ->
                Thread { store.save(listOf(Playlist("P$n"))) }.apply { start() }
            }
            threads.forEach { it.join() }
            store.save(start)
            assertEquals(start, store.load())
            assertEquals(listOf("playlists.json"), dir.list()!!.toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun decodeSkipsBadEntries() {
        val text = """{"playlists":[{"name":""},{"songs":["a.mp3"]},{"name":"Ok","songs":["a.mp3","a.mp3"]}]}"""
        assertEquals(listOf(Playlist("Ok", listOf("a.mp3"))), PlaylistStore.decode(text))
    }

    @Test
    fun safeNames() {
        assertEquals("AC_DC - Live_ Remix.mp3", safeFileName("AC/DC - Live: Remix.mp3"))
        assertEquals("song.mp3", safeFileName("song"))
    }
}
