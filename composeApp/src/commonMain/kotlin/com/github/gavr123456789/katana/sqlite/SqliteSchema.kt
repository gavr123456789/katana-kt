package com.github.gavr123456789.katana.sqlite

import kotlinx.serialization.Serializable

@Serializable
data class SqliteTableSummary(
    val objectInfo: SqliteObject,
    val columns: List<SqliteColumn>,
    val foreignKeys: List<SqliteForeignKey>,
    val indexes: List<SqliteIndex>,
    val rowCount: Long
)

@Serializable
data class SqliteTablePage(
    val columns: List<String>,
    val rows: List<List<SqliteValue>>,
    val rowIds: List<Long?> = emptyList(),
    val isEditable: Boolean = false,
    val hasMore: Boolean
)

fun SqliteConnection.schemaObjects(): List<SqliteObject> = query(
    "select name, type, sql from sqlite_master " +
        "where name not like 'sqlite_%' and type in ('table', 'view') " +
        "order by case type when 'table' then 0 else 1 end, lower(name), name"
).rows.mapNotNull { row ->
    val type = row.getOrNull(1)?.raw?.let { typeText ->
        when (typeText.lowercase()) {
            "table" -> SqliteObjectType.TABLE
            "view" -> SqliteObjectType.VIEW
            else -> return@mapNotNull null
        }
    } ?: return@mapNotNull null
    SqliteObject(
        name = row.getOrNull(0)?.raw.orEmpty(),
        type = type,
        sql = row.getOrNull(2)?.raw
    )
}

fun SqliteConnection.columns(tableName: String): List<SqliteColumn> = query(
    "pragma table_info(${quotedIdentifier(tableName)})"
).rows.map { row ->
    SqliteColumn(
        name = row.getOrNull(1)?.raw.orEmpty(),
        type = row.getOrNull(2)?.raw.orEmpty().ifBlank { "any" },
        notNull = row.getOrNull(3)?.raw == "1",
        defaultValue = row.getOrNull(4)?.takeIf { !it.isNull }?.raw,
        isPrimaryKey = row.getOrNull(5)?.raw != "0"
    )
}

fun SqliteConnection.foreignKeys(tableName: String): List<SqliteForeignKey> = query(
    "pragma foreign_key_list(${quotedIdentifier(tableName)})"
).rows.map { row ->
    SqliteForeignKey(
        fromColumn = row.getOrNull(3)?.raw.orEmpty(),
        targetTable = row.getOrNull(2)?.raw.orEmpty(),
        targetColumn = row.getOrNull(4)?.raw.orEmpty().ifBlank { "rowid" }
    )
}

fun SqliteConnection.indexes(tableName: String): List<SqliteIndex> = query(
    "pragma index_list(${quotedIdentifier(tableName)})"
).rows.map { indexRow ->
    val indexName = indexRow.getOrNull(1)?.raw.orEmpty()
    SqliteIndex(
        name = indexName,
        isUnique = indexRow.getOrNull(2)?.raw == "1",
        columns = query("pragma index_info(${quotedIdentifier(indexName)})")
            .rows.mapNotNull { it.getOrNull(2)?.raw }
    )
}

fun SqliteConnection.rowCount(tableName: String): Long = query(
    "select count(*) from ${quotedIdentifier(tableName)}"
).rows.firstOrNull()?.firstOrNull()?.raw?.toLongOrNull() ?: 0L

fun SqliteConnection.tableSummary(tableName: String): SqliteTableSummary {
    val objectInfo = schemaObjects().firstOrNull { it.name == tableName }
        ?: SqliteObject(tableName, SqliteObjectType.TABLE)
    return SqliteTableSummary(
        objectInfo = objectInfo,
        columns = columns(tableName),
        foreignKeys = foreignKeys(tableName),
        indexes = indexes(tableName),
        rowCount = rowCount(tableName)
    )
}

