package com.amritsanjeev.yt2mp3

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerControlsTest {
    @Test
    fun loopButtonCyclesThroughThreeModes() {
        var mode = Player.REPEAT_MODE_OFF
        mode = nextRepeatMode(mode)
        assertEquals(Player.REPEAT_MODE_ALL, mode)
        mode = nextRepeatMode(mode)
        assertEquals(Player.REPEAT_MODE_ONE, mode)
        mode = nextRepeatMode(mode)
        assertEquals(Player.REPEAT_MODE_OFF, mode)
    }

    @Test
    fun speedLabels() {
        assertEquals("1×", speedLabel(1f))
        assertEquals("2×", speedLabel(2f))
        assertEquals("0.5×", speedLabel(0.5f))
        assertEquals("1.25×", speedLabel(1.25f))
        assertEquals("0.75×", speedLabel(0.75f))
    }
}
