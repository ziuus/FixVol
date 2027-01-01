package com.fixvol.app.core

import com.fixvol.app.audio.AudioCategory
import com.fixvol.app.audio.AudioRoute
import com.fixvol.app.audio.PlaybackEvent
import com.fixvol.app.audio.PlaybackState
import com.fixvol.app.rules.GlobalRules
import com.fixvol.app.rules.RuleDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EventCoordinatorTest {

    private class FakeNativeVolumeController : NativeVolumeController(null) {
        var requestedCategory: AudioCategory? = null
        var shouldSucceed: Boolean = true
        var requestCount: Int = 0

        override fun requestVolumeUi(category: AudioCategory): Boolean {
            requestedCategory = category
            requestCount++
            return shouldSucceed
        }
    }

    private lateinit var fakeController: FakeNativeVolumeController
    private var simulatedTime: Long = 1000000L
    private lateinit var coordinator: EventCoordinator
    private val globalRules = GlobalRules(enabled = true)
    private val appRules = emptyMap<String, com.fixvol.app.rules.AppRule>()

    @Before
    fun setup() {
        fakeController = FakeNativeVolumeController()
        simulatedTime = 1000000L
        coordinator = EventCoordinator(
            nativeVolumeController = fakeController,
            cooldownMs = 2500L,
            triggerOnlyOnFirstPlay = true,
            timeProvider = { simulatedTime }
        )
    }

    private fun createEvent(
        packageName: String = "com.spotify.music",
        category: AudioCategory = AudioCategory.MEDIA,
        audioRoute: AudioRoute = AudioRoute.SPEAKER,
        isTrackChange: Boolean = false,
        audioSessionId: Int? = null
    ): PlaybackEvent {
        return PlaybackEvent(
            id = "test_event_${simulatedTime}",
            packageName = packageName,
            uid = 10042,
            usage = null,
            contentType = null,
            category = category,
            state = PlaybackState.STARTED,
            audioRoute = audioRoute,
            timestamp = simulatedTime,
            isTrackChange = isTrackChange,
            audioSessionId = audioSessionId
        )
    }

    @Test
    fun getPriority_verifiesCategoryPrioritization() {
        assertEquals(6, EventCoordinator.getPriority(AudioCategory.VOICE_CALL))
        assertEquals(5, EventCoordinator.getPriority(AudioCategory.ALARM))
        assertEquals(4, EventCoordinator.getPriority(AudioCategory.RINGTONE))
        assertEquals(3, EventCoordinator.getPriority(AudioCategory.MEDIA))
        assertEquals(2, EventCoordinator.getPriority(AudioCategory.NOTIFICATION))
        assertEquals(1, EventCoordinator.getPriority(AudioCategory.SYSTEM))
    }

    @Test
    fun processEvent_firstPlay_showsVolumeUi() {
        val event = createEvent()
        val decision = coordinator.processEvent(event, globalRules, appRules)

        assertEquals(RuleDecision.SHOW, decision)
        assertEquals(1, fakeController.requestCount)
        assertEquals(AudioCategory.MEDIA, fakeController.requestedCategory)
        assertEquals(1L, coordinator.triggeredCount)
        assertEquals(0L, coordinator.ignoredCount)
    }

    @Test
    fun processEvent_continuousPlayback_isSuppressedWhenFirstPlayOnly() {
        // First playback event
        val event1 = createEvent()
        val decision1 = coordinator.processEvent(event1, globalRules, appRules)
        assertEquals(RuleDecision.SHOW, decision1)

        // Continuous playback event 2 seconds later (within 4s session window)
        simulatedTime += 2000L
        val event2 = createEvent()
        val decision2 = coordinator.processEvent(event2, globalRules, appRules)

        assertEquals(RuleDecision.IGNORE, decision2)
        assertEquals(1, fakeController.requestCount)
        assertEquals(1L, coordinator.triggeredCount)
        assertEquals(1L, coordinator.ignoredCount)
        assertTrue(coordinator.lastActionDescription.contains("Suppressed continuous playback"))
    }

    @Test
    fun processEvent_continuousPlayback_showsUiWhenFirstPlayOnlyDisabled() {
        coordinator.triggerOnlyOnFirstPlay = false

        // First event at t=0
        val event1 = createEvent()
        coordinator.processEvent(event1, globalRules, appRules)
        assertEquals(1, fakeController.requestCount)

        // Event at t=3000ms (exceeds cooldown of 2500ms)
        simulatedTime += 3000L
        val event2 = createEvent()
        val decision2 = coordinator.processEvent(event2, globalRules, appRules)

        assertEquals(RuleDecision.SHOW, decision2)
        assertEquals(2, fakeController.requestCount)
    }

    @Test
    fun processEvent_trackChange_bypassesOngoingSessionSuppression() {
        // Initial play
        val event1 = createEvent()
        coordinator.processEvent(event1, globalRules, appRules)
        assertEquals(1, fakeController.requestCount)

        // 2 seconds later, track changes (isTrackChange = true)
        simulatedTime += 2000L
        val event2 = createEvent(isTrackChange = true)
        val decision2 = coordinator.processEvent(event2, globalRules, appRules)

        assertEquals(RuleDecision.SHOW, decision2)
        assertEquals(2, fakeController.requestCount)
        assertEquals(2L, coordinator.triggeredCount)
        assertEquals(0L, coordinator.ignoredCount)
    }

    @Test
    fun processEvent_sessionTrackChange_bypassesOngoingSessionSuppression() {
        // Initial play with session 101
        val event1 = createEvent(audioSessionId = 101)
        coordinator.processEvent(event1, globalRules, appRules)
        assertEquals(1, fakeController.requestCount)

        // 2 seconds later, audio session ID changes to 102 (new track)
        simulatedTime += 2000L
        val event2 = createEvent(audioSessionId = 102)
        val decision2 = coordinator.processEvent(event2, globalRules, appRules)

        assertEquals(RuleDecision.SHOW, decision2)
        assertEquals(2, fakeController.requestCount)
    }

    @Test
    fun processEvent_trackChange_bypassesCooldownWindow() {
        // Initial play at t=0
        val event1 = createEvent()
        coordinator.processEvent(event1, globalRules, appRules)
        assertEquals(1, fakeController.requestCount)

        // Track change occurs at t=1500ms (< 2500ms cooldown, > 1000ms global cooldown)
        simulatedTime += 1500L
        val event2 = createEvent(isTrackChange = true)
        val decision2 = coordinator.processEvent(event2, globalRules, appRules)

        assertEquals(RuleDecision.SHOW, decision2)
        assertEquals(2, fakeController.requestCount)
    }

    @Test
    fun processEvent_audioRouteTransition_bypassesCooldownAndShowsUi() {
        // Initial play on SPEAKER at t=0
        val event1 = createEvent(audioRoute = AudioRoute.SPEAKER)
        coordinator.processEvent(event1, globalRules, appRules)
        assertEquals(1, fakeController.requestCount)

        // Audio route transitions to BLUETOOTH at t=1500ms during ongoing playback
        simulatedTime += 1500L
        val event2 = createEvent(audioRoute = AudioRoute.BLUETOOTH)
        val decision2 = coordinator.processEvent(event2, globalRules, appRules)

        assertEquals(RuleDecision.SHOW, decision2)
        assertEquals(2, fakeController.requestCount)
        assertEquals(2L, coordinator.triggeredCount)
    }

    @Test
    fun processRouteTransition_triggersVolumeUi() {
        val decision = coordinator.processRouteTransition(AudioRoute.WIRED_HEADSET)

        assertEquals(RuleDecision.SHOW, decision)
        assertEquals(1, fakeController.requestCount)
        assertEquals(AudioCategory.MEDIA, fakeController.requestedCategory)
        assertEquals(1L, coordinator.triggeredCount)
    }

    @Test
    fun processRouteTransition_ignoresUnknownOrUnchangedRoute() {
        val decisionUnknown = coordinator.processRouteTransition(AudioRoute.UNKNOWN)
        assertEquals(RuleDecision.IGNORE, decisionUnknown)
        assertEquals(0, fakeController.requestCount)

        coordinator.processRouteTransition(AudioRoute.BLUETOOTH)
        assertEquals(1, fakeController.requestCount)

        // Immediate duplicate route transition
        simulatedTime += 1500L
        val decisionDuplicate = coordinator.processRouteTransition(AudioRoute.BLUETOOTH)
        assertEquals(RuleDecision.IGNORE, decisionDuplicate)
        assertEquals(1, fakeController.requestCount)
    }

    @Test
    fun processEvent_rapidGlobalTriggers_debouncedByMinGlobalCooldown() {
        val event1 = createEvent()
        coordinator.processEvent(event1, globalRules, appRules)
        assertEquals(1, fakeController.requestCount)

        // Track change at t=500ms (< 1000ms MIN_GLOBAL_COOLDOWN_MS)
        simulatedTime += 500L
        val event2 = createEvent(isTrackChange = true)
        val decision2 = coordinator.processEvent(event2, globalRules, appRules)

        assertEquals(RuleDecision.IGNORE, decision2)
        assertEquals(1, fakeController.requestCount)
        assertTrue(coordinator.lastActionDescription.contains("Ignored global rapid trigger"))
    }

    @Test
    fun processEvent_ruleEngineIgnore_returnsIgnore() {
        val disabledGlobalRules = GlobalRules(
            enabled = true,
            categoryRules = mapOf(AudioCategory.MEDIA to false)
        )
        val event = createEvent(category = AudioCategory.MEDIA)
        val decision = coordinator.processEvent(event, disabledGlobalRules, appRules)

        assertEquals(RuleDecision.IGNORE, decision)
        assertEquals(0, fakeController.requestCount)
        assertEquals(0L, coordinator.triggeredCount)
        assertEquals(1L, coordinator.ignoredCount)
    }
    @Test
    fun legacySyntheticPlaybackTaps_areSuppressedByAutomaticPolicy() {
        val mediaAutoDisabled = GlobalRules(
            enabled = true,
            categoryRules = mapOf(AudioCategory.MEDIA to false)
        )
        for (name in listOf("notification_tap", "floating_volume_tap")) {
            val legacyTap = createEvent(packageName = name, audioRoute = AudioRoute.UNKNOWN)
                .copy(state = PlaybackState.ACTIVE)
            assertEquals(RuleDecision.IGNORE, coordinator.processEvent(legacyTap, mediaAutoDisabled, appRules))
        }
        assertEquals(0, fakeController.requestCount)
        assertEquals(2L, coordinator.ignoredCount)
        // The same user can still request the panel directly.
        assertTrue(coordinator.requestManualVolumePanel())
        assertEquals(1, fakeController.requestCount)
        assertEquals(AudioCategory.MEDIA, fakeController.requestedCategory)
        assertEquals(2L, coordinator.ignoredCount)
    }

    @Test
    fun manualRequest_repeatedTapsAreNotDebounced() {
        repeat(3) { assertTrue(coordinator.requestManualVolumePanel()) }
        assertEquals(3, fakeController.requestCount)
        assertEquals(AudioCategory.MEDIA, fakeController.requestedCategory)
        assertEquals(0L, coordinator.totalEventsCount)
        assertEquals(0L, coordinator.triggeredCount)
        assertEquals(0L, coordinator.ignoredCount)
    }

    @Test
    fun manualRequest_doesNotModifyAutomaticPlaybackCooldown() {
        assertEquals(RuleDecision.SHOW, coordinator.processEvent(createEvent(), globalRules, appRules))
        // The user should be able to reopen a panel even when an automatic
        // request just happened. No simulated time advances.
        assertTrue(coordinator.requestManualVolumePanel())
        assertEquals(2, fakeController.requestCount)
        assertEquals(1L, coordinator.totalEventsCount)
        assertEquals(1L, coordinator.triggeredCount)
        assertEquals(RuleDecision.IGNORE, coordinator.processEvent(createEvent(), globalRules, appRules))
        assertEquals(2, fakeController.requestCount)
        assertEquals(2L, coordinator.totalEventsCount)
        assertEquals(1L, coordinator.ignoredCount)
    }

    @Test
    fun manualRequest_rejectionReturnsFailureAndAllowsImmediateRetry() {
        fakeController.shouldSucceed = false
        assertFalse(coordinator.requestManualVolumePanel())
        fakeController.shouldSucceed = true
        assertTrue(coordinator.requestManualVolumePanel())
        assertEquals(2, fakeController.requestCount)
        assertEquals(0L, coordinator.totalEventsCount)
        assertEquals(0L, coordinator.triggeredCount)
        assertEquals(0L, coordinator.ignoredCount)
    }

}
