package com.pocketaction.app

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@RunWith(AndroidJUnit4::class)
class HistoryRepositoryInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        context.deleteDatabase("pocket_action.db")
    }

    @After
    fun tearDown() {
        context.deleteDatabase("pocket_action.db")
    }

    @Test
    fun saveRunsAsynchronouslyAndDeliversResultOnMainThread() {
        val repository = HistoryRepository(context)
        val completed = CountDownLatch(1)
        val savedId = AtomicLong(-1L)
        val callbackOnMainThread = AtomicBoolean(false)

        repository.save("asynchronous capture") { id ->
            savedId.set(id)
            callbackOnMainThread.set(Looper.myLooper() == Looper.getMainLooper())
            completed.countDown()
        }

        assertTrue("Save callback did not arrive", completed.await(10, TimeUnit.SECONDS))
        repository.close()

        assertTrue("Expected a persisted row id", savedId.get() > 0L)
        assertTrue("Callback must be delivered on the main thread", callbackOnMainThread.get())

        val database = HistoryDb(context)
        try {
            assertEquals(
                listOf("asynchronous capture"),
                database.recent().map { it.text }
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun closeIsIdempotentAndRejectsLaterWorkSafely() {
        val repository = HistoryRepository(context)
        repository.close()
        repository.close()

        // A closed repository ignores new work instead of submitting to a shut-down executor.
        repository.recent { }
    }
}
