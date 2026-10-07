package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.SelectionAnchor
import com.github.gavr123456789.katana.models.applySelectionGesture
import com.github.gavr123456789.katana.models.nextKeyboardFocusIndex
import com.github.gavr123456789.katana.models.selectAllPaths
import com.github.gavr123456789.katana.models.selectPathRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SelectionCommonTest {
    private val paths = listOf("/dir/a", "/dir/b", "/dir/c", "/dir/d")

    @Test
    fun rangeSelectionIncludesBothEndpointsInEitherDirection() {
        assertEquals(setOf("/dir/b", "/dir/c", "/dir/d"), selectPathRange(emptySet(), paths, "/dir/b", "/dir/d", false))
        assertEquals(setOf("/dir/a", "/dir/b", "/dir/c"), selectPathRange(emptySet(), paths, "/dir/c", "/dir/a", false))
    }

    @Test
    fun additiveRangePreservesItemsOutsideTheRange() {
        assertEquals(setOf("/other/file", "/dir/b", "/dir/c"), selectPathRange(setOf("/other/file"), paths, "/dir/b", "/dir/c", true))
    }

    @Test
    fun invalidRangeEndpointReturnsNullForSingleItemFallback() {
        assertNull(selectPathRange(emptySet(), paths, "/missing", "/dir/c", false))
    }

    @Test
    fun modifierSelectionTogglesAndMaintainsTheCurrentColumnAnchor() {
        val first = applySelectionGesture(emptySet(), null, "/dir", "/dir/a", paths, additive = true, rangeSelect = false)
        val second = applySelectionGesture(first.selectedPaths, first.anchor, "/dir", "/dir/c", paths, additive = true, rangeSelect = false)
        assertEquals(setOf("/dir/a", "/dir/c"), second.selectedPaths)
        assertEquals(SelectionAnchor("/dir", "/dir/c"), second.anchor)
    }

    @Test
    fun rangeGestureUsesTheExistingAnchorAndFallsBackAcrossDirectories() {
        val anchor = SelectionAnchor("/dir", "/dir/a")
        val ranged = applySelectionGesture(emptySet(), anchor, "/dir", "/dir/c", paths, additive = false, rangeSelect = true)
        val fallback = applySelectionGesture(emptySet(), anchor, "/other", "/other/x", listOf("/other/x"), additive = false, rangeSelect = true)
        assertEquals(setOf("/dir/a", "/dir/b", "/dir/c"), ranged.selectedPaths)
        assertEquals(setOf("/other/x"), fallback.selectedPaths)
        assertEquals(SelectionAnchor("/other", "/other/x"), fallback.anchor)
    }

    @Test
    fun selectAllAndKeyboardMovementAreBounded() {
        assertEquals(paths.toSet(), selectAllPaths(paths))
        assertEquals(0, nextKeyboardFocusIndex(-1, paths.size, -1))
        assertEquals(0, nextKeyboardFocusIndex(0, paths.size, -1))
        assertEquals(3, nextKeyboardFocusIndex(3, paths.size, 1))
        assertNull(nextKeyboardFocusIndex(0, 0, 1))
    }
}
