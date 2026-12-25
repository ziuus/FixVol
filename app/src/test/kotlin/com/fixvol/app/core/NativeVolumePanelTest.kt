package com.fixvol.app.core

import org.junit.Assert.*
import org.junit.Test

class NativeVolumePanelTest {
    @Test fun acceptedUnchangedRequestRequiresVisualConfirmation() {
        val result = NativeVolumeController.runPanelTest(3, { 7 }, { true })
        assertTrue(result.success)
        assertTrue(result.requestAccepted)
        val message = NativeVolumeController.describePanelTest(result)
        assertTrue(message.contains("volume unchanged"))
        assertTrue(message.contains("Confirm visually"))
        assertFalse(message.contains("panel displayed"))
    }

    @Test fun rejectedRequestIsNotSuccessEvenIfVolumeUnchanged() {
        val result = NativeVolumeController.runPanelTest(3, { 7 }, { false })
        assertFalse(result.success)
        assertFalse(result.requestAccepted)
        assertTrue(NativeVolumeController.describePanelTest(result).contains("rejected"))
    }

    @Test fun acceptedVolumeChangeIsNotSuccess() {
        var volume = 7
        val result = NativeVolumeController.runPanelTest(3, { volume }, { volume = 8; true })
        assertFalse(result.success)
        assertTrue(result.requestAccepted)
        assertTrue(NativeVolumeController.describePanelTest(result).contains("volume changed during"))
    }

    @Test fun unreadableInitialVolumePreventsRequest() {
        val result = NativeVolumeController.runPanelTest(3, { throw SecurityException() }, { fail("Request should not be attempted"); true })
        assertFalse(result.success)
        assertFalse(result.requestAccepted)
        assertTrue(NativeVolumeController.describePanelTest(result).contains("not tested"))
    }

    @Test fun failedReadbackAfterRequestIsInconclusive() {
        var requested = false
        val result = NativeVolumeController.runPanelTest(3, { if (requested) throw SecurityException() else 7 }, { requested = true; true })
        assertFalse(result.success)
        assertTrue(result.requestAccepted)
        assertTrue(NativeVolumeController.describePanelTest(result).contains("readback unavailable"))
    }
}
