package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.PreviewEntry
import com.github.gavr123456789.katana.sqlite.SqliteColumn
import com.github.gavr123456789.katana.sqlite.SqliteConnection
import com.github.gavr123456789.katana.sqlite.SqliteForeignKey
import com.github.gavr123456789.katana.sqlite.SqliteIndex
import com.github.gavr123456789.katana.sqlite.SqliteObject
import com.github.gavr123456789.katana.sqlite.SqliteObjectType
import com.github.gavr123456789.katana.sqlite.SqliteQueryResult
import com.github.gavr123456789.katana.sqlite.SqliteTablePage
import com.github.gavr123456789.katana.sqlite.SqliteTableSummary
import com.github.gavr123456789.katana.sqlite.SqliteValue
import com.github.gavr123456789.katana.sqlite.deleteRows
import com.github.gavr123456789.katana.sqlite.relatedRowHint
import com.github.gavr123456789.katana.sqlite.foreignKeyForColumn
import com.github.gavr123456789.katana.sqlite.foreignKeys
import com.github.gavr123456789.katana.sqlite.insertRow
import com.github.gavr123456789.katana.sqlite.schemaObjects
import com.github.gavr123456789.katana.sqlite.tablePage
import com.github.gavr123456789.katana.sqlite.tableSummary
import com.github.gavr123456789.katana.sqlite.updateCell
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val sqlitePageSize = 100
@Composable
fun SqlitePreviewColumn(
    path: String,
    fileName: String,
    isExpanded: Boolean,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    shape: Shape,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    shouldRequestKeyboardFocus: Boolean,
    onKeyboardFocusRequestConsumed: () -> Unit,
    keyboardShortcutsEnabled: Boolean,
    isEditorTarget: Boolean,
    onEditorStateChanged: (SqliteEditorUiState) -> Unit,
    editorRequest: SqliteEditorRequest?,
    onEditorActionHandled: (Long) -> Unit
) {
    var database by remember(path) { mutableStateOf<SqliteConnection?>(null) }
    var openError by remember(path) { mutableStateOf<String?>(null) }
    var schema by remember(path) { mutableStateOf<List<SqliteObject>?>(null) }
    var schemaVersion by remember(path) { mutableStateOf(0) }
    var selectedEntryId by remember(path) { mutableStateOf<String?>(null) }
    var tableSummaries = remember(path) { mutableStateMapOf<String, SqliteTableSummary>() }
    var tablePage by remember(path) { mutableStateOf<SqliteTablePage?>(null) }
    var pageOffset by remember(path) { mutableStateOf(0) }
    var filterText by remember(path) { mutableStateOf("") }
    var relationTarget by remember(path) { mutableStateOf<SqliteRelationTarget?>(null) }
    var isFilterInputFocused by remember(path) { mutableStateOf(false) }
    var pageState by remember(path) { mutableStateOf(SqliteLoadState()) }
    var summaryState by remember(path) { mutableStateOf(SqliteLoadState()) }
    var selectedRowIds by remember(path) { mutableStateOf(emptySet<Long>()) }
    var dirtyCells = remember(path) { mutableStateMapOf<SqliteCellKey, SqliteValue>() }
    var relationHints = remember(path) { mutableStateMapOf<String, String>() }
    var editorError by remember(path) { mutableStateOf<String?>(null) }
    var showInsertDialog by remember(path) { mutableStateOf(false) }
    var showDeleteDialog by remember(path) { mutableStateOf(false) }
    var insertValues = remember(path) { mutableStateMapOf<String, String>() }
    var showSqlDialog by remember(path) { mutableStateOf(false) }
    var sqlText by remember(path) { mutableStateOf("") }
    var sqlOutput by remember(path) { mutableStateOf("") }

    LaunchedEffect(path, schemaVersion) {
        val previousDatabase = database
        previousDatabase?.close()
        database = null
        schema = null
        selectedEntryId = null
        tableSummaries.clear()
        tablePage = null
        selectedRowIds = emptySet()
        dirtyCells.clear()
        openError = null
        editorError = null
        try {
            val opened = SqliteConnection(path)
            database = opened
            schema = withContext(Dispatchers.Default) { opened.schemaObjects() }
        } catch (error: Throwable) {
            openError = error.message ?: "could not open this sqlite file"
        }
    }

    DisposableEffect(path) {
        onDispose {
            database?.close()
            database = null
        }
    }

    val entries = remember(schema) { sqlitePreviewEntries(schema.orEmpty()) }
    val selectedObject = selectedEntryId?.removePrefix("object:")?.let { id ->
        schema.orEmpty().firstOrNull { it.name == id }
    }
    val selectedTableName = selectedObject?.name

    LaunchedEffect(database, selectedTableName) {
        val connection = database ?: return@LaunchedEffect
        val objectName = selectedTableName ?: return@LaunchedEffect
        if (objectName in tableSummaries.keys) return@LaunchedEffect
        summaryState = SqliteLoadState(loading = true)
        summaryState = try {
            val summary = withContext(Dispatchers.Default) { connection.tableSummary(objectName) }
            tableSummaries[objectName] = summary
            SqliteLoadState()
        } catch (error: Throwable) {
            SqliteLoadState(error = error.message ?: "could not read table details")
        }
    }

    LaunchedEffect(database, selectedTableName, pageOffset, filterText, relationTarget) {
        val connection = database ?: return@LaunchedEffect
        val tableName = selectedTableName ?: return@LaunchedEffect
        pageState = SqliteLoadState(loading = true)
        pageState = try {
            val text = filterText
            val relation = relationTarget
            val page = withContext(Dispatchers.Default) {
                connection.tablePage(
                    tableName = tableName,
                    offset = pageOffset,
                    limit = sqlitePageSize,
                    filter = text.takeIf { it.isNotBlank() },
                    relation = relation?.let { target ->
                        connection.foreignKeys(tableName).firstOrNull { it.fromColumn == target.columnName }
                    },
                    relationValue = relation?.value
                )
            }
            tablePage = page
            SqliteLoadState()
        } catch (error: Throwable) {
            SqliteLoadState(error = error.message ?: "could not read table rows")
        }
    }

    val summary = selectedTableName?.let(tableSummaries::get)
    val canEdit = selectedObject?.type == SqliteObjectType.TABLE && tablePage?.isEditable == true

    LaunchedEffect(tablePage?.rowIds) {
        val rowIds = tablePage?.rowIds?.filterNotNull()?.toSet() ?: emptySet()
        selectedRowIds = selectedRowIds.intersect(rowIds)
    }

    LaunchedEffect(path, isEditorTarget, selectedTableName, canEdit, selectedRowIds.size, dirtyCells.size, editorError) {
        if (isEditorTarget) {
            onEditorStateChanged(
                SqliteEditorUiState(
                    path = path,
                    tableName = selectedTableName,
                    canEdit = canEdit,
                    selectedRowCount = selectedRowIds.size,
                    pendingChangeCount = dirtyCells.size
                )
            )
        }
    }

    LaunchedEffect(editorRequest, database, selectedTableName) {
        val request = editorRequest ?: return@LaunchedEffect
        val connection = database ?: return@LaunchedEffect
        val tableName = selectedTableName ?: return@LaunchedEffect
        if (!canEdit) {
            onEditorActionHandled(request.id)
            return@LaunchedEffect
        }
        editorError = try {
            when (request.action) {
                SqliteEditorAction.ADD_ROW -> {
                    showInsertDialog = true
                    null
                }
                SqliteEditorAction.DELETE_ROWS -> {
                    showDeleteDialog = true
                    null
                }
                SqliteEditorAction.COMMIT -> {
                    val changes = dirtyCells.entries.toList()
                    withContext(Dispatchers.Default) {
                        connection.execute("begin")
                        try {
                            changes.forEach { (key, value) ->
                                connection.updateCell(tableName, key.rowId, key.columnName, value)
                            }
                            connection.execute("commit")
                        } catch (error: Throwable) {
                            connection.execute("rollback")
                            throw error
                        }
                    }
                    dirtyCells.clear()
                    tablePage = null
                    schemaVersion++
                    "Saved ${changes.size} changes"
                }
                SqliteEditorAction.REVERT -> {
                    dirtyCells.clear()
                    null
                }
                SqliteEditorAction.REFRESH -> {
                    tablePage = null
                    schemaVersion++
                    null
                }
                SqliteEditorAction.SQL_CONSOLE, SqliteEditorAction.NEW_TABLE -> {
                    showSqlDialog = true
                    null
                }
            }
        } catch (error: Throwable) {
            error.message ?: "Could not update database"
        }
        onEditorActionHandled(request.id)
    }

    val editorScope = rememberCoroutineScope()
    val refreshTable: () -> Unit = {
        tablePage = null
        schemaVersion++
    }

    StructuredPreviewColumn(
        path = path,
        title = fileName,
        entries = entries,
        selectedEntryId = selectedEntryId,
        showContentWithoutSelection = openError != null || (schema != null && entries.isEmpty()),
        isExpanded = isExpanded,
        isTargetSelected = isTargetSelected,
        dimensions = dimensions,
        shape = shape,
        treeIndex = treeIndex,
        onTreeDragChanged = onTreeDragChanged,
        onHeaderClick = onHeaderClick,
        onHeaderRightClick = onHeaderRightClick,
        onExpandClick = onExpandClick,
        onCloseRequest = onCloseRequest,
        onDeleteRequest = { if (!isFilterInputFocused) onDeleteRequest() },
        shouldRequestKeyboardFocus = shouldRequestKeyboardFocus,
        onKeyboardFocusRequestConsumed = onKeyboardFocusRequestConsumed,
        keyboardShortcutsEnabled = keyboardShortcutsEnabled,
        isTextInputFocused = isFilterInputFocused,
        onEntryClick = { entry ->
            if (!entry.isGroup) {
                selectedEntryId = entry.id
                pageOffset = 0
                filterText = ""
                relationTarget = null
                tablePage = null
                selectedRowIds = emptySet()
                dirtyCells.clear()
            }
        },
        onBackToEntries = { selectedEntryId = null },
        content = {
            when {
                openError != null -> CenterMessage(
                    title = "Unable to preview SQLite",
                    detail = openError
                )
                selectedObject == null && schema != null && entries.isEmpty() -> CenterMessage(title = "No tables found")
                selectedObject == null -> CenterMessage { CircularProgressIndicator() }
                summaryState.loading && summary == null -> CenterMessage { CircularProgressIndicator() }
                summaryState.error != null -> CenterMessage(
                    title = "Unable to read schema",
                    detail = summaryState.error
                )
                summary != null -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RelationBar(summary) { target -> relationTarget = target }
                    // keep input height close to normal file rows
                    val inputHeight = dimensions.headerButtonSize + dimensions.rowVerticalPadding * 2
                    OutlinedTextField(
                        value = filterText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(inputHeight)
                            .onFocusChanged { isFilterInputFocused = it.isFocused },
                        onValueChange = {
                            filterText = it
                            pageOffset = 0
                            relationTarget = null
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.contentTextSize),
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                modifier = Modifier.size(dimensions.iconSize)
                            )
                        },
                        trailingIcon = {
                            if (filterText.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        filterText = ""
                                        pageOffset = 0
                                        relationTarget = null
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Clear filter",
                                        modifier = Modifier.size(dimensions.iconSize)
                                    )
                                }
                            }
                        },
                        placeholder = { Text("contains text, e.g. ada") },
                    )
                    Text(
                        text = "plain text, case insensitive, any column",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TableData(
                        database = database,
                        dimensions = dimensions,
                        hintCache = relationHints,
                        summary = summary,
                        page = tablePage,
                        pageState = pageState,
                        selectedRowIds = selectedRowIds,
                        dirtyCells = dirtyCells,
                        onLoadMore = { pageOffset += sqlitePageSize },
                        onSelectRow = { rowId -> selectedRowIds = setOf(rowId) },
                        onCellChanged = { key, value -> dirtyCells[key] = value },
                        onOpenRelation = { target ->
                            selectedEntryId = "object:${target.tableName}"
                            relationTarget = target
                        }
                    )
                    editorError?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    )

    if (showInsertDialog && summary != null) {
        InsertRowDialog(
            summary = summary,
            values = insertValues,
            onValueChange = { column, value -> insertValues[column] = value },
            onDismiss = { showInsertDialog = false },
            onConfirm = {
                val connection = database
                val tableName = selectedTableName
                if (connection != null && tableName != null) {
                    editorScope.launch {
                        editorError = try {
                            val values = summary.columns.mapNotNull { column ->
                                val text = insertValues[column.name]?.trim().orEmpty()
                                if (text.isEmpty()) null else column.name to SqliteValue(text)
                            }
                            withContext(Dispatchers.Default) { connection.insertRow(tableName, values) }
                            showInsertDialog = false
                            refreshTable()
                            null
                        } catch (error: Throwable) {
                            error.message ?: "Could not insert row"
                        }
                    }
                }
            }
        )
    }

    if (showDeleteDialog && summary != null && selectedRowIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete rows") },
            text = { Text("Delete ${selectedRowIds.size} rows from ${summary.objectInfo.name}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val connection = database
                        val tableName = selectedTableName
                        if (connection != null && tableName != null) {
                            editorScope.launch {
                                editorError = try {
                                    val rowIds = selectedRowIds.toList()
                                    withContext(Dispatchers.Default) { connection.deleteRows(tableName, rowIds) }
                                    selectedRowIds = emptySet()
                                    dirtyCells.clear()
                                    showDeleteDialog = false
                                    tablePage = null
                                    schemaVersion++
                                    "Deleted ${rowIds.size} rows"
                                } catch (error: Throwable) {
                                    error.message ?: "Could not delete rows"
                                }
                            }
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSqlDialog) {
        SqlConsoleDialog(
            value = sqlText,
            output = sqlOutput,
            onValueChange = { sqlText = it },
            onDismiss = { showSqlDialog = false },
            onRun = {
                val connection = database
                val statement = sqlText.trim()
                if (connection != null && statement.isNotBlank()) {
                    editorScope.launch {
                        editorError = try {
                            val keyword = statement.split(Regex("\\s+")).firstOrNull()?.uppercase().orEmpty()
                            val output = withContext(Dispatchers.Default) {
                                if (keyword in setOf("SELECT", "PRAGMA", "WITH", "EXPLAIN")) {
                                    connection.query(statement).asConsoleText()
                                } else {
                                    val changes = connection.execute(statement)
                                    refreshTable()
                                    "$changes rows changed"
                                }
                            }
                            sqlOutput = output
                            null
                        } catch (error: Throwable) {
                            error.message ?: "Could not run SQL"
                        }
                    }
                }
            }
        )
    }
}

private fun SqliteQueryResult.asConsoleText(): String {
    if (rows.isEmpty()) return columnNames.joinToString(" | ")
    val columnText = columnNames.joinToString(" | ")
    val rowText = rows.take(20).joinToString("\n") { row ->
        row.joinToString(" | ") { value -> value.display }
    }
    val more = if (rows.size > 20) "\nshowing first 20 of ${rows.size} rows" else ""
    return "$columnText\n$rowText$more"
}

private fun sqlitePreviewEntries(objects: List<SqliteObject>): List<PreviewEntry> {
    val tables = objects.filter { it.type == SqliteObjectType.TABLE }
        .map { PreviewEntry(id = "object:${it.name}", title = it.name, subtitle = "table") }
    val views = objects.filter { it.type == SqliteObjectType.VIEW }
        .map { PreviewEntry(id = "object:${it.name}", title = it.name, subtitle = "view") }
    return buildList {
        if (tables.isNotEmpty()) add(PreviewEntry(id = "group:tables", title = "Tables", isGroup = true, children = tables))
        if (views.isNotEmpty()) add(PreviewEntry(id = "group:views", title = "Views", isGroup = true, children = views))
    }
}

@Composable
private fun RelationBar(
    summary: SqliteTableSummary,
    onOpenRelation: (SqliteRelationTarget) -> Unit
) {
    val relations = summary.foreignKeys.distinctBy { it.fromColumn to it.targetTable }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = summary.objectInfo.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${summary.rowCount} rows",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Bottom)
                )
            }
            if (summary.foreignKeys.isNotEmpty()) {
                Text(
                    text = "Foreign keys",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            relations.forEach { relation ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${relation.fromColumn} → ${relation.targetTable}.${relation.targetColumn}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open target table",
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