fun SqliteConnection.tablePage(
    tableName: String,
    offset: Int,
    limit: Int,
    filter: String? = null,
    relation: SqliteForeignKey? = null,
    relationValue: String? = null
): SqliteTablePage {
    val filterText = filter?.trim().orEmpty()
    val tableColumns = columns(tableName)
    val relationClause = if (relation != null && relationValue != null && relationValue.isNotBlank()) {
        "cast(${quotedIdentifier(relation.fromColumn)} as text) = ?"
    } else {
        null
    }
    val filterClause = if (filterText.isBlank() || tableColumns.isEmpty()) {
        ""
    } else {
        " or " + tableColumns.joinToString(" or ") { column ->
            "cast(${quotedIdentifier(column.name)} as text) like ? escape '!'"
        }
    }
    val whereClause = when {
        relationClause != null -> " where $relationClause$filterClause"
        filterText.isNotBlank() && tableColumns.isNotEmpty() -> {
            " where " + tableColumns.joinToString(" or ") { column ->
                "cast(${quotedIdentifier(column.name)} as text) like ? escape '!'"
            }
        }
        else -> ""
    }
    val args = buildList {
        if (relationClause != null && relationValue != null) add(relationValue)
        if (filterText.isNotBlank() && tableColumns.isNotEmpty()) repeat(tableColumns.size) { add(likeContains(filterText)) }
    }
    val usesRowId = supportsRowId(tableName)
    val selectSql = if (usesRowId) {
        "select rowid, * from ${quotedIdentifier(tableName)}$whereClause limit ? offset ?"
    } else {
        "select * from ${quotedIdentifier(tableName)}$whereClause limit ? offset ?"
    }
    val result = query(selectSql, args + limit.toString() + offset.toString())
    val rowIds = if (usesRowId) {
        result.rows.map { row -> row.firstOrNull()?.raw?.toLongOrNull() }
    } else {
        emptyList()
    }
    val displayColumns = if (usesRowId) result.columnNames.drop(1) else result.columnNames
    val displayRows = if (usesRowId) result.rows.map { it.drop(1) } else result.rows
    val loaded = displayRows.size
    val hasMore = loaded == limit
    return SqliteTablePage(
        columns = displayColumns,
        rows = displayRows,
        rowIds = rowIds,
        isEditable = usesRowId,
        hasMore = hasMore
    )
}

/** returns the first non id field of the referenced row as a short hint */
fun SqliteConnection.relatedRowHint(
    tableName: String,
    targetColumn: String,
    targetValue: String
): String? {
    val usesRowId = supportsRowId(tableName)
    val whereClause = "where cast(${quotedIdentifier(targetColumn)} as text) = ? limit 1"
    val selectSql = if (usesRowId) {
        "select rowid, * from ${quotedIdentifier(tableName)} $whereClause"
    } else {
        "select * from ${quotedIdentifier(tableName)} $whereClause"
    }
    val result = query(selectSql, listOf(targetValue))
    val row = result.rows.firstOrNull() ?: return null
    val names = if (usesRowId) result.columnNames.drop(1) else result.columnNames
    val values = if (usesRowId) row.drop(1) else row
    val targetName = targetColumn.lowercase()
    val hintText = names.zip(values).firstOrNull { (name, value) ->
        val lowerName = name.lowercase()
        lowerName != "id" && !lowerName.endsWith("_id") && lowerName != targetName && !value.isNull
    }?.second?.display?.takeIf { it.isNotBlank() }
    return hintText
}

/** returns referenced table plus target key when a foreign key cell is activated */
fun foreignKeyForColumn(
    foreignKeys: List<SqliteForeignKey>,
    columnName: String
): SqliteForeignKey? = foreignKeys.firstOrNull { it.fromColumn == columnName }

fun quotedIdentifier(identifier: String): String = "\"${identifier.replace("\"", "\"\"")}\""

private fun SqliteConnection.supportsRowId(tableName: String): Boolean {
    val declaration = query(
        "select sql from sqlite_master where lower(name) = lower(${quotedIdentifier(tableName)}) and type = 'table'"
    ).rows.firstOrNull()?.firstOrNull()?.raw ?: return false
    return !declaration.uppercase().contains("WITHOUT ROWID")
}

private fun SqliteValue.bindableValue(): SqliteValue = when {
    isNull -> this
    raw == null -> copy(raw = display)
    else -> this
}

fun SqliteConnection.updateCell(
    tableName: String,
    rowId: Long,
    columnName: String,
    value: SqliteValue
): Long = execute(
    "update ${quotedIdentifier(tableName)} set ${quotedIdentifier(columnName)} = ? where rowid = $rowId",
    listOf(value.bindableValue())
)

fun SqliteConnection.deleteRows(tableName: String, rowIds: List<Long>): Long {
    if (rowIds.isEmpty()) return 0L
    val placeholders = rowIds.joinToString(", ") { it.toString() }
    return execute(
        "delete from ${quotedIdentifier(tableName)} where rowid in ($placeholders)",
        emptyList()
    )
}

fun SqliteConnection.insertRow(tableName: String, values: List<Pair<String, SqliteValue>>): Long {
    if (values.isEmpty()) return execute("insert into ${quotedIdentifier(tableName)} default values")
    val names = values.joinToString(", ") { quotedIdentifier(it.first) }
    val placeholders = values.joinToString(", ") { "?" }
    return execute(
        "insert into ${quotedIdentifier(tableName)} ($names) values ($placeholders)",
        values.map { it.second.bindableValue() }
    )
}

private fun likeContains(value: String): String {
    val escaped = value
        .replace("!", "!!")
        .replace("%", "!%")
        .replace("_", "!_")
    return "%$escaped%"
}
