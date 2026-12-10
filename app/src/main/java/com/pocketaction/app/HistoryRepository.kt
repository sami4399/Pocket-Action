package com.pocketaction.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Serialises all capture database work off the main thread.
 * Results are delivered on the main thread and dropped after close().
 */
class HistoryRepository(context: Context) {
    private val database = HistoryDb(context.applicationContext)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val closed = AtomicBoolean(false)

    fun save(text: String, callback: (Long) -> Unit) = submit({ database.save(text) }, callback)
    fun recent(limit: Int? = null, callback: (List<SavedCapture>) -> Unit) =
        submit({ database.recent(limit) }, callback)
    fun search(query: String, callback: (List<SavedCapture>) -> Unit) =
        submit({ database.search(query) }, callback)
    fun delete(id: Long, callback: (Int) -> Unit) =
        submit({ database.delete(id) }, callback)
    fun clearAll(callback: (Int) -> Unit) =
        submit({ database.clearAll() }, callback)

    private fun <T> submit(operation: () -> T, callback: (T) -> Unit) {
        if (closed.get()) return
        executor.execute {
            val result = try {
                operation()
            } catch (error: Exception) {
                android.util.Log.e("HistoryRepository", "Database operation failed", error)
                null
            }
            if (result != null && !closed.get()) {
                main.post { if (!closed.get()) callback(result) }
            }
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        executor.execute { database.close() }
        executor.shutdown()
    }
}
