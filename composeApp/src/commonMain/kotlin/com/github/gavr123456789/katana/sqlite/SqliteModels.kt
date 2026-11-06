package com.github.gavr123456789.katana.sqlite

import kotlinx.serialization.Serializable

@Serializable
enum class SqliteObjectType {
    TABLE,
    VIEW,
    TRIGGER,
    INDEX
}

@Serializable
data class SqliteObject(
    val name: String,
    val type: SqliteObjectType,
    val sql: String? = null
)

@Serializable
data class SqliteColumn(
    val name: String,
    val type: String,
    val notNull: Boolean,
    val defaultValue: String?,
    val isPrimaryKey: Boolean
)

@Serializable
data class SqliteForeignKey(
    val fromColumn: String,
    val targetTable: String,
    val targetColumn: String
)

@Serializable
data class SqliteIndex(
    val name: String,
    val isUnique: Boolean,
    val columns: List<String>
)

@Serializable
data class SqliteQueryResult(
    val columnNames: List<String>,
    val rows: List<List<SqliteValue>>
)

@Serializable
data class SqliteValue(
    val display: String,
    val raw: String? = null,
    val isNull: Boolean = false,
    val isBlob: Boolean = false
)
