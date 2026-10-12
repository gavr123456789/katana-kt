package com.github.gavr123456789.katana.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ConflictPolicy
import com.github.gavr123456789.katana.TrashListing
import com.github.gavr123456789.katana.TrashedItem

@Composable
fun FileCreationDialog(
    folder: Boolean,
    name: String,
    selectedItemsToMove: Int = 0,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onCreate: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (folder && selectedItemsToMove > 0) "Create folder from selection"
                else if (folder) "Create folder"
                else "Create file"
            )
        },
        text = {
            Column {
                if (folder && selectedItemsToMove > 0) {
                    Text("$selectedItemsToMove selected item(s) will be moved into this folder")
                }
                TextField(
                    value = name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    singleLine = true,
                    label = { Text("Name") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onCreate() })
                )
            }
        },
        confirmButton = {
            Button(onClick = onCreate) {
                Text(if (folder && selectedItemsToMove > 0) "Create and move" else "Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun TrashDialog(
    listing: TrashListing,
    onRestore: (TrashedItem) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trash") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                listing.error?.let { Text(it, modifier = Modifier.padding(bottom = 8.dp)) }
                if (listing.error == null && listing.items.isEmpty()) {
                    Text("Trash is empty")
                } else {
                    LazyColumn {
                        items(listing.items, key = { it.trashedPath }) { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(item.originalPath.substringAfterLast('/').substringAfterLast('\\'))
                                    Text(item.originalPath, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { onRestore(item) }) { Text("Restore") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun ConflictResolutionDialog(
    operation: String,
    conflicts: List<String>,
    onResolve: (ConflictPolicy) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Resolve name conflicts") },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp)) {
                Text("$operation found ${conflicts.size} existing destination(s). Choose how to proceed.")
                LazyColumn(modifier = Modifier.padding(top = 8.dp)) {
                    items(conflicts) { conflict -> Text(conflict, modifier = Modifier.padding(vertical = 3.dp)) }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { onResolve(ConflictPolicy.REPLACE) }) { Text("Replace") }
                OutlinedButton(onClick = { onResolve(ConflictPolicy.SKIP) }) { Text("Skip") }
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}
