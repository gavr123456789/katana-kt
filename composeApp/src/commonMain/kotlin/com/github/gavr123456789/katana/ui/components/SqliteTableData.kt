package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.sqlite.*
import com.github.gavr123456789.katana.sqlite.SqliteForeignKey
import com.github.gavr123456789.katana.sqlite.SqliteTablePage
import com.github.gavr123456789.katana.sqlite.SqliteTableSummary
import com.github.gavr123456789.katana.sqlite.SqliteValue
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal val sqliteCellWidth = 168.dp

internal data class SqliteRelationTarget(
    val tableName: String,
    val columnName: String,
    val value: String
)

internal data class SqliteCellKey(
    val rowId: Long,
    val columnName: String
)

internal data class SqliteLoadState(
    val loading: Boolean = false,
    val error: String? = null
)

@Composable
internal fun TableData(
    database: SqliteConnection?,
    dimensions: UiDimensions,
    hintCache: MutableMap<String, String>,
    summary: SqliteTableSummary,
    page: SqliteTablePage?,
    pageState: SqliteLoadState,
    selectedRowIds: Set<Long>,
    dirtyCells: Map<SqliteCellKey, SqliteValue>,
    onLoadMore: () -> Unit,
    onSelectRow: (Long) -> Unit,
    onCellChanged: (SqliteCellKey, SqliteValue) -> Unit,
    onOpenRelation: (SqliteRelationTarget) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (pageState.loading && page == null) {
            CenterMessage { CircularProgressIndicator() }
            return@Column
        }
        if (pageState.error != null) {
            CenterMessage(title = "Unable to read rows", detail = pageState.error)
            return@Column
        }
        val data = page ?: return@Column
        val horizontalScroll = rememberScrollState()
        val verticalScroll = rememberScrollState()
        var editingCell by remember(data) { mutableStateOf<SqliteCellKey?>(null) }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .horizontalScroll(horizontalScroll)
                .verticalScroll(verticalScroll)
        ) {
            Row {
                data.columns.forEach { columnName ->
                    val relation = foreignKeyForColumn(summary.foreignKeys, columnName)
                    Text(
                        text = if (relation == null) columnName else "$columnName ↗",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .width(sqliteCellWidth)
                            .padding(6.dp)
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            data.rows.forEachIndexed { rowIndex, row ->
                val rowId = data.rowIds.getOrNull(rowIndex)
                val isRowSelected = rowId != null && rowId in selectedRowIds
                Surface(
                    color = if (isRowSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    Row {
                        row.forEachIndexed { index, value ->
                            val columnName = data.columns.getOrNull(index)
                            val relation = columnName?.let { foreignKeyForColumn(summary.foreignKeys, it) }
                            val key = if (rowId == null || columnName == null) null
                            else SqliteCellKey(rowId, columnName)
                            val edited = key?.let(dirtyCells::get)
                            val displayValue = edited ?: value
                            val isEditing = key != null && editingCell == key
                            Box(modifier = Modifier.width(sqliteCellWidth)) {
                                if (isEditing && key != null) {
                                    CellEditor(
                                        dimensions = dimensions,
                                        initialValue = displayValue.raw.orEmpty(),
                                        onValueChange = { text ->
                                            onCellChanged(
                                                key,
                                                SqliteValue(
                                                    display = text.ifBlank { "null" },
                                                    raw = text,
                                                    isNull = text.isBlank()
                                                )
                                            )
                                        },
                                        onDone = { editingCell = null }
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (rowId != null) onSelectRow(rowId)
                                                key?.let { editingCell = it }
                                            }
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = displayValue.display,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = when {
                                                displayValue.isNull -> MaterialTheme.colorScheme.onSurfaceVariant
                                                relation != null -> MaterialTheme.colorScheme.primary
                                                edited != null -> MaterialTheme.colorScheme.tertiary
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (relation != null && !displayValue.isNull) {
                                            RelationHint(
                                                database = database,
                                                relation = relation,
                                                value = displayValue,
                                                cache = hintCache,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                if (relation != null) {
                                    Row(modifier = Modifier.align(Alignment.CenterEnd)) {
                                        RelationPickerIcon(
                                            database = database,
                                            dimensions = dimensions,
                                            relation = relation,
                                            currentValue = displayValue,
                                            onPick = { picked ->
                                                key?.let { cellKey ->
                                                    onCellChanged(cellKey, picked)
                                                }
                                            }
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Open relation",
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    if (rowId != null) onSelectRow(rowId)
                                                    if (!displayValue.isNull) {
                                                        onOpenRelation(
                                                            SqliteRelationTarget(
                                                                tableName = relation.targetTable,
                                                                columnName = relation.targetColumn,
                                                                value = displayValue.raw ?: displayValue.display
                                                            )
                                                        )
                                                    }
                                                },
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        repeat((data.columns.size - row.size).coerceAtLeast(0)) {
                            Spacer(Modifier.width(sqliteCellWidth))
                        }
                    }
                }
            }
            if (data.hasMore) {
                Text(
                    text = "Load more rows",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onLoadMore)
                        .padding(vertical = 10.dp)
                )
            } else if (data.rows.isNotEmpty()) {
                Text(
                    text = "All rows loaded",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
internal fun RelationPickerIcon(
    database: SqliteConnection?,
    dimensions: UiDimensions,
    relation: SqliteForeignKey,
    currentValue: SqliteValue,
    onPick: (SqliteValue) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Icon(
        imageVector = Icons.Filled.ArrowDropDown,
        contentDescription = "Pick relation",
        modifier = Modifier
            .size(14.dp)
            .clickable { expanded = true },
        tint = MaterialTheme.colorScheme.primary
    )
    if (expanded) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            RelationPickerMenu(
                database = database,
                dimensions = dimensions,
                relation = relation,
                currentValue = currentValue,
                onPick = { picked ->
                    expanded = false
                    onPick(picked)
                }
            )
        }
    }
}

@Composable
internal fun RelationPickerMenu(
    database: SqliteConnection?,
    dimensions: UiDimensions,
    relation: SqliteForeignKey,
    currentValue: SqliteValue,
    onPick: (SqliteValue) -> Unit
) {
    var searchText by remember { mutableStateOf("") }
    var options by remember(relation) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loading by remember(relation) { mutableStateOf(false) }

    LaunchedEffect(database, relation, searchText) {
        if (database == null) return@LaunchedEffect
        loading = true
        options = try {
            withContext(Dispatchers.Default) {
                val page = database.tablePage(
                    tableName = relation.targetTable,
                    offset = 0,
                    limit = 20,
                    filter = searchText.takeIf { it.isNotBlank() }
                )
                val keyIndex = page.columns.indexOfFirst { it.equals(relation.targetColumn, ignoreCase = true) }
                page.rows.mapIndexedNotNull { index, row ->
                    val key = if (relation.targetColumn.equals("rowid", ignoreCase = true)) {
                        page.rowIds.getOrNull(index)?.toString()
                    } else {
                        row.getOrNull(keyIndex)?.raw
                    }
                    if (key == null) return@mapIndexedNotNull null
                    val hint = firstNonIdDisplay(page.columns, row)
                    val label = buildString {
                        append(row.getOrNull(keyIndex)?.display ?: key)
                        hint?.let { append("  ") ; append(it) }
                    }
                    key to label
                }
            }
        } catch (error: Throwable) {
            emptyList()
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .width(260.dp)
            .heightIn(max = 320.dp)
    ) {
        // use the same compact height as file rows
        val inputHeight = dimensions.headerButtonSize + dimensions.rowVerticalPadding * 2
        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            singleLine = true,
            placeholder = { Text("search in ${relation.targetTable}") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.contentTextSize),
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
                .height(inputHeight)
        )
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            if (loading && options.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                }
            } else if (options.isEmpty()) {
                Text(
                    text = "no rows found",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            } else {
                options.forEach { (key, label) ->
                    DropdownMenuItem(
                        modifier = Modifier.height(inputHeight),
                        contentPadding = PaddingValues(
                            horizontal = dimensions.rowHorizontalPadding / 2
                        ),
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.contentTextSize),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (key == currentValue.raw) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        },
                        onClick = {
                            onPick(
                                SqliteValue(
                                    display = key,
                                    raw = key,
                                    isNull = false
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}

internal fun firstNonIdDisplay(
    columns: List<String>,
    row: List<SqliteValue>
): String? {
    return columns.asSequence().zip(row.asSequence()).firstOrNull { (name, value) ->
        val lowerName = name.lowercase()
        lowerName != "id" && !lowerName.endsWith("_id") && !value.isNull
    }?.second?.display?.takeIf { it.isNotBlank() }
}

@Composable
internal fun RelationHint(
    database: SqliteConnection?,
    relation: SqliteForeignKey,
    value: SqliteValue,
    cache: MutableMap<String, String>,
    modifier: Modifier = Modifier
) {
    val cacheKey = relation.targetTable + "|" + relation.targetColumn + "|" + (value.raw ?: value.display)
    val hint = cache[cacheKey]
    LaunchedEffect(database, cacheKey) {
        if (database != null && cache[cacheKey] == null) {
            val loaded = withContext(Dispatchers.Default) {
                database.relatedRowHint(relation.targetTable, relation.targetColumn, value.raw ?: value.display)
            }
            if (loaded != null) cache[cacheKey] = loaded
        }
    }
    if (hint != null) {
        Text(
            text = "  " + hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    }
}

@Composable
internal fun CellEditor(
    dimensions: UiDimensions,
    initialValue: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit
) {
    // start with the cursor at the end of the loaded text
    var value by remember(initialValue) {
        mutableStateOf(TextFieldValue(initialValue, TextRange(initialValue.length)))
    }
    val editorFocusRequester = remember { FocusRequester() }
    var hasHadFocus by remember(initialValue) { mutableStateOf(false) }

    LaunchedEffect(initialValue) {
        editorFocusRequester.requestFocus()
    }

    // keep cell editor compact like row text
    val inputHeight = dimensions.headerButtonSize + dimensions.rowVerticalPadding * 2
    OutlinedTextField(
        value = value,
        onValueChange = { next ->
            value = next
            onValueChange(next.text)
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(inputHeight)
            .focusRequester(editorFocusRequester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hasHadFocus = true
                } else if (hasHadFocus) {
                    onDone()
                }
            },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.contentTextSize),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() })
    )
}

