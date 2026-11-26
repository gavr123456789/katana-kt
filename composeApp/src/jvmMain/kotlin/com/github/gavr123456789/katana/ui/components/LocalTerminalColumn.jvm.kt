package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.utils.getFileName
import dev.befrvnk.composetty.GhosttyTerminal
import dev.befrvnk.composetty.LocalPtyTerminalSessionFactory
import dev.befrvnk.composetty.TerminalRgb
import dev.befrvnk.composetty.TerminalCellPosition
import dev.befrvnk.composetty.TerminalKey
import dev.befrvnk.composetty.TerminalKeyAction
import dev.befrvnk.composetty.TerminalKeyEvent
import dev.befrvnk.composetty.TerminalKeyModifier
import dev.befrvnk.composetty.TerminalSession
import dev.befrvnk.composetty.TerminalSnapshot
import dev.befrvnk.composetty.TerminalTheme
import dev.befrvnk.composetty.TerminalTextStyle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@Composable
actual fun LocalTerminalColumn(
    path: String,
    outputHistory: List<String>,
    onStateChange: (List<String>) -> Unit,
    onClose: () -> Unit,
    dimensions: UiDimensions,
    shape: Shape,
    modifier: Modifier
) {
    val theme = remember {
        TerminalTheme(
            foreground = TerminalRgb(230, 230, 230),
            background = TerminalRgb(25, 25, 25),
            cursor = TerminalRgb(230, 230, 230)
        )
    }
    val textStyle = remember {
        TerminalTextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
    }
    val textMeasurer = rememberTextMeasurer()
    val cellSize = remember(textStyle, textMeasurer) {
        val layout = textMeasurer.measure(
            text = "m",
            style = TextStyle(fontFamily = textStyle.fontFamily, fontSize = textStyle.fontSize),
            softWrap = false,
            maxLines = 1
        )
        CellSize(layout.size.width.toFloat(), layout.size.height.toFloat())
    }
    val clipboardManager = LocalClipboardManager.current
    val focusRequester = remember { FocusRequester() }
    var session by remember(path) { mutableStateOf<CapturingTerminalSession?>(null) }

    val coroutineScope = rememberCoroutineScope()
    DisposableEffect(path) {
        val job = coroutineScope.launch(Dispatchers.IO) {
            val delegate = runCatching { LocalPtyTerminalSessionFactory().create(path, theme) }.getOrNull()
            delegate?.let {
                val capturingSession = CapturingTerminalSession(it, outputHistory)
                capturingSession.restoreOutput(outputHistory)
                session = capturingSession
            }
        }
        onDispose {
            val activeSession = session
            session = null
            CoroutineScope(Dispatchers.IO).launch {
                activeSession?.close()
            }
        }
    }

    val latestOnStateChange by rememberUpdatedState(onStateChange)
    LaunchedEffect(session) {
        session?.output?.collectLatest { output ->
            delay(250)
            latestOnStateChange(output)
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = dimensions.rowHorizontalPadding,
                            vertical = dimensions.rowVerticalPadding
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Terminal: ${getFileName(path)}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                    )

                    WithTooltip("Clear terminal") {
                        IconButton(
                            onClick = {
                                session?.clear()
                                onStateChange(emptyList())
                            },
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear Terminal",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }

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

            if (session == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val activeSession = session ?: return@Column
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .focusable()
                        .onPreviewKeyEvent { event -> handleTerminalKeyEvent(activeSession, event) }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press) {
                                        focusRequester.requestFocus()
                                    }
                                }
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusProperties { canFocus = false }
                    ) {
                        GhosttyTerminal(
                            session = activeSession,
                            theme = theme,
                            textStyle = textStyle,
                            modifier = Modifier
                                .fillMaxSize()
                                .dragSelectTerminalText(activeSession, cellSize, clipboardManager)
                        )
                    }
                }
            }
        }
    }
}

private data class CellSize(val width: Float, val height: Float)

private fun Modifier.dragSelectTerminalText(
    session: dev.befrvnk.composetty.TerminalSession,
    cellSize: CellSize,
    clipboardManager: ClipboardManager
): Modifier = pointerInput(session, cellSize) {
    var start: TerminalCellPosition? = null

    detectDragGestures(
        onDragStart = { position ->
            val cell = position.toTerminalCell(session, cellSize)
            start = cell
            session.select(cell, cell)
        },
        onDrag = { change, _ ->
            change.consume()
            start?.let { startCell ->
                val end = change.position.toTerminalCell(session, cellSize)
                session.select(startCell, end)
            }
        },
        onDragEnd = {
            session.selectedText()?.let { selected ->
                if (selected.isNotBlank()) clipboardManager.setText(AnnotatedString(selected))
            }
            start = null
        },
        onDragCancel = {
            start = null
        }
    )
}

