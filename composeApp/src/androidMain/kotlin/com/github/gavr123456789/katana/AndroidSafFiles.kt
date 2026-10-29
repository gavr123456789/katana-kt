package com.github.gavr123456789.katana

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.util.Base64
import com.github.gavr123456789.katana.utils.getFileName
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

internal data class AndroidDocumentInfo(
    val documentId: String,
    val name: String,
    val mimeType: String,
    val size: Long,
    val lastModified: Long
) {
    val isDirectory: Boolean get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
}

/** Resolves app-private paths and SAF paths of the form `saf:<tree-uri-token>/<child>/...`. */
internal object AndroidSafFiles {
    private const val SAF_PREFIX = "saf:"
    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    fun rootPath(treeUri: Uri): String {
        val token = Base64.encodeToString(
            treeUri.toString().toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$SAF_PREFIX$token"
    }

    fun isSafPath(path: String): Boolean = path.startsWith(SAF_PREFIX)

    fun isSafRoot(path: String): Boolean {
        if (!isSafPath(path)) return false
        val token = path.removePrefix(SAF_PREFIX)
        return token.isNotEmpty() && '/' !in token
    }

    fun appFilesDirectory(): String = appContext?.filesDir?.absolutePath.orEmpty()

    fun grantedTreeRoots(): List<String> {
        val resolver = appContext?.contentResolver ?: return emptyList()
        return runCatching {
            resolver.persistedUriPermissions
                .asSequence()
                .filter { it.isReadPermission }
                .map { rootPath(it.uri) }
                .distinct()
                .toList()
        }.getOrDefault(emptyList())
    }

    fun isPrivatePath(path: String): Boolean {
        val root = runCatching { File(appFilesDirectory()).canonicalPath }.getOrNull()?.trimEnd(File.separatorChar)
            ?: return false
        val candidate = runCatching { File(path).canonicalPath }.getOrNull() ?: return false
        return candidate == root || candidate.startsWith(root + File.separator)
    }

    fun displayName(path: String): String {
        if (!isSafPath(path)) return getFileName(path)
        val context = appContext ?: return "Selected folder"
        val document = resolveDocumentUri(context.contentResolver, path) ?: return "Selected folder"
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return query(context.contentResolver, document, projection) { cursor ->
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex) else null
        }.orEmpty().ifBlank { "Selected folder" }
    }

    fun displayPath(path: String): String {
        val treeUri = treeUri(path) ?: return path
        val rootPath = rootPath(treeUri)
        val rootName = displayName(rootPath)
        val relativePath = path.removePrefix(rootPath).trimStart('/')
        return if (relativePath.isEmpty()) rootName else "$rootName/$relativePath"
    }

