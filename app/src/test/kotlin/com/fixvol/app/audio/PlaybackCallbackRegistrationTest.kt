package com.fixvol.app.audio

import org.junit.Assert.*
import org.junit.Test

class PlaybackCallbackRegistrationTest {
    @Test fun unavailableManagerDoesNotRegister() {
        val registration = PlaybackCallbackRegistration<String>()
        assertFalse(registration.start({ error("No callback should be created") }, null) { fail("Unexpected exception") })
        assertFalse(registration.isRegistered)
    }

    @Test fun failedRegistrationIsNotReportedAsSuccessAndCanRetry() {
        val registration = PlaybackCallbackRegistration<String>()
        var failure: Exception? = null
        assertFalse(registration.start({ "first" }, { throw SecurityException("blocked") }) { failure = it })
        assertTrue(failure is SecurityException)
        assertFalse(registration.isRegistered)
        assertTrue(registration.start({ "second" }, { assertEquals("second", it) }) { fail("Unexpected exception") })
        assertTrue(registration.isRegistered)
    }

    @Test fun registrationIsIdempotentAndStopUnregistersExactCallback() {
        val registration = PlaybackCallbackRegistration<Any>()
        val callback = Any()
        var registrations = 0
        var unregistered: Any? = null
        assertTrue(registration.start({ callback }, { registrations++ }) { fail("Unexpected exception") })
        assertTrue(registration.start({ error("Duplicate callback") }, { registrations++ }) { fail("Unexpected exception") })
        assertEquals(1, registrations)
        registration.stop({ unregistered = it }) { fail("Unexpected exception") }
        assertSame(callback, unregistered)
        assertFalse(registration.isRegistered)
        registration.stop({ fail("Already stopped") }) { fail("Unexpected exception") }
    }
}
