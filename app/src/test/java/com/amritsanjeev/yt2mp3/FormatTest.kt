package com.amritsanjeev.yt2mp3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {
    @Test
    fun duration() {
        assertEquals("0:05", formatDuration(5))
        assertEquals("3:07", formatDuration(187))
        assertEquals("1:00:00", formatDuration(3600))
        assertEquals("2:03:04", formatDuration(7384))
    }

    @Test
    fun count() {
        assertEquals("0", formatCount(0))
        assertEquals("999", formatCount(999))
        assertEquals("1,000", formatCount(1000))
        assertEquals("1,234,567", formatCount(1234567))
    }

    @Test
    fun sharedLink() {
        assertEquals("https://youtu.be/abc?si=x", findLink("Watch this https://youtu.be/abc?si=x"))
        assertNull(findLink("no link here"))
    }

    @Test
    fun parsesYoutubeInfo() {
        val info = VideoInfo.parse(
            """{"id":"dQw4w9WgXcQ","extractor_key":"Youtube","title":"Säkkijärven polkka",
               "channel":"","uploader":"Someone","duration":212.0,"view_count":1500,
               "like_count":null,"upload_date":"20091025","thumbnail":"https://x/y.webp"}""",
        )
        assertEquals("Säkkijärven polkka", info.title)
        assertEquals("Someone", info.channel)
        assertEquals(212L, info.duration)
        assertEquals(1500L, info.viewCount)
        assertNull(info.likeCount)
        assertEquals("2009-10-25", info.uploadDate)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", info.thumbnail)
    }

    @Test
    fun otherSitesKeepTheirThumbnail() {
        val info = VideoInfo.parse("""{"extractor_key":"Vimeo","thumbnail":"https://v/t.jpg"}""")
        assertEquals("(untitled)", info.title)
        assertEquals("https://v/t.jpg", info.thumbnail)
    }
}
