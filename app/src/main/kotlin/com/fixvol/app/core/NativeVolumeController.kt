package com.fixvol.app.core

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.fixvol.app.audio.AudioCategory

open class NativeVolumeController(private val context: Context? = null) {

    private val audioManager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    data class TestResult(
        val success: Boolean,
        val volumeBefore: Int,
        val volumeAfter: Int,
        val streamType: Int,
        val requestAccepted: Boolean = success
    )

    open fun requestVolumeUi(category: AudioCategory): Boolean {
        val manager = audioManager ?: return false
        val streamType = mapCategoryToStreamType(category)

        return try {
            manager.adjustStreamVolume(
                streamType,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI
            )
            Log.d(TAG, "Requested SystemUI volume panel for category=$category stream=$streamType")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request SystemUI volume panel", e)
            false
        }
    }

    open fun testNativeVolumePanel(category: AudioCategory = AudioCategory.MEDIA): TestResult {
        val manager = audioManager ?: return TestResult(false, -1, -1, -1)
        val streamType = mapCategoryToStreamType(category)

        return runPanelTest(
            streamType,
            readVolume = { manager.getStreamVolume(streamType) },
            requestPanel = { requestVolumeUi(category) }
        )
    }

    private fun mapCategoryToStreamType(category: AudioCategory): Int {
        return when (category) {
            AudioCategory.MEDIA -> AudioManager.STREAM_MUSIC
            AudioCategory.ALARM -> AudioManager.STREAM_ALARM
            AudioCategory.RINGTONE -> AudioManager.STREAM_RING
            AudioCategory.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
            AudioCategory.VOICE_CALL -> AudioManager.STREAM_VOICE_CALL
            AudioCategory.SYSTEM -> AudioManager.STREAM_SYSTEM
            AudioCategory.ACCESSIBILITY -> AudioManager.STREAM_ACCESSIBILITY
            AudioCategory.UNKNOWN -> AudioManager.STREAM_MUSIC
        }
    }

    companion object {
        internal fun runPanelTest(
            streamType: Int,
            readVolume: () -> Int,
            requestPanel: () -> Boolean
        ): TestResult {
            val before = try { readVolume() } catch (e: Exception) { -1 }
            if (before < 0) return TestResult(false, -1, -1, streamType, false)
            val accepted = try { requestPanel() } catch (e: Exception) { false }
            val after = try { readVolume() } catch (e: Exception) { -1 }
            return TestResult(accepted && after >= 0 && before == after, before, after, streamType, accepted)
        }

        internal fun describePanelTest(result: TestResult): String = when {
            result.volumeBefore < 0 -> "✗ Could not read initial volume; panel request not tested."
            !result.requestAccepted -> "✗ Android rejected or could not complete the panel request."
            result.volumeAfter < 0 -> "Panel request accepted, but volume readback unavailable. Check whether the panel appeared."
            !result.success -> "Panel request accepted; volume changed during the test (${result.volumeBefore} → ${result.volumeAfter}). Check the panel manually."
            else -> "✓ Panel request accepted; volume unchanged (${result.volumeBefore} → ${result.volumeAfter}). Confirm visually whether the panel appeared."
        }

        private const val TAG = "NativeVolumeController"
    }
}
