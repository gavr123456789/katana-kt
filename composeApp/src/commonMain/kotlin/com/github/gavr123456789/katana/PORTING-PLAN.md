# plan for porting katana from compose to niva cljfx

## goal

move the katana desktop app from compose multiplatform to the niva cljfx stack
used in `~/Documents/Fun/nin-cljfx`:

- ui is written in niva in the smalltalk style used by nin-cljfx examples
- widgets are plain cljfx description maps produced by bind modules
- the target is desktop jvm only, the ios and android sources stay behind

## current state of the compose app

- `commonMain` holds 136 kotlin files with about 14.5k lines
- the app is a macos style finder with a multi column browser
- biggest files
  - `ColumnFinder.kt` 3133 lines, the whole app shell and state machine
  - `DirectoryColumn.kt` 1236 lines, one browser column
  - preview columns for sqlite fb2 media text markdown pdf image folder
- `jvmMain` holds the actual implementations of expect classes
  - file operations with trash
  - sqlite through a native driver
  - audio playback, shell utils, native launcher, date utils
- settings and favorites persist through a small json layer

## target layout

new niva project next to `nin-cljfx`, same shape

```text
nin-katana/
  main.niva              entry
  niva.bindings          bind registry
  katana/                bind modules
    theme.bind.niva      colors sizes fonts as host data
    fs.bind.niva         java nio file and path helpers
    ops.bind.niva        copy move trash rename dialogs
    db.bind.niva         sqlite through jdbc
    render.bind.niva     markdown pdf fb2 to html or images
    shell.bind.niva      process builder and desktop open
    media.bind.niva      audio and video through javafx media
  ui/                    niva sources, one type per screen area
    app.niva
    finder.niva
    directoryColumn.niva
    sidebar.niva
    previews/
  examples or main entry like nin-cljfx
```

## bind modules that nin-cljfx still lacks

these blocks exist in cljfx but have no niva binds yet, they are the real cost

- keyboard and drag input on widgets
  - `:on-key-pressed` `:on-key-released` for the keyboard navigation
  - `:on-mouse-dragged` `:on-mouse-released` `:on-mouse-pressed` for rubber band
    selection and column resize
  - `:cursor` prop for the resize cursor
  - drag and drop props `:on-drag-detected` `:on-drag-over` `:on-drag-dropped`
- virtualized lists with cell factories for the directory columns
- text area selection and caret control for the editor column
- observable lists as a host type so large folders do not rebuild the atom
- a popover or custom window helper for tooltips and dialogs beyond alerts
- table view editing for the sqlite preview
- split pane with divider positions persisted

phase 0 exists to close exactly this gap, one bind module at a time with a
tiny example in `nin-cljfx` before katana starts using it

## mapping of the compose sources

| compose source | port target | notes |
| --- | --- | --- |
| `App.kt` theme colors | `theme.bind.niva` + constants | colors become paint strings |
| `ColumnFinder.kt` | `ui/finder.niva` | split by feature, never one 3k file again |
| `DirectoryColumn.kt` | `ui/directoryColumn.niva` | list view plus custom headers |
| `FavoritesSidebar.kt` | `ui/sidebar.niva` | list view with context menu |
| preview columns | `ui/previews/*.niva` | one file per preview type |
| `ActionBar` `SortBar` `SqliteEditorBar` | `ui/bars.niva` | simple widget rows |
| `models/*` | niva types | records like `Person` in the gallery |
| `utils/FileUtils.kt` | `fs.bind.niva` | emit templates over `java.nio.file` |
| `FileOperations.jvm.kt` | `ops.bind.niva` | `Files/move` with `REPLACE_EXISTING`, trash through `Files` or apple script |
| `sqlite/*` | `db.bind.niva` | jdbc `org.xerial:sqlite-jdbc` as host dep |
| `utils/Markdown*` | `render.bind.niva` | commonmark to html then `webView` |
| `PdfPreviewColumn` | `render.bind.niva` | pdfbox page to `BufferedImage` then `imageView` |
| `Fb2ReaderColumn` | `render.bind.niva` | xml parse to html then `webView` |
| `AudioPreviewColumn` `KiteMediaPreviewColumn` | `media.bind.niva` | reuse nin-cljfx media binds |
| `TerminalColumn.kt` | `shell.bind.niva` | `ProcessBuilder` with line pumping |
| `AudioPlayback.kt` | `media.bind.niva` | javafx `MediaPlayer` |
| `data/*Settings*` | edn or properties file | keep it simple, no json lib |
| `ui/cursor` `Tooltip` `TreeHeaderDrag` | input binds from phase 0 | cursor and tooltip binds first |

## phases

### phase 0 bind groundwork in nin-cljfx

1. input binds: key pressed, mouse pressed, dragged, released, cursor prop
2. selection and cell factories for list view and table view
3. observable list host type and a `ListView` that mutates instead of rebuilds
4. drag and drop binds
5. popover or custom tooltip window helper
6. each bind lands with a small example and a smoke entry

done when every input used by katana has a passing example

### phase 1 app shell

1. new project skeleton with registry and theme binds
2. window with dark theme colors and the orange accent
3. border layout: sidebar left, column area center, action bar bottom
4. favorites sidebar reads a hardcoded list and opens a column
5. one directory column driven by `fs.bind.niva`

done when the app browses a folder in one column like the compose version

### phase 2 directory columns

1. multi column navigation with history per column
2. column headers with sort bar and directory grouping
3. selection model with rubber band and keyboard navigation
4. column resize handles with saved widths
5. rename dialog and context menus

done when day to day browsing in columns works

### phase 3 file operations

1. copy move delete rename through `java.nio.file`
2. move to trash on macos
3. progress dialog for long operations
4. navigation refresh after operations

done when file ops match the compose behavior on macos

### phase 4 previews

in dependency order, each preview is one niva file

1. folder preview and text editor with the text area binds
2. image preview with zoom toolbar
3. markdown and fb2 through html in web view
4. pdf through pdfbox rendered pages
5. audio and media previews
6. structured preview and sqlite preview with editor bar

done when every preview type opens from a column

### phase 5 services and persistence

1. terminal column through `shell.bind.niva`
2. open in default app and open terminal here
3. favorites, sort and column settings persisted to edn
4. sqlite editor actions through `db.bind.niva`

done when a restart restores favorites and settings

### phase 6 polish

1. tooltips cursors and the small transitions
2. keyboard shortcut map ported from `models/*Shortcuts*`
3. smoke script covering every preview with sample files
4. readme and handoff with the new gotchas

## risks

- the whole view rebuild on atom reset is too coarse for a finder
  mitigation: per column state atoms and observable lists, replace only the
  changed column
- rubber band selection and drag reorder are custom pointer logic, this is the
  most fragile bind area, budget real time for it in phase 0
- pdf and sqlite need extra host deps, keep them out of phase 1
- the compose column model has accumulated 3k lines of edge cases, expect the
  port to simplify rather than copy line by line
- native trash and default app launching differ per os, the plan targets macos
  first exactly like the compose app

## suggested order of work

1. phase 0 binds in nin-cljfx, one pull sized change per bind
2. phase 1 shell in a new `nin-katana` project
3. phases 2 to 4 in order, previews can interleave with phase 2 work
4. keep `scripts/test.sh` and `scripts/smoke.sh` green after every phase
5. commit per phase with the `[nin katana]` module tag
