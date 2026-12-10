package com.pocketaction.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Serialises capture database work off the main thread.
 * Results are delivered on the main thread and dropped after close().
 */
class HistoryRepository(context: Context) {
    private val database = HistoryDb(context.applicationContext)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val lifecycleLock = Any()
    private var closed = false

    fun save(text: String, callback: (Long) -> Unit) =
        submit({ database.save(text) }, callback)

    fun recent(limit: Int? = null, callback: (List<SavedCapture>) -> Unit) =
        submit({ database.recent(limit) }, callback)

    fun search(query: String, callback: (List<SavedCapture>) -> Unit) =
        submit({ database.search(query) }, callback)

    fun delete(id: Long, callback: (Int) -> Unit) =
        submit({ database.delete(id) }, callback)

    fun clearAll(callback: (Int) -> Unit) =
        submit({ database.clearAll() }, callback)

    private fun <T> submit(operation: () -> T, callback: (T) -> Unit) {
        synchronized(lifecycleLock) {
            if (closed) return
            // Enqueue while holding the same lock used by close(), so shutdown
            // cannot race between the closed check and executor.execute().
            executor.execute {
                val result = try {
                    operation()
                } catch (error: Exception) {
                    android.util.Log.e("HistoryRepository", "Database operation failed", error)
                    null
                }
                if (result != null) {
                    main.post {
                        val shouldDeliver = synchronized(lifecycleLock) { !closed }
                        if (shouldDeliver) callback(result)
                    }
                }
            }
        }
    }

    fun close() {
        synchronized(lifecycleLock) {
            if (closed) return
            closed = true
            // This task is queued after all accepted operations; the database
            // is closed only after those operations have completed.
            executor.execute { database.close() }
            executor.shutdown()
        }
    }
}