private fun Offset.toTerminalCell(
    session: dev.befrvnk.composetty.TerminalSession,
    cellSize: CellSize
): TerminalCellPosition {
    val snapshot: TerminalSnapshot = session.snapshot.value
    return TerminalCellPosition(
        column = (x / cellSize.width).toInt().coerceIn(0, snapshot.columns - 1),
        row = (y / cellSize.height).toInt().coerceIn(0, snapshot.rows - 1)
    )
}


private class CapturingTerminalSession(
    private val delegate: TerminalSession,
    initialOutput: List<String>
) : TerminalSession by delegate {
    private val buffer = StringBuilder()
    private val mutableOutput = MutableStateFlow(initialOutput)
    val output: StateFlow<List<String>> = mutableOutput.asStateFlow()

    override fun receive(bytes: ByteArray) {
        delegate.receive(bytes)
        buffer.append(bytes.decodeToString())
        if (buffer.length > MaxTerminalHistoryCharacters) {
            buffer.delete(0, buffer.length - MaxTerminalHistoryCharacters)
        }
        mutableOutput.value = buffer
            .toString()
            .split("\n")
            .map { it.trimEnd('\r') }
            .takeLast(MaxTerminalHistoryLines)
    }

    fun restoreOutput(history: List<String>) {
        if (history.isEmpty()) return
        delegate.receive(history.joinToString("\n").encodeToByteArray())
    }

    fun clear() {
        delegate.receive(ClearTerminalSequence.encodeToByteArray())
        buffer.clear()
        mutableOutput.value = emptyList()
    }
}

private fun handleTerminalKeyEvent(
    session: TerminalSession,
    event: KeyEvent
): Boolean {
    val terminalEvent = event.toTerminalKeyEvent() ?: return false
    if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false

    if (event.type == KeyEventType.KeyDown) {
        val text = event.textCharacter()
        if (!event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed && text != null) {
            session.sendText(text)
        } else {
            session.sendKey(terminalEvent)
        }
    }
    return true
}

private fun KeyEvent.toTerminalKeyEvent(): TerminalKeyEvent? {
    val terminalKey = terminalKey(key) ?: return null
    val action = when (type) {
        KeyEventType.KeyDown -> TerminalKeyAction.Press
        KeyEventType.KeyUp -> TerminalKeyAction.Release
        else -> return null
    }
    val text = utf16CodePoint
        .takeIf { codepoint -> codepoint in 0x20..0x10ffff && codepoint !in 0xd800..0xdfff }
        ?.let(String.Companion::fromCodepoint)
        .orEmpty()

    return TerminalKeyEvent(
        key = terminalKey,
        action = action,
        modifiers = terminalModifiers(),
        unshiftedCodepoint = unshiftedCodepoint(key),
        text = text
    )
}

private fun String.Companion.fromCodepoint(codepoint: Int): String = String(Character.toChars(codepoint))

private fun KeyEvent.terminalModifiers(): Set<TerminalKeyModifier> = buildSet {
    if (isShiftPressed) add(TerminalKeyModifier.Shift)
    if (isCtrlPressed) add(TerminalKeyModifier.Control)
    if (isAltPressed) add(TerminalKeyModifier.Alt)
    if (isMetaPressed) add(TerminalKeyModifier.Super)
}

