@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.gavr123456789.katana.sqlite

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocPointerTo
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import cnames.structs.sqlite3
import cnames.structs.sqlite3_stmt
import katana_sqlite.sqlite3_close_v2
import katana_sqlite.sqlite3_bind_double
import katana_sqlite.sqlite3_bind_null
import katana_sqlite.sqlite3_bind_text
import katana_sqlite.sqlite3_column_blob
import katana_sqlite.sqlite3_column_bytes
import katana_sqlite.sqlite3_column_count
import katana_sqlite.sqlite3_column_double
import katana_sqlite.sqlite3_column_int64
import katana_sqlite.sqlite3_column_name
import katana_sqlite.sqlite3_column_text
import katana_sqlite.sqlite3_changes
import katana_sqlite.sqlite3_bind_int64
import katana_sqlite.sqlite3_column_type
import katana_sqlite.sqlite3_errmsg
import katana_sqlite.sqlite3_finalize
import katana_sqlite.sqlite3_open_v2
import katana_sqlite.sqlite3_prepare_v2
import katana_sqlite.sqlite3_step
import platform.posix.memcpy

private const val SQLITE_OPEN_READONLY = 0x00000001
private const val SQLITE_OPEN_READWRITE = 0x00000002
private const val SQLITE_ROW = 100
private const val SQLITE_DONE = 101
private const val SQLITE_INTEGER = 1
private const val SQLITE_FLOAT = 2
private const val SQLITE_TEXT = 3
private const val SQLITE_BLOB = 4
private const val SQLITE_NULL = 5

actual class SqliteConnection actual constructor(path: String) : AutoCloseable {
    private var database: CPointer<sqlite3>?

    init {
        memScoped {
            val opened = allocPointerTo<sqlite3>()
            if (sqlite3_open_v2(path, opened.ptr, SQLITE_OPEN_READWRITE, null) != 0) {
                val message = opened.value?.let(::errorMessage) ?: "could not open sqlite file"
                opened.value?.let(::sqlite3_close_v2)
                error(message)
            }
            database = opened.value
        }
    }

    actual fun query(sql: String, args: List<String>): SqliteQueryResult = memScoped {
        val statement = allocPointerTo<sqlite3_stmt>()
        if (sqlite3_prepare_v2(database, sql, -1, statement.ptr, null) != 0) {
            error(errorMessage(database))
        }
        val sqliteStatement = statement.value ?: error("sqlite could not prepare query")
        try {
            args.forEachIndexed { index, value ->
                if (sqlite3_bind_text(sqliteStatement, index + 1, value, -1, null) != 0) {
                    error(errorMessage(database))
                }
            }
            val columnCount = sqlite3_column_count(sqliteStatement)
            val columnNames = (0 until columnCount).map { index ->
                sqlite3_column_name(sqliteStatement, index)?.toKString() ?: "column$index"
            }
            val rows = mutableListOf<List<SqliteValue>>()
            while (sqlite3_step(sqliteStatement) == SQLITE_ROW) {
                rows += (0 until columnCount).map { index ->
                    readValue(sqliteStatement, index, this)
                }
            }
            if (sqlite3_finalize(sqliteStatement) != 0) {
                error(errorMessage(database))
            }
            statement.value = null
            SqliteQueryResult(columnNames, rows)
        } catch (exception: Throwable) {
            sqlite3_finalize(sqliteStatement)
            throw exception
        }
    }

    actual fun execute(sql: String, args: List<SqliteValue>): Long = memScoped {
        val statement = allocPointerTo<sqlite3_stmt>()
        if (sqlite3_prepare_v2(database, sql, -1, statement.ptr, null) != 0) {
            error(errorMessage(database))
        }
        val sqliteStatement = statement.value ?: error("sqlite could not prepare statement")
        try {
            args.forEachIndexed { index, value ->
                val bound = when {
                    value.isNull || value.raw == null -> sqlite3_bind_null(sqliteStatement, index + 1)
                    value.raw.toLongOrNull() != null -> sqlite3_bind_int64(
                        sqliteStatement,
                        index + 1,
                        value.raw.toLong().convert()
                    )
                    value.raw.toDoubleOrNull() != null -> sqlite3_bind_double(
                        sqliteStatement,
                        index + 1,
                        value.raw.toDouble()
                    )
                    else -> sqlite3_bind_text(
                        sqliteStatement,
                        index + 1,
                        value.raw,
                        -1,
                        null
                    )
                }
                if (bound != 0) error(errorMessage(database))
            }
            val stepped = sqlite3_step(sqliteStatement)
            if (stepped != SQLITE_DONE && stepped != SQLITE_ROW) {
                error(errorMessage(database))
            }
            sqlite3_changes(database).toLong()
        } finally {
            sqlite3_finalize(sqliteStatement)
        }
    }

    override fun close() {
        database?.let(::sqlite3_close_v2)
        database = null
    }

    private fun errorMessage(database: CPointer<sqlite3>?): String {
        val text = database?.let(::sqlite3_errmsg)?.toKString() ?: "unknown sqlite error"
        return "sqlite error $text"
    }
}

private fun readValue(
    statement: CPointer<sqlite3_stmt>,
    index: Int,
    scope: kotlinx.cinterop.MemScope
): SqliteValue = when (sqlite3_column_type(statement, index)) {
    SQLITE_INTEGER -> SqliteValue(sqlite3_column_int64(statement, index).toString())
    SQLITE_FLOAT -> SqliteValue(sqlite3_column_double(statement, index).toString())
    SQLITE_NULL -> SqliteValue(display = "null", isNull = true)
    SQLITE_TEXT -> {
        val bytes = sqlite3_column_text(statement, index)
            ?: return SqliteValue(display = "null", isNull = true)
        val length = sqlite3_column_bytes(statement, index)
        val value = ByteArray(length.convert()).let { buffer ->
            buffer.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length.convert()) }
            buffer.decodeToString()
        }
        SqliteValue(display = value, raw = value)
    }
    SQLITE_BLOB -> {
        val bytes = sqlite3_column_blob(statement, index)
        val length = sqlite3_column_bytes(statement, index)
        if (bytes == null || length == 0) {
            SqliteValue(display = "(blob)", isBlob = true)
        } else {
            val size = length.convert<Int>()
            val value = ByteArray(size).let { buffer ->
                buffer.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, size.convert()) }
                "(blob $size)"
            }
            SqliteValue(display = value, isBlob = true)
        }
    }
    else -> {
        val bytes = sqlite3_column_text(statement, index)
            ?: return SqliteValue(display = "null", isNull = true)
        val length = sqlite3_column_bytes(statement, index)
        val text = ByteArray(length.convert()).let { buffer ->
            buffer.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length.convert()) }
            buffer.decodeToString()
        }
        SqliteValue(display = text, raw = text)
    }
}
