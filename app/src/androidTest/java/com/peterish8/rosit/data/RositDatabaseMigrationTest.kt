package com.peterish8.rosit.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RositDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RositDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migration5To6PreservesDraftAndAddsOrganizationAndAssetOrder() {
        val databaseName = "migration-5-6-test"
        helper.createDatabase(databaseName, 5).apply {
            execSQL(
                """INSERT INTO drafts (id, clientSaveId, title, body, eventDate, favorite, updatedAt, story, transcript)
                   VALUES ('draft-1', 'save-1', 'A note', 'Still here', 100, 0, 200, NULL, NULL)""".trimIndent(),
            )
            execSQL(
                """INSERT INTO draft_assets (draftId, stagingId, mimeType, byteCount, sha256)
                   VALUES ('draft-1', 'stage-1', 'image/jpeg', 4, 'hash-1')""".trimIndent(),
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(databaseName, 6, true, RositDatabase.MIGRATION_5_6)
        try {
            db.query("SELECT title, body, peopleIdsCsv, tagIdsCsv, bucketIdsCsv FROM drafts WHERE id = 'draft-1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("A note", cursor.getString(0))
                assertEquals("Still here", cursor.getString(1))
                assertEquals("", cursor.getString(2))
                assertEquals("", cursor.getString(3))
                assertEquals("", cursor.getString(4))
            }
            db.query("SELECT position FROM draft_assets WHERE stagingId = 'stage-1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        } finally {
            db.close()
        }
    }
}
