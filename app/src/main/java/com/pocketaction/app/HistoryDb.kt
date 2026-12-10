package com.pocketaction.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class SavedCapture(val id: Long, val text: String, val createdAt: Long)

class HistoryDb(context: Context) :
    SQLiteOpenHelper(context, "pocket_action.db", null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE captures (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                body TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        createIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Keep existing captures intact when adding indexes or future schema changes.
        if (oldVersion < 2) createIndexes(db)
    }

    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_captures_created_at ON captures(created_at DESC)")
    }

    fun save(text: String): Long {
        if (text.isBlank()) return -1L
        val values = ContentValues().apply {
            put("body", text)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("captures", null, values)
    }

    fun recent(limit: Int? = null): List<SavedCapture> =
        queryCaptures(null, null, limit)

    /**
     * Search is performed by SQLite rather than loading the entire history into memory.
     * instr() treats the user's query literally, unlike LIKE where '%' and '_' are wildcards.
     */
    fun search(query: String): List<SavedCapture> {
        val normalized = query.trim()
        if (normalized.isEmpty()) return emptyList()
        return queryCaptures("instr(lower(body), lower(?)) > 0", arrayOf(normalized), null)
    }

    private fun queryCaptures(
        selection: String?,
        selectionArgs: Array<String>?,
        limit: Int?
    ): List<SavedCapture> {
        val result = mutableListOf<SavedCapture>()
        readableDatabase.query(
            "captures",
            arrayOf("id", "body", "created_at"),
            selection,
            selectionArgs,
            null,
            null,
            "created_at DESC",
            limit?.coerceAtLeast(1)?.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += SavedCapture(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getLong(2)
                )
            }
        }
        return result
    }

    fun delete(id: Long): Int =
        writableDatabase.delete("captures", "id = ?", arrayOf(id.toString()))

    fun clearAll(): Int = writableDatabase.delete("captures", null, null)

    companion object {
        private const val DATABASE_VERSION = 2
    }
}
