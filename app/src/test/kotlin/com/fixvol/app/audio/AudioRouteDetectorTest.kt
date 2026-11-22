package com.fixvol.app.audio

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioRouteDetectorTest {

    @Test
    fun resolveRouteFromDevices_emptyList_returnsUnknown() {
        val route = AudioRouteDetector.resolveRouteFromDevices(emptyList())
        assertEquals(AudioRoute.UNKNOWN, route)
    }

    @Test
    fun resolveRouteFromDevices_speakerOnly_returnsSpeaker() {
        val route = AudioRouteDetector.resolveRouteFromDevices(
            listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        )
        assertEquals(AudioRoute.SPEAKER, route)
    }

    @Test
    fun resolveRouteFromDevices_bluetoothAndSpeaker_prioritizesBluetooth() {
        // Even when speaker appears first in the list
        val route = AudioRouteDetector.resolveRouteFromDevices(
            listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        )
        assertEquals(AudioRoute.BLUETOOTH, route)
    }

    @Test
    fun resolveRouteFromDevices_wiredHeadsetAndSpeaker_prioritizesWiredHeadset() {
        val route = AudioRouteDetector.resolveRouteFromDevices(
            listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADSET)
        )
        assertEquals(AudioRoute.WIRED_HEADSET, route)
    }

    @Test
    fun resolveRouteFromDevices_usbAndSpeaker_prioritizesUsb() {
        val route = AudioRouteDetector.resolveRouteFromDevices(
            listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_USB_DEVICE)
        )
        assertEquals(AudioRoute.USB, route)
    }

    @Test
    fun resolveRouteFromDevices_bluetoothAndWired_prioritizesBluetooth() {
        val route = AudioRouteDetector.resolveRouteFromDevices(
            listOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        )
        assertEquals(AudioRoute.BLUETOOTH, route)
    }
}
