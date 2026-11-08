package com.github.gavr123456789.katana.models

/** hidden tree state kept so a middle click can bring it back */
data class ColumnCollapseTransition(
    val state: FinderState,
    val snapshots: Map<String, NavigationTreeState>
)

/**
 * middle click keeps only the clicked column in its tree
 * second click restores the columns hidden by the last collapse
 */
fun toggleColumnCollapseTransition(
    state: FinderState,
    identity: NavigationColumnIdentity?,
    snapshots: Map<String, NavigationTreeState>
): ColumnCollapseTransition? {
    identity ?: return null
    val location = navigationTreeColumnLocation(state, identity) ?: return null
    val tree = state.navigationTrees.getOrNull(location.treeIndex) ?: return null
    val column = tree.columns.getOrNull(location.columnIndex) ?: return null
    val key = "${identity.treeId}:${columnStableKey(column)}"

    if (tree.columns.size == 1) {
        val saved = snapshots[key] ?: return null
        val restored = state.copyWithNavigationTrees(
            state.navigationTrees.mapIndexed { index, current ->
                if (index == location.treeIndex) saved else current
            }
        )
        return ColumnCollapseTransition(restored, snapshots)
    }

    val collapsedTree = tree.copy(
        columns = listOf(column),
        selectedIndices = listOf(tree.selectedIndices.getOrElse(location.columnIndex) { -1 })
    )
    val nextState = state.copyWithNavigationTrees(
        state.navigationTrees.mapIndexed { index, current ->
            if (index == location.treeIndex) collapsedTree else current
        }
    )
    return ColumnCollapseTransition(nextState, snapshots + (key to tree))
}
