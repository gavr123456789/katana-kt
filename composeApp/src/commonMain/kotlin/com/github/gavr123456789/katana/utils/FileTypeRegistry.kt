package com.github.gavr123456789.katana.utils

/** File content families used by previews and classification. */
enum class FileCategory {
    OTHER,
    DOCUMENT,
    TEXT,
    IMAGE,
    AUDIO,
    VIDEO,
    PDF,
    SQLITE,
    EPUB,
    JSON
}

/** Icon families retain the richer grouping used by the Compose file list. */
enum class FileIconCategory {
    IMAGE,
    VIDEO,
    AUDIO,
    PDF,
    DOCUMENT,
    DATABASE,
    TEXT,
    SPREADSHEET,
    PRESENTATION,
    ARCHIVE,
    CODE,
    APPLICATION,
    OTHER
}

/**
 * Central extension registry shared by sorting, icons, and previews.
 *
 * The preview categories follow Godot's supported file families, with the image formats already
 * previewed by Compose retained as well. Icon and sort groups stay broader than preview support so
 * files such as FLAC and video formats still receive useful labels and icons.
 */
object FileTypeRegistry {
    private val textExtensions = setOf(
        "txt", "md", "markdown", "gd", "gdshader", "json", "yaml", "yml", "csv", "xml",
        "toml", "ini", "cfg", "sh", "py", "js", "ts", "css", "html",
        // Existing Compose text/editor formats.
        "log", "kt", "kts", "java", "cpp", "c", "h", "swift", "gradle", "properties", "fb2"
    )
    private val imagePreviewExtensions = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "tiff", "svg", "ico"
    )
    private val audioPreviewExtensions = setOf("mp3", "wav", "ogg", "flac", "m4a", "aac", "opus")
    private val documentExtensions = setOf("txt", "md", "markdown", "doc", "docx", "odt", "rtf", "fb2")

    fun isReaderDocument(path: String): Boolean =
        extension(path) in setOf("fb2", "mobi", "kf8", "html", "htm", "txt")

    private val imageIconExtensions = imagePreviewExtensions
    private val audioIconExtensions = audioPreviewExtensions
    private val videoPreviewExtensions = setOf("mp4", "avi", "mkv", "mov", "wmv", "flv", "webm")
    private val videoExtensions = videoPreviewExtensions
    private val pdfExtensions = setOf("pdf")
    private val sqliteExtensions = setOf("db", "sqlite", "sqlite3", "db3")
    private val epubExtensions = setOf("epub")
    private val textIconExtensions = setOf("txt", "md", "markdown", "log")
    private val spreadsheetExtensions = setOf("xls", "xlsx", "csv")
    private val presentationExtensions = setOf("ppt", "pptx")
    private val archiveExtensions = setOf("zip", "rar", "7z", "tar", "gz")
    private val codeExtensions = setOf(
        "kt", "kts", "java", "py", "js", "ts", "cpp", "c", "h", "swift", "html", "css",
        "xml", "json", "gradle", "properties", "toml", "gd", "gdshader", "yaml", "yml", "ini",
        "cfg", "sh"
    )
    private val applicationExtensions = setOf("exe", "app", "dmg", "deb", "apk")

    private val movieGroupExtensions = videoExtensions
    private val musicGroupExtensions = audioIconExtensions
    private val pdfGroupExtensions = pdfExtensions
    private val sqliteGroupExtensions = sqliteExtensions
    private val epubGroupExtensions = epubExtensions
    private val documentGroupExtensions = setOf("doc", "docx", "txt", "md", "markdown", "log", "rtf", "odt", "fb2")
    private val spreadsheetGroupExtensions = spreadsheetExtensions
    private val presentationGroupExtensions = presentationExtensions
    private val archiveGroupExtensions = archiveExtensions
    private val developerGroupExtensions = codeExtensions
    private val applicationGroupExtensions = applicationExtensions

    /** Accepts a path, filename, or bare extension and returns its lowercase extension. */
    fun extension(pathOrExtension: String): String {
        val hasPathSeparator = '/' in pathOrExtension || '\\' in pathOrExtension
        val name = pathOrExtension.substringAfterLast('/').substringAfterLast('\\')
        if (name.isEmpty()) return ""
        val dot = name.lastIndexOf('.')
        return when {
            dot >= 0 -> name.substring(dot + 1).lowercase()
            hasPathSeparator -> ""
            else -> name.lowercase()
        }
    }

    /** Extracts an extension from a file name; a dotless name is not treated as an extension. */
    fun extensionFromFileName(fileName: String): String =
        fileName.substringAfterLast('/').substringAfterLast('\\').substringAfterLast('.', "").lowercase()

    fun categoryForPath(path: String): FileCategory = categoryForNormalizedExtension(extension(path))

    /** ZIP is the archive format currently supported by the extraction action. */
    fun isExtractableArchive(path: String): Boolean = extension(path) == "zip"

    fun categoryForExtension(value: String): FileCategory = categoryForNormalizedExtension(extension(value))

    fun categoryForFileName(fileName: String): FileCategory =
        categoryForNormalizedExtension(extensionFromFileName(fileName))

    private fun categoryForNormalizedExtension(normalized: String): FileCategory {
        return when {
            normalized in imagePreviewExtensions -> FileCategory.IMAGE
            normalized in audioPreviewExtensions -> FileCategory.AUDIO
            normalized in videoPreviewExtensions -> FileCategory.VIDEO
            normalized == "json" -> FileCategory.JSON
            normalized in textExtensions -> FileCategory.TEXT
            normalized in pdfExtensions -> FileCategory.PDF
            normalized in sqliteExtensions -> FileCategory.SQLITE
            normalized in epubExtensions -> FileCategory.EPUB
            normalized in documentExtensions -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    fun iconCategoryForPath(path: String): FileIconCategory {
        return iconCategoryForNormalizedExtension(extension(path))
    }

    fun iconCategoryForFileName(fileName: String): FileIconCategory =
        iconCategoryForNormalizedExtension(extensionFromFileName(fileName))

    private fun iconCategoryForNormalizedExtension(normalized: String): FileIconCategory {
        return when {
            normalized in imageIconExtensions -> FileIconCategory.IMAGE
            normalized in videoExtensions -> FileIconCategory.VIDEO
            normalized in audioIconExtensions -> FileIconCategory.AUDIO
            normalized in pdfExtensions -> FileIconCategory.PDF
            normalized in sqliteExtensions -> FileIconCategory.DATABASE
            normalized in epubExtensions -> FileIconCategory.DOCUMENT
            normalized in textIconExtensions -> FileIconCategory.TEXT
            normalized in spreadsheetExtensions -> FileIconCategory.SPREADSHEET
            normalized in presentationExtensions -> FileIconCategory.PRESENTATION
            normalized in documentExtensions -> FileIconCategory.DOCUMENT
            normalized in archiveExtensions -> FileIconCategory.ARCHIVE
            normalized in codeExtensions -> FileIconCategory.CODE
            normalized in applicationExtensions -> FileIconCategory.APPLICATION
            else -> FileIconCategory.OTHER
        }
    }

    fun sortGroup(path: String, isDirectory: Boolean = false): String {
        if (isDirectory) return "Folders"
        return sortGroupForNormalizedExtension(extension(path))
    }

    fun sortGroupForFileName(fileName: String, isDirectory: Boolean = false): String {
        if (isDirectory) return "Folders"
        return sortGroupForNormalizedExtension(extensionFromFileName(fileName))
    }

    private fun sortGroupForNormalizedExtension(normalized: String): String {
        return when {
            normalized in imagePreviewExtensions -> "Images"
            normalized in movieGroupExtensions -> "Movies"
            normalized in musicGroupExtensions -> "Music"
            normalized in pdfGroupExtensions -> "PDF Documents"
            normalized in sqliteGroupExtensions -> "SQLite Databases"
            normalized in epubGroupExtensions -> "EPUB Documents"
            normalized in documentGroupExtensions -> "Documents"
            normalized in spreadsheetGroupExtensions -> "Spreadsheets"
            normalized in presentationGroupExtensions -> "Presentations"
            normalized in archiveGroupExtensions -> "Archives"
            normalized in developerGroupExtensions -> "Developer"
            normalized in applicationGroupExtensions -> "Applications"
            else -> "Other"
        }
    }

    fun isPreviewable(path: String): Boolean = categoryForPath(path) in PREVIEWABLE_CATEGORIES

    fun isMedia(path: String): Boolean = categoryForPath(path) in MEDIA_CATEGORIES

    fun isText(path: String): Boolean = categoryForPath(path) == FileCategory.TEXT


    fun isMarkdown(path: String): Boolean = extension(path) in MARKDOWN_EXTENSIONS

    private val PREVIEWABLE_CATEGORIES =
        setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO, FileCategory.TEXT, FileCategory.PDF, FileCategory.SQLITE, FileCategory.EPUB, FileCategory.JSON)
    private val MEDIA_CATEGORIES = setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
    private val MARKDOWN_EXTENSIONS = setOf("md", "markdown")
}
