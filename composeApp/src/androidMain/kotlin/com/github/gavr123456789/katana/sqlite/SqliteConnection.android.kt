package com.github.gavr123456789.katana.sqlite

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.github.gavr123456789.katana.AndroidSafFiles
import java.io.File

actual class SqliteConnection actual constructor(path: String) : AutoCloseable {
    private val database: SQLiteDatabase
    private val sourcePath: String = path
    private var temporaryFile: File? = null
    private var hasWrites = false

    init {
        val localFile = localFile(path)
        database = SQLiteDatabase.openDatabase(localFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        temporaryFile = localFile
    }

    /** android saf paths are copied to app cache because sqlite needs a normal file path */
    private fun localFile(path: String): File {
        if (!AndroidSafFiles.isSafPath(path)) return File(path)
        val temporary = File.createTempFile("katana-sqlite", ".db")
        AndroidSafFiles.openInput(path)?.use { input ->
            temporary.outputStream().use(input::copyTo)
        } ?: run {
            temporary.delete()
            error("the selected sqlite file is unavailable")
        }
        return temporary
    }

    actual fun query(sql: String, args: List<String>): SqliteQueryResult {
        val cursor = database.rawQuery(sql, args.toTypedArray<String?>())
        try {
            val columns = cursor.columnNames.toList()
            val rows = mutableListOf<List<SqliteValue>>()
            while (cursor.moveToNext()) {
                rows += columns.indices.map { index -> cursorValue(cursor, index) }
            }
            return SqliteQueryResult(columns, rows)
        } finally {
            cursor.close()
        }
    }

    private fun cursorValue(cursor: Cursor, index: Int): SqliteValue {
        if (cursor.isNull(index)) return SqliteValue(display = "null", isNull = true)
        val value = when (cursor.getType(index)) {
            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index).toString()
            Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index).toString()
            Cursor.FIELD_TYPE_BLOB -> "(blob)"
            else -> cursor.getString(index) ?: return SqliteValue(display = "null", isNull = true)
        }
        return SqliteValue(
            display = value,
            raw = if (value == "(blob)") null else value,
            isBlob = value == "(blob)"
        )
    }

    actual fun execute(sql: String, args: List<SqliteValue>): Long {
        val statement = database.compileStatement(sql)
        try {
            args.forEachIndexed { index, value ->
                val raw = value.raw
                when {
                    value.isNull || raw == null -> statement.bindNull(index + 1)
                    raw.toLongOrNull() != null -> statement.bindLong(index + 1, raw.toLong())
                    raw.toDoubleOrNull() != null -> statement.bindDouble(index + 1, raw.toDouble())
                    else -> statement.bindString(index + 1, raw)
                }
            }
            val changes = statement.executeUpdateDelete()
            hasWrites = true
            return changes.toLong()
        } finally {
            statement.close()
        }
    }

    override fun close() {
        database.close()
        if (hasWrites && temporaryFile != null) {
            val outputUri = AndroidSafFiles.documentUri(sourcePath)
            outputUri?.let { uri ->
                AndroidSafFiles.openOutput(uri)?.use { output ->
                    temporaryFile!!.inputStream().use { input -> input.copyTo(output) }
                }
            }
        }
        temporaryFile?.delete()
        temporaryFile = null
    }
}
