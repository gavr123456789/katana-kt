package com.github.gavr123456789.katana.sqlite

import java.sql.Connection
import java.sql.DriverManager

actual class SqliteConnection actual constructor(path: String) : AutoCloseable {
    private val connection: Connection

    init {
        connection = DriverManager.getConnection("jdbc:sqlite:$path")
    }

    actual fun query(sql: String, args: List<String>): SqliteQueryResult {
        val statement = connection.prepareStatement(sql)
        try {
            args.forEachIndexed { index, value -> statement.setString(index + 1, value) }
            val hasRows = statement.execute()
            if (!hasRows) return SqliteQueryResult(emptyList(), emptyList())

            val resultSet = statement.resultSet
            val columns = (1..resultSet.metaData.columnCount)
                .map(resultSet.metaData::getColumnLabel)
            val rows = mutableListOf<List<SqliteValue>>()
            while (resultSet.next()) {
                rows += columns.indices.map { index ->
                    val value = resultSet.getObject(index + 1)
                    val text = value?.toString()
                    SqliteValue(
                        display = text ?: "null",
                        raw = text,
                        isNull = value == null,
                        isBlob = value is ByteArray
                    )
                }
            }
            return SqliteQueryResult(columns, rows)
        } finally {
            statement.close()
        }
    }

    actual fun execute(sql: String, args: List<SqliteValue>): Long {
        val statement = connection.prepareStatement(sql)
        try {
            args.forEachIndexed { index, value ->
                if (value.isNull) {
                    statement.setNull(index + 1, java.sql.Types.NULL)
                } else {
                    statement.setObject(index + 1, value.sqliteJdbcValue())
                }
            }
            return statement.executeUpdate().toLong()
        } finally {
            statement.close()
        }
    }

    override fun close() {
        connection.close()
    }
}

private fun SqliteValue.sqliteJdbcValue(): Any = when {
    raw == null -> ""
    raw.toLongOrNull() != null -> raw.toLong()
    raw.toDoubleOrNull() != null -> raw.toDouble()
    else -> raw
}
