package com.pocketaction.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryDbTest {
    private lateinit var context: Context
    private lateinit var db: HistoryDb

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("pocket_action.db")
        db = HistoryDb(context)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase("pocket_action.db")
    }

    @Test
    fun savesAndReturnsCapturesNewestFirst() {
        val first = db.save("first capture")
        val second = db.save("second capture")

        assertTrue(first > 0)
        assertTrue(second > first)
        assertEquals(listOf("second capture", "first capture"), db.recent().map { it.text })
    }

    @Test
    fun rejectsBlankCaptures() {
        assertEquals(-1L, db.save("  "))
        assertTrue(db.recent().isEmpty())
    }

    @Test
    fun searchesLiteralTextAndIgnoresCase() {
        db.save("Invoice 100% complete")
        db.save("invoice pending")

        assertEquals(listOf("Invoice 100% complete"), db.search("100%").map { it.text })
        assertEquals(2, db.search("INVOICE").size)
    }

    @Test
    fun deletesOneCaptureAndCanClearHistory() {
        val keep = db.save("keep")
        val remove = db.save("remove")

        assertEquals(1, db.delete(remove))
        assertEquals(listOf("keep"), db.recent().map { it.text })
        assertEquals(1, db.clearAll())
        assertTrue(db.recent().isEmpty())
        assertTrue(keep > 0)
    }
}