    fun treeUri(path: String): Uri? {
        if (!isSafPath(path)) return null
        val token = path.removePrefix(SAF_PREFIX).substringBefore('/')
        if (token.isEmpty()) return null
        return runCatching {
            Uri.parse(String(Base64.decode(token, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8))
        }.getOrNull()
    }

    fun isSafPathAtOrBelow(path: String, rootPath: String): Boolean =
        path == rootPath || path.startsWith("$rootPath/")

    fun isDirectoryEmpty(path: String): Boolean? {
        val context = appContext ?: return null
        val tree = treeUri(path) ?: return null
        val directory = resolveDocumentUri(context.contentResolver, path) ?: return null
        val parentId = runCatching { DocumentsContract.getDocumentId(directory) }.getOrNull() ?: return null
        val children = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        }.getOrNull() ?: return null
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return query(context.contentResolver, children, projection) { cursor ->
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (nameIndex < 0) return@query null
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex) ?: return@query null
                if (!name.startsWith('.')) return@query false
            }
            true
        }
    }

    fun listChildren(path: String): List<AndroidDocumentInfo> {
        val context = appContext ?: return emptyList()
        val treeUri = treeUri(path) ?: return emptyList()
        val directory = resolveDocumentUri(context.contentResolver, path) ?: return emptyList()
        val parentId = runCatching { DocumentsContract.getDocumentId(directory) }.getOrNull() ?: return emptyList()
        val childrenUri = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        }.getOrNull() ?: return emptyList()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        return query(context.contentResolver, childrenUri, projection) { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modifiedIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            if (idIndex < 0 || nameIndex < 0 || mimeIndex < 0) return@query emptyList()
            buildList {
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIndex) ?: continue
                    val documentId = cursor.getString(idIndex) ?: continue
                    val mimeType = cursor.getString(mimeIndex) ?: continue
                    add(
                        AndroidDocumentInfo(
                            documentId = documentId,
                            name = name,
                            mimeType = mimeType,
                            size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else 0L,
                            lastModified = if (modifiedIndex >= 0 && !cursor.isNull(modifiedIndex)) cursor.getLong(modifiedIndex) else 0L
                        )
                    )
                }
            }
        }.orEmpty()
    }

    fun documentUri(path: String): Uri? {
        val context = appContext ?: return null
        return resolveDocumentUri(context.contentResolver, path)
    }

    fun setAudioDataSource(player: MediaPlayer, path: String) {
        if (!isSafPath(path)) {
            player.setDataSource(File(path).absolutePath)
            return
        }
        val context = appContext ?: throw IllegalStateException("Android file access is unavailable.")
        val document = documentUri(path) ?: throw IllegalArgumentException("The audio file is unavailable.")
        player.setDataSource(context, document)
    }

    fun isDirectory(path: String): Boolean {
        val context = appContext ?: return false
        val document = resolveDocumentUri(context.contentResolver, path) ?: return false
        val projection = arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE)
        return query(context.contentResolver, document, projection) { cursor ->
            val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            mimeIndex >= 0 && cursor.moveToFirst() &&
                cursor.getString(mimeIndex) == DocumentsContract.Document.MIME_TYPE_DIR
        } == true
    }

    fun openInput(path: String): InputStream? {
        val context = appContext ?: return null
        val document = resolveDocumentUri(context.contentResolver, path) ?: return null
        return runCatching { context.contentResolver.openInputStream(document) }.getOrNull()
    }

    fun openInput(uri: Uri): InputStream? =
        runCatching { appContext?.contentResolver?.openInputStream(uri) }.getOrNull()

    fun openOutput(uri: Uri): OutputStream? =
        runCatching { appContext?.contentResolver?.openOutputStream(uri, "wt") }.getOrNull()

    fun childPath(parentPath: String, childName: String): String = "$parentPath/$childName"

    fun createDocument(parentPath: String, name: String, mimeType: String): Uri? {
        if (name.isBlank() || '/' in name || '\\' in name || '\u0000' in name) return null
        val context = appContext ?: return null
        val parent = resolveDocumentUri(context.contentResolver, parentPath) ?: return null
        if (resolveDocumentUri(context.contentResolver, childPath(parentPath, name)) != null) return null
        val created = runCatching { DocumentsContract.createDocument(context.contentResolver, parent, mimeType, name) }.getOrNull()
            ?: return null
        val actualName = displayName(context.contentResolver, created)
        if (actualName != name) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
            return null
        }
        return created
    }

    fun deleteDocument(path: String): Boolean {
        val context = appContext ?: return false
        val document = resolveDocumentUri(context.contentResolver, path) ?: return false
        return runCatching { DocumentsContract.deleteDocument(context.contentResolver, document) }.getOrDefault(false)
    }

    fun renameDocument(path: String, newName: String): Uri? {
        if (isSafRoot(path)) return null
        if (newName.isBlank() || '/' in newName || '\\' in newName || '\u0000' in newName) return null
        val context = appContext ?: return null
        val document = resolveDocumentUri(context.contentResolver, path) ?: return null
        val parentPath = path.substringBeforeLast('/', "")
        val destinationPath = childPath(parentPath, newName)
        if (destinationPath != path && resolveDocumentUri(context.contentResolver, destinationPath) != null) return null
        return runCatching { DocumentsContract.renameDocument(context.contentResolver, document, newName) }.getOrNull()
    }

    fun writeTextAtomically(path: String, text: String): Boolean {
        val context = appContext ?: return false
        val parentPath = path.substringBeforeLast('/', "")
        val fileName = path.substringAfterLast('/')
        if (parentPath.isEmpty() || fileName.isBlank()) return false
        val parent = resolveDocumentUri(context.contentResolver, parentPath) ?: return false
        val temporaryName = ".katana-write-${UUID.randomUUID()}.tmp"
        val temporary = runCatching {
            DocumentsContract.createDocument(context.contentResolver, parent, "text/plain", temporaryName)
        }.getOrNull() ?: return false
        var temporaryNeedsCleanup = true
        return try {
            val output = context.contentResolver.openOutputStream(temporary, "wt") ?: return false
            output.bufferedWriter(Charsets.UTF_8).use { it.write(text) }

            val existing = resolveDocumentUri(context.contentResolver, path)
            val backupName = ".katana-backup-${UUID.randomUUID()}.tmp"
            val backup = existing?.let { runCatching {
                DocumentsContract.renameDocument(context.contentResolver, it, backupName)
            }.getOrNull() }
            if (existing != null && backup == null) return false

            val installed = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, temporary, fileName)
            }.getOrNull()
            if (installed == null) {
                backup?.let { runCatching { DocumentsContract.renameDocument(context.contentResolver, it, fileName) } }
                return false
            }
            temporaryNeedsCleanup = false
            backup?.let { runCatching { DocumentsContract.deleteDocument(context.contentResolver, it) } }
            true
        } catch (_: Exception) {
            false
        } finally {
            if (temporaryNeedsCleanup) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, temporary) }
            }
        }
    }

    fun watchDirectories(paths: Set<String>, onChanged: (String) -> Unit): () -> Unit {
        val resolver = appContext?.contentResolver ?: return {}
        val observers = paths.mapNotNull { path ->
            val document = documentUri(path) ?: return@mapNotNull null
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = onChanged(path)
                override fun onChange(selfChange: Boolean, uri: Uri?) = onChanged(path)
            }
            runCatching { resolver.registerContentObserver(document, true, observer) }
                .onFailure { return@mapNotNull null }
            observer
        }
        return { observers.forEach { observer -> runCatching { resolver.unregisterContentObserver(observer) } } }
    }

    private fun resolveDocumentUri(resolver: ContentResolver, path: String): Uri? {
        val treeUri = treeUri(path) ?: return null
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        var documentId = rootId
        val relativePath = path.removePrefix(rootPath(treeUri)).trimStart('/')
        if (relativePath.isNotEmpty()) {
            relativePath.split('/').forEach { name ->
                val childrenUri = runCatching {
                    DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
                }.getOrNull() ?: return null
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                )
                documentId = query(resolver, childrenUri, projection) { cursor ->
                    val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idIndex < 0 || nameIndex < 0) return@query null
                    var found: String? = null
                    while (cursor.moveToNext()) {
                        if (cursor.getString(nameIndex) == name) {
                            found = cursor.getString(idIndex)
                            break
                        }
                    }
                    found
                } ?: return null
            }
        }
        return runCatching { DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId) }.getOrNull()
    }

    private fun displayName(resolver: ContentResolver, document: Uri): String? {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return query(resolver, document, projection) { cursor ->
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex) else null
        }
    }

    private inline fun <T> query(
        resolver: ContentResolver,
        uri: Uri,
        projection: Array<String>,
        read: (android.database.Cursor) -> T
    ): T? = runCatching {
        resolver.query(uri, projection, null, null, null)?.use(read)
    }.getOrNull()
}

internal fun androidFile(path: String): File? =
    path.takeUnless(AndroidSafFiles::isSafPath)?.let(::File)
