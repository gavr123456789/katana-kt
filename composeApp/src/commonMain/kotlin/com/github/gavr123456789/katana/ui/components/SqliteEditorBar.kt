package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ui.UiDimensions

data class SqliteEditorUiState(
    val path: String,
    val tableName: String?,
    val canEdit: Boolean,
    val selectedRowCount: Int,
    val pendingChangeCount: Int
)

enum class SqliteEditorAction {
    ADD_ROW,
    DELETE_ROWS,
    COMMIT,
    REVERT,
    REFRESH,
    SQL_CONSOLE,
    NEW_TABLE
}

data class SqliteEditorRequest(
    val action: SqliteEditorAction,
    val id: Long
)

@Composable
fun SqliteDatabaseBar(
    state: SqliteEditorUiState?,
    dimensions: UiDimensions,
    onAction: (SqliteEditorAction) -> Unit
) {
    if (state == null) return

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensions.headerButtonSize + dimensions.rowVerticalPadding * 2)
                .padding(horizontal = dimensions.rowHorizontalPadding / 2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.TableChart,
                contentDescription = null,
                modifier = Modifier
                    .padding(start = dimensions.rowHorizontalPadding / 2)
                    .size(dimensions.headerIconSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = buildString {
                    append(state.tableName ?: "No table selected")
                    if (state.pendingChangeCount > 0) append(" • ${state.pendingChangeCount} changes")
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = dimensions.rowHorizontalPadding),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.headerTextSize),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            SqliteEditorButton(Icons.Filled.Add, "Add row", state.canEdit, dimensions) {
                onAction(SqliteEditorAction.ADD_ROW)
            }
            SqliteEditorButton(
                Icons.Filled.Delete,
                "Delete selected rows",
                state.canEdit && state.selectedRowCount > 0,
                dimensions
            ) {
                onAction(SqliteEditorAction.DELETE_ROWS)
            }
            SqliteEditorButton(
                Icons.Filled.Save,
                "Save changes",
                state.canEdit && state.pendingChangeCount > 0,
                dimensions
            ) {
                onAction(SqliteEditorAction.COMMIT)
            }
            SqliteEditorButton(
                Icons.AutoMirrored.Filled.Undo,
                "Revert changes",
                state.canEdit && state.pendingChangeCount > 0,
                dimensions
            ) {
                onAction(SqliteEditorAction.REVERT)
            }
            SqliteEditorButton(Icons.Filled.Refresh, "Refresh database", true, dimensions) {
                onAction(SqliteEditorAction.REFRESH)
            }
            SqliteEditorButton(Icons.Filled.Code, "Run SQL", true, dimensions) {
                onAction(SqliteEditorAction.SQL_CONSOLE)
            }
            SqliteEditorButton(Icons.Filled.AddBox, "Create table", true, dimensions) {
                onAction(SqliteEditorAction.NEW_TABLE)
            }
        }
    }
}

@Composable
private fun SqliteEditorButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    dimensions: UiDimensions,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(dimensions.headerButtonSize)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(dimensions.headerIconSize),
            tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        )
    }
}