private fun terminalKey(key: Key): TerminalKey? = when (key) {
    Key.A -> TerminalKey.A
    Key.B -> TerminalKey.B
    Key.C -> TerminalKey.C
    Key.D -> TerminalKey.D
    Key.E -> TerminalKey.E
    Key.F -> TerminalKey.F
    Key.G -> TerminalKey.G
    Key.H -> TerminalKey.H
    Key.I -> TerminalKey.I
    Key.J -> TerminalKey.J
    Key.K -> TerminalKey.K
    Key.L -> TerminalKey.L
    Key.M -> TerminalKey.M
    Key.N -> TerminalKey.N
    Key.O -> TerminalKey.O
    Key.P -> TerminalKey.P
    Key.Q -> TerminalKey.Q
    Key.R -> TerminalKey.R
    Key.S -> TerminalKey.S
    Key.T -> TerminalKey.T
    Key.U -> TerminalKey.U
    Key.V -> TerminalKey.V
    Key.W -> TerminalKey.W
    Key.X -> TerminalKey.X
    Key.Y -> TerminalKey.Y
    Key.Z -> TerminalKey.Z
    Key.Zero -> TerminalKey.Digit0
    Key.One -> TerminalKey.Digit1
    Key.Two -> TerminalKey.Digit2
    Key.Three -> TerminalKey.Digit3
    Key.Four -> TerminalKey.Digit4
    Key.Five -> TerminalKey.Digit5
    Key.Six -> TerminalKey.Digit6
    Key.Seven -> TerminalKey.Digit7
    Key.Eight -> TerminalKey.Digit8
    Key.Nine -> TerminalKey.Digit9
    Key.Grave -> TerminalKey.Backquote
    Key.Minus -> TerminalKey.Minus
    Key.Equals -> TerminalKey.Equal
    Key.LeftBracket -> TerminalKey.BracketLeft
    Key.RightBracket -> TerminalKey.BracketRight
    Key.Backslash -> TerminalKey.Backslash
    Key.Semicolon -> TerminalKey.Semicolon
    Key.Apostrophe -> TerminalKey.Quote
    Key.Comma -> TerminalKey.Comma
    Key.Period -> TerminalKey.Period
    Key.Slash -> TerminalKey.Slash
    Key.Backspace -> TerminalKey.Backspace
    Key.Enter -> TerminalKey.Enter
    Key.Spacebar -> TerminalKey.Space
    Key.Tab -> TerminalKey.Tab
    Key.Delete -> TerminalKey.Delete
    Key.MoveEnd -> TerminalKey.End
    Key.MoveHome -> TerminalKey.Home
    Key.Insert -> TerminalKey.Insert
    Key.PageDown -> TerminalKey.PageDown
    Key.PageUp -> TerminalKey.PageUp
    Key.DirectionDown -> TerminalKey.ArrowDown
    Key.DirectionLeft -> TerminalKey.ArrowLeft
    Key.DirectionRight -> TerminalKey.ArrowRight
    Key.DirectionUp -> TerminalKey.ArrowUp
    Key.Escape -> TerminalKey.Escape
    Key.F1 -> TerminalKey.F1
    Key.F2 -> TerminalKey.F2
    Key.F3 -> TerminalKey.F3
    Key.F4 -> TerminalKey.F4
    Key.F5 -> TerminalKey.F5
    Key.F6 -> TerminalKey.F6
    Key.F7 -> TerminalKey.F7
    Key.F8 -> TerminalKey.F8
    Key.F9 -> TerminalKey.F9
    Key.F10 -> TerminalKey.F10
    Key.F11 -> TerminalKey.F11
    Key.F12 -> TerminalKey.F12
    else -> null
}

private fun unshiftedCodepoint(key: Key): Int = when (key) {
    Key.A -> 'a'.code
    Key.B -> 'b'.code
    Key.C -> 'c'.code
    Key.D -> 'd'.code
    Key.E -> 'e'.code
    Key.F -> 'f'.code
    Key.G -> 'g'.code
    Key.H -> 'h'.code
    Key.I -> 'i'.code
    Key.J -> 'j'.code
    Key.K -> 'k'.code
    Key.L -> 'l'.code
    Key.M -> 'm'.code
    Key.N -> 'n'.code
    Key.O -> 'o'.code
    Key.P -> 'p'.code
    Key.Q -> 'q'.code
    Key.R -> 'r'.code
    Key.S -> 's'.code
    Key.T -> 't'.code
    Key.U -> 'u'.code
    Key.V -> 'v'.code
    Key.W -> 'w'.code
    Key.X -> 'x'.code
    Key.Y -> 'y'.code
    Key.Z -> 'z'.code
    Key.Zero -> '0'.code
    Key.One -> '1'.code
    Key.Two -> '2'.code
    Key.Three -> '3'.code
    Key.Four -> '4'.code
    Key.Five -> '5'.code
    Key.Six -> '6'.code
    Key.Seven -> '7'.code
    Key.Eight -> '8'.code
    Key.Nine -> '9'.code
    Key.Spacebar -> ' '.code
    Key.Grave -> '`'.code
    Key.Minus -> '-'.code
    Key.Equals -> '='.code
    Key.LeftBracket -> '['.code
    Key.RightBracket -> ']'.code
    Key.Backslash -> '\\'.code
    Key.Semicolon -> ';'.code
    Key.Apostrophe -> '\''.code
    Key.Comma -> ','.code
    Key.Period -> '.'.code
    Key.Slash -> '/'.code
    else -> 0
}

private const val MaxTerminalHistoryCharacters = 200_000
private const val MaxTerminalHistoryLines = 2_000
private const val ClearTerminalSequence = "\u001b[2J\u001b[H"

private fun KeyEvent.textCharacter(): String? {
    val codepoint = utf16CodePoint
    if (codepoint < 0x20 || codepoint == 0x7f) return null
    if (codepoint in 0xd800..0xdfff) return null
    if (codepoint > 0x10ffff) return null
    return String(Character.toChars(codepoint))
}
