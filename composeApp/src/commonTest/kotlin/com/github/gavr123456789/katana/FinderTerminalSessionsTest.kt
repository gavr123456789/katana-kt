package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.TerminalData
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FinderTerminalSessionsTest {
    private val directory = ColumnType.Directory(ColumnData("/project", emptyList()))

    @Test
    fun leavingTerminalMovesItToBackground() {
        val sessions = FinderTerminalSessions(::newHandle)
        val state = terminalState("/project")
        sessions.updateVisible("workspace", state)
        val identity = navigationColumnIdentityForColumn(state, 1)
        val session = sessions.visibleSession("workspace", identity)

        sessions.updateVisible("workspace", FinderState(listOf(directory), listOf(-1)))

        assertEquals(listOf(session), sessions.background)
        assertFalse(session!!.isClosed)
    }

    @Test
    fun openingSameTerminalAgainReattachesBackgroundSession() {
        val sessions = FinderTerminalSessions(::newHandle)
        val state = terminalState("/project")
        sessions.updateVisible("workspace", state)
        val identity = navigationColumnIdentityForColumn(state, 1)
        val session = sessions.visibleSession("workspace", identity)
        sessions.updateVisible("workspace", FinderState(listOf(directory), listOf(-1)))

        sessions.updateVisible("workspace", state)

        assertEquals(emptyList(), sessions.background)
        assertSame(session, sessions.visibleSession("workspace", identity))
        assertFalse(session!!.isClosed)
    }

    @Test
    fun closingVisibleTerminalDoesNotMoveItToBackground() {
        val sessions = FinderTerminalSessions(::newHandle)
        val state = terminalState("/project")
        sessions.updateVisible("workspace", state)
        val identity = navigationColumnIdentityForColumn(state, 1)
        val session = sessions.visibleSession("workspace", identity)

        sessions.discardVisible("workspace", identity!!)
        sessions.updateVisible("workspace", FinderState(listOf(directory), listOf(-1)))

        assertEquals(emptyList(), sessions.background)
        assertTrue(session!!.isClosed)
    }

    @Test
    fun anotherTerminalCanRunBesideDetachedTerminal() {
        val sessions = FinderTerminalSessions(::newHandle)
        val first = terminalState("/project")
        sessions.updateVisible("workspace", first)
        val firstSession = sessions.visibleSession(
            "workspace",
            navigationColumnIdentityForColumn(first, 1)
        )
        sessions.updateVisible("workspace", FinderState(listOf(directory), listOf(-1)))

        val second = terminalState("/other")
        sessions.updateVisible("workspace", second)
        val secondSession = sessions.visibleSession(
            "workspace",
            navigationColumnIdentityForColumn(second, 1)
        )

        assertEquals(listOf(firstSession), sessions.background)
        assertFalse(secondSession!!.isClosed)
    }

    private fun terminalState(path: String): FinderState {
        val terminal = ColumnType.Terminal(path)
        return FinderState(
            listOf(directory, terminal),
            listOf(-1, -1),
            mapOf(path to TerminalData(listOf("saved output")))
        )
    }

    private fun newHandle(path: String, outputHistory: List<String>) =
        TerminalSessionHandle(path, outputHistory)
}
