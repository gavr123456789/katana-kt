# Katana Compose architecture

## Purpose

This document is a working map for agents and humans.
It describes the current layering, reusable building blocks, and rules for future work.

The project favors:
- small single-purpose composables and helpers,
- stable identities over positional indices,
- pure models without Compose dependencies,
- shared preview scaffolding instead of copy-pasted headers and buttons.

## Layering

```
composeApp/src/commonMain/kotlin/com/github/gavr123456789/katana/
  data/        persisted settings, sessions, sort/group preferences
  models/      pure navigation, selection, grouping, preview-tree, and shortcut models
  sqlite/      typed SQLite connection, schema, and table models
  utils/       file classification, dates, markdown, platform launch helpers
  ui/
    components/ reusable composables and preview implementations
    dialogs/    focused user dialogs
  ColumnFinder.kt      workspace shell and orchestration
  ColumnWidths.kt      shared column width limits and saved width keys
  SessionRestore.kt    turn persisted sessions into FinderState
  FileSystemProvider.kt platform-backed filesystem facade
  FileOperations.kt    safe copy/move/rename/trash/restore operations
  FileOperationNavigationRefresh.kt refresh and remap open columns after file operations
```

### Core rules

- `models/` and `data/` must stay Compose-free when possible.
- `ColumnFinder` should orchestrate state, not own large UI blocks.
- Filesystem access goes through `FileSystemProvider`; direct path access outside it should be exceptional.
- Persistent state changes should be serializable and safe to merge.
- Preview columns should reuse common header, buttons, scroll, and focus helpers.

## Workspace model

`ColumnFinder` owns a `FinderState`.
The state contains one or more navigation trees.
Each tree has its own columns and selected indices.
Positional columns are used only as a flattened UI adapter.

Important model pieces:
- `NavigationTreeState`, `NavigationColumnIdentity`, and `FinderState`
- `SelectionAnchor`, `FileKeyboardShortcut`, and `PreviewColumnKeyboardCommand`
- `DirectoryGrouping` for grouped directory lists
- `activeDirectoryPath`, `lastDirectoryPath`, and `focusedDirectoryColumnIndex` for focused/current directory resolution
- `PreviewEntry` and structured-tree adapters for JSON, TOML, YAML, XML, HTML, and Markdown.

## Session persistence

`KatanaDatabase` persists app and session state as JSON.
`SessionRestore` converts the latest session into `FinderState`.

`SessionRestore` deliberately knows how to build preview columns from saved column metadata.
It should remain the only place that maps a `SavedColumn` to a live `ColumnType`.
`savedColumnsFromFinderState` is the inverse mapping from live columns to persistence.
Do not duplicate either mapping inside `ColumnFinder`.

## UI building blocks

The following components exist to reduce repetition and should be reused before writing new UI.

### Preview scaffolding

- `PreviewColumnShell`: shared focused preview surface wrapper.
- `PreviewHeaderSurface`: shared colored surface and click/drag header row.
- `PreviewNavigationButtons`: previous/next preview buttons.
- `PreviewHeaderIconButton`: one tooltip + header icon button.
- `PreviewHeaderTextButton`: one tooltip + header text button.
- `PreviewNavHeaderSurface`: header surface with previous/next navigation built in.
- `PreviewExpandButton`: expand/collapse preview button.
- `KeyboardFilePreviewColumn`: shared keyboard focus and close/delete handling for preview columns.
- `KeyboardListScroll`: keep a focused lazy item visible during keyboard navigation.
- `Tooltip`: shared tooltip wrapper.
- `CenterMessage`: shared centered loading/error/message view.
- `CenterProgress`: shared centered loading state.
- `PreviewSearchField`: shared search/filter text field with clear action.
- `mapColumnAfterPathChanges`: one-column remapping after move/rename/restore operations.
- `savedColumnsFromFinderState`: turn live columns into serializable saved columns.
- `SqliteTableData`: shared SQLite table grid, relation pickers, hints, and cell editing.
- `SqliteDialogs`: insert row and SQL console dialogs.

### Directory column

- `DirectoryColumnHeader`: title, tree drag behavior, and action row.
- `DirectoryHeaderActions`: terminal/copy/close controls for a directory header.
- `DirectoryFilterBar`: animated inline directory filter.
- `DirectoryGroupHeader`: focusable collapsible group title.
- `DirectoryItemRow`: one file or folder row, including selection colors and size bar.
- `DirectoryScrollMetrics`: lazy list scroll math and measured row heights.
- `DirectorySizeState`: recursive size calculation state and shares.
- `DirectorySizes`: recursive size traversal and human-readable size formatting.

### Media previews

- `MediaHeader`: video/audio header with volume, speed, subtitles, chapters, and metadata controls.
- `MediaControls`: play/pause, seek, hover preview, and time labels.
- `MediaSlider`: shared horizontal media track used by seek and volume.
- `MediaHoverPreview`: secondary player used only for frame capture.
- `MediaFrameImage`: decode bitmaps and convert captured frame formats.
- `MediaPreviewDialogs`: subtitle and metadata dialogs.

### Text and structured previews

- `Fb2Parser`: FB2 source extraction, entity decoding, and pagination.
- `TextEditorHeader`: editor title and editor actions.
- `StructuredPreviewHeader`: reader header with outline, view mode, and reader options.
- `StructuredEntryPane`: outline/list pane shared by structured previews.
- `DocumentViewer`: shared PDF/EPUB viewer with search, selection, page controls, and thumbnails.
- `MarkdownDocumentPreview`: shared markdown rendering path.

## Adding a new preview column

1. Add a pure model or adapter in `models/` if needed.
2. Add a serializable `ColumnType` and `SavedColumnType` entry if the preview can be restored.
3. Extend `SessionRestore` instead of adding restore logic to `ColumnFinder`.
4. Build the UI from `PreviewHeaderSurface`, `PreviewButtons`, `KeyboardListScroll`, and existing dialogs.
5. Keep keyboard behavior in `previewColumnKeyboardCommand` when the command is generic.
6. Add platform-specific decoding only through an `expect`/`actual` bridge like `MediaImageDecode`.

## Commit style

Commit subjects should use a bracketed module prefix, lowercase text, no punctuation, and no push without explicit approval.
Examples:
- `[ui] extract directory filter bar`
- `[media] add preview chapters and subtitles`

## Current refactor direction

The codebase is moving away from large monolithic composables.
Future work should continue splitting by intent:

- state and calculation helpers,
- one composable per visually isolated block,
- shared buttons and headers,
- platform bridges only for APIs that cannot be common.

When a block appears in more than one preview, move it into a shared component instead of copying it.
