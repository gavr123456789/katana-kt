# План: KitePDF 0.14.0 для Katana

## Статус на старт (26.11.2026)

- `kotlin` 2.4.21 — уже актуально
- `composeMultiplatform` 1.13.0-rc01 — уже актуально
- `kitepdf-pdf/epub/compose-viewer` 0.14.0 — уже актуально
- Android minSdk 26 (печать на Android потребует 29)
- Ручной `Fb2Parser.kt` + `Fb2ReaderColumn` — в ветке TextEditorColumn для `.fb2`

## Шаги

### Шаг 1 — FB2/MOBI/HTML/TXT через общий PdfPreviewColumn
- Убрать ветку `.fb2` из TextEditorColumn
- В `PdfPreviewColumn` открывать по расширению: `.fb2`, `.mobi`, `.kf8`, `.html`, `.htm`, `.txt` -> `KiteDoc.open` (через kitepdf-epub); `.pdf` -> PdfDocument; `.epub` -> EpubDocument
- Удалить `Fb2Parser.kt`, `Fb2ReaderColumn.kt`, `Fb2ReaderHeader.kt`
- Перенести сохранение прогресса FB2 (page/charOffset) на общий KiteBookmark/KiteScrollPosition
- Проверить срез: список промоутанных форматов показать в UI

### Шаг 2 — close() при закрытии вкладки
- В `PdfPreviewColumn` добавить `DisposableEffect`/`LaunchedEffect` с вызовом `close()` на `KiteDocument` при unmount/path change
- Проверить, что куски один раз закрываются и не гаснут «чужие» документы

### Шаг 3 — Печать через kitepdf-native-renderer
- Добавить зависимость `kitepdf-native-renderer`
- Bump Android minSdk 26 -> 29 (только если печать нужна на Android; иначе оставляем 26)
- Кнопка «Печать» в PdfPreviewColumn для JVM/Android (iOS — не поддерживается)
- Обработка ошибки «печать не поддерживается» на iOS

### Шаг 4 — Поиск whole-word и диакритика
- Убедиться, что `search` в DocumentViewer/KiteDocViewState использует whole-word режим из 0.14.0
- Подтвердить поиск по «café» vs «cafe»

### Шаг 5 — Баннер предупреждений (issue #943, warning strip)
- Подключить показ предупреждений kitepdf (шрифт fallback, missing images, unsupported format) в PdfPreviewColumn
- Стиль: тонкая полоса под хедером

## Проверки по каждому шагу

- `./gradlew :composeApp:compileKotlinJvm` (+ Android release сборка, smoke)
- Запуск JVM-билда, открытие PDF/EPUB/FB2/HTML/TXT/MOBI
- Тесты, если есть

## Риски

- Whole-word/diacritic поиском — отдельный API, проверить сигнатуру в 0.14.0
- Печать: minSdk 29 затронет Android-разметку и манифест
- FB2-миграция потеряет прогресс чтения старых FB2-файлов (миграция MediaProgress либо сброс прогресса)
- Веб/native-renderer — путь неизвестен, тестировать на JVM

## Не делать

- PAdES подписи не интегрируем
- kitepdf-media в фоне не трогаем
- kiteplayer (0.3.0) не обновляем
