package com.github.gavr123456789.katana

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.columnStableKey

internal expect fun createTerminalSessionHandle(
    path: String,
    outputHistory: List<String>,
    onOutputChanged: (String, List<String>) -> Unit
): TerminalSessionHandle

internal open class TerminalSessionHandle(
    val path: String,
    initialOutput: List<String> = emptyList()
) {
    open val output: List<String> = initialOutput
    open val isReady: Boolean = false
    open val error: String? = null
    open var isClosed: Boolean = false
        protected set

    open fun clear() {}

    open fun close() {
        isClosed = true
    }
}

internal class FinderTerminalSessions(
    private val createSession: (String, List<String>) -> TerminalSessionHandle
) {
    private data class Owner(
        val workspaceId: String,
        val column: NavigationColumnIdentity
    )

    private var visible by mutableStateOf(emptyMap<Owner, TerminalSessionHandle>())
    var background by mutableStateOf(emptyList<TerminalSessionHandle>())
        private set

    fun visibleSession(
        workspaceId: String,
        column: NavigationColumnIdentity?
    ): TerminalSessionHandle? = column?.let { visible[Owner(workspaceId, it)] }

    fun discardVisible(workspaceId: String, column: NavigationColumnIdentity) {
        val owner = Owner(workspaceId, column)
        val session = visible[owner] ?: return
        visible = visible - owner
        session.close()
    }

    fun stop(session: TerminalSessionHandle) {
        visible = visible.filterValues { it !== session }
        background = background.filterNot { it === session }
        session.close()
    }

    fun closeAll() {
        visible.values.toList().forEach(TerminalSessionHandle::close)
        background.toList().forEach(TerminalSessionHandle::close)
        visible = emptyMap()
        background = emptyList()
    }

    fun updateVisible(workspaceId: String, state: FinderState) {
        val sources = buildMap {
            for (tree in state.navigationTrees) {
                for (column in tree.columns) {
                    if (column !is ColumnType.Terminal) continue
                    put(
                        Owner(workspaceId, NavigationColumnIdentity(tree.id, columnStableKey(column))),
                        column.path
                    )
                }
                for (node in tree.graph.nodes) {
                    for (column in node.tailColumns) {
                        if (column !is ColumnType.Terminal) continue
                        put(
                            Owner(workspaceId, NavigationColumnIdentity(tree.id, columnStableKey(column))),
                            column.path
                        )
                    }
                }
            }
        }

        val detached = background.filterNot { it.isClosed }.toMutableList()
        val nextVisible = mutableMapOf<Owner, TerminalSessionHandle>()
        for ((owner, path) in sources) {
            val current = visible[owner]
            if (current != null && !current.isClosed && current.path == path) {
                nextVisible[owner] = current
                continue
            }

            val reattached = detached.firstOrNull { it.path == path }
            if (reattached != null) {
                detached.remove(reattached)
                nextVisible[owner] = reattached
            } else {
                nextVisible[owner] = createSession(
                    path,
                    state.terminalStates[path]?.outputHistory.orEmpty()
                )
            }
        }

        val newlyDetached = visible.filter { (owner, session) ->
            nextVisible[owner] !== session && !session.isClosed
        }.values
        visible = nextVisible
        background = detached + newlyDetached
    }
}
