package com.calculator.core.data.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * Removes the `crashOptIn` key that older versions wrote. The app has no
 * crash reporter now, so the key is dead data.
 */
object RemoveCrashOptInMigration : DataMigration<Preferences> {
    private val CrashOptIn = booleanPreferencesKey("crashOptIn")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = CrashOptIn in currentData

    override suspend fun migrate(currentData: Preferences): Preferences =
        currentData.toMutablePreferences().apply { remove(CrashOptIn) }

    override suspend fun cleanUp() = Unit
}
