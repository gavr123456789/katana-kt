package com.github.gavr123456789.katana.sqlite

/**
 * one writable connection to one sqlite file
 * platform code owns the low level driver
 */
expect class SqliteConnection(path: String) : AutoCloseable {
    fun query(sql: String, args: List<String> = emptyList()): SqliteQueryResult
    fun execute(sql: String, args: List<SqliteValue> = emptyList()): Long
}
