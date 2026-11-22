package com.fixvol.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeNotificationTest {

    @Test
    fun formatNotificationText_unmuted_returnsCorrectFormat() {
        val text = PlaybackMonitorService.formatNotificationText(
            volume = 7,
            maxVolume = 15,
            isMuted = false,
            detailed = true
        )
        assertTrue(text.contains("7 / 15"))
        assertTrue(text.contains("Volume:"))
        assertTrue(text.contains("Native volume control active"))
        assertEquals("Volume: 7 / 15 — Native volume control active", text)
    }

    @Test
    fun formatNotificationText_muted_containsMuteIndicator() {
        val text = PlaybackMonitorService.formatNotificationText(
            volume = 0,
            maxVolume = 15,
            isMuted = true,
            detailed = true
        )
        assertTrue(text.contains("Muted"))
        assertTrue(text.contains("0 / 15"))
        assertEquals("Volume: Muted (0 / 15) — Native volume control active", text)
    }

    @Test
    fun formatNotificationText_compact_omitsSuffix() {
        val text = PlaybackMonitorService.formatNotificationText(
            volume = 10,
            maxVolume = 15,
            isMuted = false,
            detailed = false
        )
        assertEquals("Volume: 10 / 15", text)
    }

    @Test
    fun actionConstants_matchContract() {
        assertEquals("com.fixvol.app.ACTION_VOL_UP", PlaybackMonitorService.VOL_UP_ACTION)
        assertEquals("com.fixvol.app.ACTION_VOL_DOWN", PlaybackMonitorService.VOL_DOWN_ACTION)
        assertEquals("com.fixvol.app.ACTION_MUTE", PlaybackMonitorService.MUTE_ACTION)
        assertEquals(PlaybackMonitorService.VOL_UP_ACTION, PlaybackMonitorService.ACTION_VOLUME_UP)
        assertEquals(PlaybackMonitorService.VOL_DOWN_ACTION, PlaybackMonitorService.ACTION_VOLUME_DOWN)
        assertEquals(PlaybackMonitorService.MUTE_ACTION, PlaybackMonitorService.ACTION_VOLUME_MUTE)
    }
}
