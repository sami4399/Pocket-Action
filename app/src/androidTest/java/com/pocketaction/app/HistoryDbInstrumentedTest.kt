package com.pocketaction.app

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryDbInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: HistoryDb

    @Before
    fun setUp() {
        context.deleteDatabase("pocket_action.db")
        database = HistoryDb(context)
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase("pocket_action.db")
    }

    @Test
    fun savesAndReturnsCapturesNewestFirst() {
        val firstId = database.save("first capture")
        val secondId = database.save("second capture")

        val captures = database.recent()

        assertTrue(firstId > 0)
        assertTrue(secondId > firstId)
        assertEquals(listOf("second capture", "first capture"), captures.map { it.text })
    }

    @Test
    fun searchTreatsPercentAndUnderscoreAsLiteralCharacters() {
        database.save("100% ready")
        database.save("100X ready")
        database.save("file_name.txt")
        database.save("filename.txt")

        assertEquals(listOf("100% ready"), database.search("%").map { it.text })
        assertEquals(listOf("file_name.txt"), database.search("_").map { it.text })
    }

    @Test
    fun blankSearchReturnsAllCaptures() {
        database.save("one")
        database.save("two")

        assertEquals(2, database.search("   ").size)
    }

    @Test
    fun deleteAndClearAllRemoveOnlyExpectedRows() {
        val keepId = database.save("keep")
        val removeId = database.save("remove")

        assertEquals(1, database.delete(removeId))
        assertEquals(listOf("keep"), database.recent().map { it.text })
        assertEquals(1, database.delete(keepId))
        database.save("clear me")
        assertEquals(1, database.clearAll())
        assertTrue(database.recent().isEmpty())
    }

    @Test
    fun upgradingVersionOnePreservesCapturesAndCreatesIndex() {
        // Replace the fresh v2 database from setUp() with a realistic v1 database.
        database.close()
        context.deleteDatabase("pocket_action.db")
        val legacy = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("pocket_action.db"), null)
        legacy.execSQL(
            """CREATE TABLE captures (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                body TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        legacy.execSQL(
            "INSERT INTO captures(body, created_at) VALUES (?, ?)",
            arrayOf<Any>("legacy capture", 123456789L)
        )
        legacy.version = 1
        legacy.close()

        // Opening the helper triggers the v1 -> v2 migration.
        database = HistoryDb(context)

        val captures = database.recent()
        assertEquals(1, captures.size)
        assertEquals("legacy capture", captures.single().text)
        assertEquals(123456789L, captures.single().createdAt)

        database.readableDatabase.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'index' AND name = ?",
            arrayOf("index_captures_created_at")
        ).use { cursor ->
            assertTrue("created_at index should exist after migration", cursor.moveToFirst())
        }
    }

    @Test
    fun blankCaptureIsNotPersisted() {
        assertEquals(-1L, database.save("  "))
        assertTrue(database.recent().isEmpty())
    }
}
