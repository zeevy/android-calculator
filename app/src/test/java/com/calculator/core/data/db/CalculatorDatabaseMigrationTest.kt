package com.calculator.core.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Guards user data across schema changes.
 *
 * Opens the first exported schema (version 4) and runs every migration in
 * [CalculatorDatabase.MIGRATIONS] up to [CalculatorDatabase.VERSION], then
 * checks the result matches the exported schema of that version. A version
 * bump without a matching migration fails here instead of wiping history on
 * the user's phone. Rows written at version 4 must still be there after.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CalculatorDatabaseMigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            CalculatorDatabase::class.java,
        )

    @Test
    fun migratesFromFirstExportedSchemaToCurrentVersion() {
        helper.createDatabase(DB_NAME, FIRST_EXPORTED_VERSION).use { db ->
            db.execSQL(
                "INSERT INTO history (id, expression, result, timestampUtc, type) " +
                    "VALUES (1, '2+3', '5', 1700000000000, 'BASIC')",
            )
            db.execSQL("INSERT INTO recent_unit_pair (category, fromSymbol, toSymbol) VALUES ('LENGTH', 'm', 'km')")
        }

        helper
            .runMigrationsAndValidate(
                DB_NAME,
                CalculatorDatabase.VERSION,
                true,
                *CalculatorDatabase.MIGRATIONS,
            ).use { db ->
                db.query("SELECT expression, result FROM history WHERE id = 1").use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals("2+3", c.getString(0))
                    assertEquals("5", c.getString(1))
                }
                db.query("SELECT COUNT(*) FROM recent_unit_pair").use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals(1, c.getInt(0))
                }
            }
    }

    private companion object {
        const val DB_NAME = "migration-test.db"
        const val FIRST_EXPORTED_VERSION = 4
    }
}
