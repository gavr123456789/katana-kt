package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TerminalHistoryTest {

    @Test
    fun testTerminalHistoryPersistence() {
        val pathA = "/User/DirA"
        
        // 1. Initial State: DirA open
        val dirAData = ColumnData(pathA, emptyList())
        val colA = ColumnType.Directory(dirAData)
        var state = FinderState(
            columns = listOf(colA),
            selectedIndices = listOf(-1),
            terminalStates = emptyMap()
        )
        
        // 2. Open Terminal for DirA
        val columnIndex = 0
        val termDataInitial = state.terminalStates[pathA] ?: TerminalData(listOf("Terminal opened at $pathA"), emptyList())
        
        val termCol = ColumnType.Terminal(
            path = pathA, 
            history = termDataInitial.outputHistory,
            commandHistory = termDataInitial.commandHistory
        )
        
        state = state.copy(
            columns = state.columns.take(columnIndex + 1) + termCol,
            selectedIndices = state.selectedIndices.take(columnIndex + 1) + (-1)
        )
        
        assertEquals(2, state.columns.size)
        assertTrue(state.columns[1] is ColumnType.Terminal)
        
        // 3. Run Command (Update History)
        val newOutput = termDataInitial.outputHistory + "> ls" + "file1.txt"
        val newCmdHistory = termDataInitial.commandHistory + "ls"
        
        val newColumnsAfterCmd = state.columns.toMutableList()
        newColumnsAfterCmd[1] = (state.columns[1] as ColumnType.Terminal).copy(
            history = newOutput,
            commandHistory = newCmdHistory
        )
        
        val newTerminalStates = state.terminalStates.toMutableMap()
        newTerminalStates[pathA] = TerminalData(newOutput, newCmdHistory)
        
        state = state.copy(columns = newColumnsAfterCmd, terminalStates = newTerminalStates)
        
        assertEquals(newOutput, state.terminalStates[pathA]?.outputHistory)
        assertEquals(newCmdHistory, state.terminalStates[pathA]?.commandHistory)
        
        // 4. Return (Open Terminal in DirA again)
        val termDataRestored = state.terminalStates[pathA]!!
        
        assertEquals(newOutput, termDataRestored.outputHistory)
        assertEquals(newCmdHistory, termDataRestored.commandHistory)
    }
}
