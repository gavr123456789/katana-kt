package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.expandedPreviewIdentityForColumn
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.navigationColumnIndex
import com.github.gavr123456789.katana.models.reorderNavigationTree
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.PreviewFavoritesCollapseState
import com.github.gavr123456789.katana.models.collapseFavoritesForPreviewExpansion
import com.github.gavr123456789.katana.models.expandedPreviewColumnIndex
import com.github.gavr123456789.katana.models.expandedPreviewWidthDp
import com.github.gavr123456789.katana.models.restoreFavoritesAfterPreviewCollapse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PreviewExpansionTest {
    @Test
    fun expandedPreviewUsesGodotWidthRuleForWideAndNarrowViewports() {
        assertEquals(468f, expandedPreviewWidthDp(500f))
        assertEquals(320f, expandedPreviewWidthDp(352f))
        assertEquals(320f, expandedPreviewWidthDp(280f))
    }

    @Test
    fun previewExpansionCollapsesOnlyAnExpandedFavoritesPanelAndRestoresIt() {
        val collapsed = collapseFavoritesForPreviewExpansion(
            favoritesCollapsed = false,
            collapsedByPreviewExpansion = false
        )
        assertEquals(PreviewFavoritesCollapseState(true, true), collapsed)
        assertEquals(
            PreviewFavoritesCollapseState(false, false),
            restoreFavoritesAfterPreviewCollapse(
                favoritesCollapsed = collapsed.favoritesCollapsed,
                collapsedByPreviewExpansion = collapsed.collapsedByPreviewExpansion
            )
        )
    }

    @Test
    fun previewExpansionDoesNotClaimAnAlreadyCollapsedFavoritesPanel() {
        val alreadyCollapsed = collapseFavoritesForPreviewExpansion(
            favoritesCollapsed = true,
            collapsedByPreviewExpansion = false
        )
        assertEquals(PreviewFavoritesCollapseState(true, false), alreadyCollapsed)
        assertEquals(
            PreviewFavoritesCollapseState(true, false),
            restoreFavoritesAfterPreviewCollapse(
                favoritesCollapsed = alreadyCollapsed.favoritesCollapsed,
                collapsedByPreviewExpansion = alreadyCollapsed.collapsedByPreviewExpansion
            )
        )
    }

    @Test
    fun previewCollapseKeepsFavoritesVisibleWhenUserReopenedThemManually() {
        val automaticallyCollapsed = collapseFavoritesForPreviewExpansion(
            favoritesCollapsed = false,
            collapsedByPreviewExpansion = false
        )

        assertEquals(
            PreviewFavoritesCollapseState(false, false),
            restoreFavoritesAfterPreviewCollapse(
                favoritesCollapsed = false,
                collapsedByPreviewExpansion = automaticallyCollapsed.collapsedByPreviewExpansion
            )
        )
    }

    @Test
    fun expandedPreviewRestoreMatchesOnlyImageAudioOrTextPreviewColumns() {
        val columns = listOf(
            ColumnType.Directory(ColumnData("/home", emptyList())),
            ColumnType.ImagePreview("/home/cover.png", "cover.png"),
            ColumnType.AudioPreview("/home/song.wav", "song.wav"),
            ColumnType.TextEditor("/home/readme.md", "readme.md"),
            ColumnType.Terminal("/home")
        )

        assertEquals(1, expandedPreviewColumnIndex(columns, "/home/cover.png"))
        assertEquals(2, expandedPreviewColumnIndex(columns, "/home/song.wav"))
        assertEquals(3, expandedPreviewColumnIndex(columns, "/home/readme.md"))
        assertNull(expandedPreviewColumnIndex(columns, "/home"))
        assertNull(expandedPreviewColumnIndex(columns, "/home/terminal"))
        assertNull(expandedPreviewColumnIndex(columns, null))
    }

    @Test
    fun expandedPreviewRuntimeIdentitySurvivesTreeReorderingAndDuplicatePaths() {
        val state = FinderState(
            columns = listOf(
                ColumnType.Directory(ColumnData("/first", emptyList())),
                ColumnType.ImagePreview("/shared/cover.png", "cover.png"),
                ColumnType.Directory(ColumnData("/second", emptyList()), isPinned = true),
                ColumnType.ImagePreview("/shared/cover.png", "cover.png")
            ),
            selectedIndices = listOf(-1, -1, -1, -1),
            treeIds = listOf(17, null, 29, null)
        )

        val identity = assertNotNull(expandedPreviewIdentityForColumn(state, 3))
        assertEquals(NavigationColumnIdentity(29, "img_/shared/cover.png"), identity)
        assertEquals(3, expandedPreviewColumnIndex(state, identity))

        val focusedRootIdentity = assertNotNull(navigationColumnIdentityForColumn(state, 2))
        assertEquals(2, navigationColumnIndex(state, focusedRootIdentity))

        val reordered = reorderNavigationTree(state, sourceTreeIndex = 1, targetTreeIndex = 0)?.state
        assertEquals(1, expandedPreviewColumnIndex(reordered!!, identity))
        assertEquals(0, navigationColumnIndex(reordered, focusedRootIdentity))
        assertNull(expandedPreviewColumnIndex(reordered, identity.copy(treeId = 999)))
    }

    @Test
    fun expandedPreviewRestoreUsesTreeIdWhenPathsRepeatAcrossTrees() {
        val state = FinderState(
            columns = listOf(
                ColumnType.Directory(ColumnData("/first", emptyList())),
                ColumnType.ImagePreview("/shared/cover.png", "cover.png"),
                ColumnType.Directory(ColumnData("/second", emptyList()), isPinned = true),
                ColumnType.ImagePreview("/shared/cover.png", "cover.png")
            ),
            selectedIndices = listOf(-1, -1, -1, -1),
            treeIds = listOf(17, null, 29, null)
        )

        assertEquals(3, expandedPreviewColumnIndex(state, "/shared/cover.png", 29))
        assertEquals(1, expandedPreviewColumnIndex(state, "/shared/cover.png", 17))
        assertEquals(1, expandedPreviewColumnIndex(state, "/shared/cover.png", 999))
    }
}
