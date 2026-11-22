package com.fixvol.app.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

class AudioRouteDetector(private val context: Context? = null) {

    private val audioManager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var deviceCallback: AudioDeviceCallback? = null
    private var lastRoute: AudioRoute = AudioRoute.UNKNOWN

    fun getCurrentRoute(): AudioRoute {
        val manager = audioManager ?: return AudioRoute.UNKNOWN
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = try {
                manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            } catch (e: Exception) {
                emptyArray<AudioDeviceInfo>()
            }
            return resolveRouteFromDevices(devices.map { it.type })
        }
        return AudioRoute.UNKNOWN
    }

    fun startMonitoring(onRouteChange: (oldRoute: AudioRoute, newRoute: AudioRoute) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            lastRoute = getCurrentRoute()
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = checkRoute()
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = checkRoute()

                private fun checkRoute() {
                    val newRoute = getCurrentRoute()
                    if (newRoute != lastRoute && newRoute != AudioRoute.UNKNOWN) {
                        val old = lastRoute
                        lastRoute = newRoute
                        onRouteChange(old, newRoute)
                    }
                }
            }
            audioManager?.registerAudioDeviceCallback(callback, null)
            deviceCallback = callback
        }
    }

    fun stopMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            deviceCallback?.let {
                try {
                    audioManager?.unregisterAudioDeviceCallback(it)
                } catch (e: Exception) {
                    // Ignore unregister failure
                }
            }
            deviceCallback = null
        }
    }

    companion object {
        fun resolveRouteFromDevices(deviceTypes: Collection<Int>): AudioRoute {
            // Prioritization:
            // 1. Bluetooth
            val bluetoothTypes = setOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_HEARING_AID
            )
            // 2. Wired headset / headphones
            val wiredTypes = setOf(
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES
            )
            // 3. USB audio
            val usbTypes = setOf(
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY
            )
            // 4. Built-in speaker
            val speakerTypes = setOf(
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE
            )

            if (deviceTypes.any { it in bluetoothTypes }) {
                return AudioRoute.BLUETOOTH
            }
            if (deviceTypes.any { it in wiredTypes }) {
                return AudioRoute.WIRED_HEADSET
            }
            if (deviceTypes.any { it in usbTypes }) {
                return AudioRoute.USB
            }
            if (deviceTypes.any { it in speakerTypes }) {
                return AudioRoute.SPEAKER
            }
            return AudioRoute.UNKNOWN
        }
    }
}
