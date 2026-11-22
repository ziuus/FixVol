package com.fixvol.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testScope = TestScope(UnconfinedTestDispatcher())

    private fun createRepository(): SettingsRepository {
        val testFile = tempFolder.newFile("test_settings_${System.nanoTime()}.preferences_pb")
        val testDataStore = PreferenceDataStoreFactory.create(
            scope = testScope,
            produceFile = { testFile }
        )
        return SettingsRepository(dataStoreOverride = testDataStore)
    }

    @Test
    fun defaultSettings_hasValidInitialValues() = runTest {
        val repo = createRepository()
        val settings = repo.settingsFlow.first()
        assertTrue(settings.enabled)
        assertTrue(settings.floatingButtonEnabled)
        assertTrue(settings.floatingControlsEnabled)
        assertEquals(0, settings.floatingButtonX)
        assertEquals(100, settings.floatingButtonY)
        assertEquals(2500L, settings.cooldownMs)
        assertTrue(settings.triggerOnlyOnFirstPlay)
        assertFalse(settings.debugLogging)
    }

    @Test
    fun setFloatingPosition_updatesCoordinates() = runTest {
        val repo = createRepository()
        repo.setFloatingPosition(150, 420)
        val settings = repo.settingsFlow.first()
        assertEquals(150, settings.floatingButtonX)
        assertEquals(420, settings.floatingButtonY)
    }

    @Test
    fun setFloatingButtonPosition_updatesCoordinates() = runTest {
        val repo = createRepository()
        repo.setFloatingButtonPosition(220, 680)
        val settings = repo.settingsFlow.first()
        assertEquals(220, settings.floatingButtonX)
        assertEquals(680, settings.floatingButtonY)
    }

    @Test
    fun setFloatingButtonEnabled_updatesState() = runTest {
        val repo = createRepository()
        repo.setFloatingButtonEnabled(false)
        val settings = repo.settingsFlow.first()
        assertFalse(settings.floatingButtonEnabled)
        assertFalse(settings.floatingControlsEnabled)

        repo.setFloatingButtonEnabled(true)
        val updated = repo.settingsFlow.first()
        assertTrue(updated.floatingButtonEnabled)
    }

    @Test
    fun setCooldownMs_updatesCooldown() = runTest {
        val repo = createRepository()
        repo.setCooldownMs(3500L)
        val settings = repo.settingsFlow.first()
        assertEquals(3500L, settings.cooldownMs)
    }
}
