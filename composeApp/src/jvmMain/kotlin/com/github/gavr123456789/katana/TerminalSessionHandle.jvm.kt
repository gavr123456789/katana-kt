package com.github.gavr123456789.katana

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.befrvnk.composetty.LocalPtyTerminalSessionFactory
import dev.befrvnk.composetty.TerminalRgb
import dev.befrvnk.composetty.TerminalSession
import dev.befrvnk.composetty.TerminalTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

internal actual fun createTerminalSessionHandle(
    path: String,
    outputHistory: List<String>,
    onOutputChanged: (String, List<String>) -> Unit
): TerminalSessionHandle = DesktopTerminalSessionHandle(path, outputHistory, onOutputChanged)

internal class DesktopTerminalSessionHandle(
    path: String,
    initialOutput: List<String>,
    private val onOutputChanged: (String, List<String>) -> Unit
) : TerminalSessionHandle(path, initialOutput) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)

    override var output by mutableStateOf(initialOutput)
    override var isReady by mutableStateOf(false)
    override var error by mutableStateOf<String?>(null)
    override var isClosed by mutableStateOf(false)

    internal var renderingSession by mutableStateOf<CapturingTerminalSession?>(null)
        private set

    init {
        scope.launch {
            val theme = TerminalTheme(
                foreground = TerminalRgb(230, 230, 230),
                background = TerminalRgb(25, 25, 25),
                cursor = TerminalRgb(230, 230, 230)
            )
            val delegate = runCatching {
                LocalPtyTerminalSessionFactory().create(path, theme)
            }.getOrNull()
            if (delegate == null) {
                error = "Could not start terminal"
                isReady = true
                return@launch
            }

            val session = CapturingTerminalSession(delegate, initialOutput)
            session.restoreOutput(initialOutput)
            renderingSession = session
            isReady = true
            scope.launch {
                session.output.collectLatest { output ->
                    delay(250)
                    this@DesktopTerminalSessionHandle.output = output
                    onOutputChanged(path, output)
                }
            }
        }
    }

    override fun clear() {
        val session = renderingSession ?: return
        session.clear()
        output = emptyList()
        onOutputChanged(path, emptyList())
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        isClosed = true
        scope.cancel()
        val session = renderingSession
        renderingSession = null
        CoroutineScope(Dispatchers.IO).launch { session?.close() }
    }
}

internal class CapturingTerminalSession(
    private val delegate: TerminalSession,
    initialOutput: List<String>
) : TerminalSession by delegate {
    private val buffer = StringBuilder(initialOutput.joinToString("\n")).apply {
        if (isNotEmpty()) append('\n')
    }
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

private const val MaxTerminalHistoryCharacters = 200_000
private const val MaxTerminalHistoryLines = 2_000
private const val ClearTerminalSequence = "\u001b[2J\u001b[H"
