package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.utils.executeCommand
import com.github.gavr123456789.katana.utils.getFileName
import kotlinx.coroutines.launch
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
fun TerminalColumn(
    path: String,
    history: List<String>,
    commandHistory: List<String>,
    onStateChange: (List<String>, List<String>) -> Unit,
    onClose: () -> Unit,
    dimensions: UiDimensions,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    
    // Command input state
    var inputCommand by remember { mutableStateOf(TextFieldValue("")) }
    var historyIndex by remember { mutableStateOf(-1) }
    
    // Scroll to bottom when history changes
    LaunchedEffect(history.size) {
        if (history.isNotEmpty()) {
            listState.animateScrollToItem(history.size - 1)
        }
    }

    fun runCommand() {
    }

    var isRunning by remember { mutableStateOf(false) }

    fun runCommandSafe() {
        if (inputCommand.text.isBlank() || isRunning) return
        
        val cmd = inputCommand.text
        inputCommand = TextFieldValue("")
        historyIndex = -1
        isRunning = true
        
        val cmdLine = "> $cmd"
        val intermediateHistory = history + cmdLine
        val newCommandHistory = commandHistory + cmd
        onStateChange(intermediateHistory, newCommandHistory)
        
        scope.launch {
            val result = executeCommand(cmd, path)
            // Now we can append. We know we are the only one writing because isRunning=true
            // But wait, what if `onHistoryChange` triggers recomposition, `history` updates...
            // The `history` variable in this scope is still the old one?
            // No, `runCommandSafe` captures `history` of the current composition.
            // After `onHistoryChange`, recomposition happens. `TerminalColumn` is called again with NEW `history`.
            // But this coroutine is still running with OLD `history` variable captured from the closure?
            // YES.
            
            // So `history + cmdLine` is correct for the first update.
            // But for the result update, we need the *updated* history (which includes cmdLine).
            
            // val intermediateHistory = history + cmdLine // Already calculated above
            val resultLines = result.split("\n")
            val finalHistory = intermediateHistory + resultLines
            
            onStateChange(finalHistory, newCommandHistory)
            isRunning = false
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dimensions.rowHorizontalPadding, vertical = dimensions.rowVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Terminal: " + getFileName(path),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                    )

                    WithTooltip("Close terminal") {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Terminal",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                }
            }
            
            HorizontalDivider()

            // Terminal Output
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp)
                    .background(Color.Black) // Terminal background
                    .padding(8.dp)
            ) {
                items(history) { line ->
                    Text(
                        text = line,
                        color = Color.Green, // Terminal text color
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            
            // Command Input
            TextField(
                value = inputCommand,
                onValueChange = { inputCommand = it },
                enabled = !isRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when (event.key) {
                                Key.Enter -> {
                                    runCommandSafe()
                                    true
                                }
                                Key.DirectionUp -> {
                                    if (commandHistory.isNotEmpty()) {
                                        val newIndex = if (historyIndex == -1) commandHistory.lastIndex else (historyIndex - 1).coerceAtLeast(0)
                                        historyIndex = newIndex
                                        val text = commandHistory[newIndex]
                                        inputCommand = TextFieldValue(text, TextRange(text.length))
                                    }
                                    true
                                }
                                Key.DirectionDown -> {
                                    if (historyIndex != -1) {
                                        val newIndex = historyIndex + 1
                                        if (newIndex > commandHistory.lastIndex) {
                                            historyIndex = -1
                                            inputCommand = TextFieldValue("")
                                        } else {
                                            historyIndex = newIndex
                                            val text = commandHistory[newIndex]
                                            inputCommand = TextFieldValue(text, TextRange(text.length))
                                        }
                                    }
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    },
                placeholder = { Text(if (isRunning) "Running..." else "Enter command...") },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            )
        }
    }
}
