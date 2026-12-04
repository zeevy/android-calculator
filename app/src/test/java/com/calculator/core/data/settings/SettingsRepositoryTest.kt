package com.calculator.core.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.calculator.core.data.di.DataModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Verifies that [DataStoreSettingsRepository] writes round-trip through
 * DataStore and that values survive a fresh repository instance pointed
 * at the same file (the persistence guarantee that matters for
 * settings).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val testFile = context.preferencesDataStoreFile("settings_test")

    @Before
    fun cleanFile() {
        if (testFile.exists()) testFile.delete()
    }

    @After
    fun cleanUp() {
        if (testFile.exists()) testFile.delete()
    }

    @Test
    fun corruptSettingsFileGivesDefaultsInsteadOfACrash() =
        runTest {
            val appFile = context.preferencesDataStoreFile("user_settings")
            appFile.parentFile?.mkdirs()
            appFile.writeBytes(byteArrayOf(0x7f, 0x00, 0x13, 0x37, 0x42))
            try {
                val repo = DataStoreSettingsRepository(DataModule.provideUserSettingsDataStore(context))
                assertEquals(UserSettings(), repo.settings.first())
                // The corrupt file is replaced, so new choices save again.
                repo.setTheme(UserSettings.ThemeOption.Dark)
                assertEquals(UserSettings.ThemeOption.Dark, repo.settings.first().theme)
            } finally {
                appFile.delete()
            }
        }

    @Test
    fun timezonePairIsSavedTogether() =
        runTest {
            val repo = DataStoreSettingsRepository(newDataStore())
            repo.setLastTzPair("Europe/Paris", "Asia/Tokyo")
            val saved = repo.settings.first()
            assertEquals("Europe/Paris", saved.lastTzFromZone)
            assertEquals("Asia/Tokyo", saved.lastTzToZone)
        }

    @Test
    fun defaultsAreReturnedWhenNoValuesAreStored() =
        runTest {
            val repo = DataStoreSettingsRepository(newDataStore())
            repo.settings.test {
                val snapshot = awaitItem()
                assertEquals(UserSettings.ThemeOption.System, snapshot.theme)
                assertTrue(snapshot.dynamicColor)
                assertTrue(snapshot.haptics)
                assertTrue(snapshot.sound)
                assertEquals(UserSettings.DEFAULT_PRECISION, snapshot.precision)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun writesPersistAcrossRepositoryInstances() =
        runTest {
            val store = newDataStore()
            val first = DataStoreSettingsRepository(store)
            first.setTheme(UserSettings.ThemeOption.Dark)
            first.setSound(false)
            first.setPrecision(10)

            val second = DataStoreSettingsRepository(store)
            second.settings.test {
                val snapshot = awaitItem()
                assertEquals(UserSettings.ThemeOption.Dark, snapshot.theme)
                assertFalse(snapshot.sound)
                assertEquals(10, snapshot.precision)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun precisionIsClampedToTheValidRange() =
        runTest {
            val repo = DataStoreSettingsRepository(newDataStore())
            repo.setPrecision(99) // out of range
            repo.settings.test {
                assertEquals(UserSettings.PRECISION_RANGE.last, awaitItem().precision)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun storedPrecisionOutsideTheRangeIsClampedOnRead() =
        runTest {
            val store = newDataStore()
            val repo = DataStoreSettingsRepository(store)
            store.edit { it[intPreferencesKey("precision")] = 99 }
            assertEquals(UserSettings.PRECISION_RANGE.last, repo.settings.first().precision)
            store.edit { it[intPreferencesKey("precision")] = 2 }
            assertEquals(UserSettings.PRECISION_RANGE.first, repo.settings.first().precision)
        }

    @Test
    fun removeCrashOptInMigrationDropsOnlyThatKey() =
        runTest {
            val crashOptIn = booleanPreferencesKey("crashOptIn")
            val precision = intPreferencesKey("precision")
            val old = preferencesOf(crashOptIn to true, precision to 9)

            assertTrue(RemoveCrashOptInMigration.shouldMigrate(old))
            val migrated = RemoveCrashOptInMigration.migrate(old)

            assertFalse(crashOptIn in migrated)
            assertEquals(9, migrated[precision])
            assertFalse(RemoveCrashOptInMigration.shouldMigrate(migrated))
        }

    @Test
    fun migrationRunsWhenTheStoreIsOpened() =
        runTest {
            val crashOptIn = booleanPreferencesKey("crashOptIn")
            // The first store is closed (its scope cancelled) before the file is reopened.
            val oldStoreScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
            PreferenceDataStoreFactory
                .create(scope = oldStoreScope) { testFile }
                .edit { it[crashOptIn] = true }
            oldStoreScope.cancel()
            val reopened =
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    migrations = listOf(RemoveCrashOptInMigration),
                ) { testFile }
            assertFalse(crashOptIn in reopened.data.first())
        }

    private fun newDataStore() =
        PreferenceDataStoreFactory.create { testFile }
}
