package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.utils.FileTypeRegistry
import android.webkit.MimeTypeMap
import com.github.gavr123456789.katana.utils.getFileName
import com.github.gavr123456789.katana.utils.getParentPath
import com.github.gavr123456789.katana.utils.isSameOrDescendantPath
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.io.BufferedInputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import android.util.Base64

actual class FileOperationService actual constructor(trashDirectory: String?) {
    actual val supportsArchiveExtraction: Boolean get() = true
    actual val supportsArchiveCreation: Boolean get() = true

    private val fileSystem = FileSystemProvider()
    private val trashRoot = File(trashDirectory ?: AndroidSafFiles.appFilesDirectory() + "/.katana/trash")

    actual fun plan(
        operation: FileOperation,
        sources: List<String>,
        destinationDirectory: String?,
        conflictPolicy: ConflictPolicy
    ): FileOperationPlan {
        val destination = destinationDirectory?.let(::normalize)
        val validationErrors = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val steps = mutableListOf<FileOperationStep>()
        val plannedCopyDestinations = mutableSetOf<String>()

        if (operation != FileOperation.DELETE) {
            if (destination == null || !isDirectory(destination)) {
                validationErrors += "Destination directory does not exist: ${destinationDirectory.orEmpty()}"
            } else if (!isAllowed(destination)) {
                validationErrors += "Destination is outside app storage or selected SAF folders: $destination"
            }
        }

        topLevelFilePaths(sources).forEach { rawSource ->
            val source = normalize(rawSource)
            if (isStorageRoot(source) || !isAllowed(source) || !exists(source)) {
                steps += FileOperationStep(
                    source = rawSource,
                    skipReason = "Path does not exist or is not accessible: $rawSource",
                    isFailure = true
                )
                return@forEach
            }
            if (operation == FileOperation.DELETE) {
                steps += FileOperationStep(source = source)
                return@forEach
            }

            val targetDirectory = destination ?: return@forEach
            var target = joinPath(targetDirectory, fileName(source))
            if (samePath(parentPath(source), targetDirectory)) {
                if (operation == FileOperation.COPY) {
                    target = uniqueCopyDestination(target, plannedCopyDestinations)
                } else {
                    steps += FileOperationStep(
                        source = source,
                        destination = target,
                        skipReason = "Already in destination: ${fileName(source)}",
                        isFailure = true
                    )
                    return@forEach
                }
            }
            if (isDirectory(source) && isSameOrDescendantPath(target, source)) {
                steps += FileOperationStep(
                    source = source,
                    destination = target,
                    skipReason = "Cannot ${operation.name.lowercase()} a directory into itself",
                    isFailure = true
                )
                return@forEach
            }

            val conflict = exists(target)
            if (conflict) conflicts += target
            steps += FileOperationStep(
                source = source,
                destination = target,
                conflict = conflict,
                skipReason = if (conflict && conflictPolicy == ConflictPolicy.SKIP) {
                    "Destination already exists: $target"
                } else null
            )
        }

        return FileOperationPlan(
            operation = operation,
            destinationDirectory = destination,
            conflictPolicy = conflictPolicy,
            steps = steps,
            conflicts = conflicts,
            validationErrors = validationErrors
        )
    }

    actual fun execute(plan: FileOperationPlan): FileOperationResult =
        execute(plan) {}

    actual fun execute(
        plan: FileOperationPlan,
        onProgress: (FileOperationProgress) -> Unit
    ): FileOperationResult {
        if (plan.validationErrors.isNotEmpty()) return failed(plan.operation.name, plan.validationErrors)
        if (plan.conflicts.isNotEmpty() && plan.conflictPolicy == ConflictPolicy.ASK) {
            return failed(plan.operation.name, listOf("Name conflicts require a resolution policy"))
        }

        var successful = 0
        var failed = 0
        var skipped = 0
        val failures = mutableListOf<FileOperationFailure>()
        val warnings = mutableListOf<String>()
        val mappings = linkedMapOf<String, String>()
        val affected = linkedSetOf<String>()

        val totalSteps = plan.steps.size
        plan.steps.forEachIndexed { stepIndex, step ->
            if (stepIndex > 0) {
                onProgress(FileOperationProgress(stepIndex, totalSteps))
            }
            parentPath(step.source).takeIf(String::isNotEmpty)?.let(affected::add)
            step.destination?.let(::parentPath)?.takeIf(String::isNotEmpty)?.let(affected::add)
            if (step.conflict && plan.conflictPolicy == ConflictPolicy.SKIP) {
                skipped++
                return@forEachIndexed
            }
            if (step.skipReason != null) {
                if (step.isFailure) {
                    failed++
                    failures += FileOperationFailure(step.source, step.skipReason)
                } else skipped++
                return@forEachIndexed
            }

            val outcome = when (plan.operation) {
                FileOperation.DELETE -> moveToTrash(step.source)
                FileOperation.COPY, FileOperation.MOVE -> transfer(
                    source = step.source,
                    destination = requireNotNull(step.destination),
                    move = plan.operation == FileOperation.MOVE,
                    replaceExisting = step.conflict && plan.conflictPolicy == ConflictPolicy.REPLACE
                )
            }
            if (outcome.error == null) {
                successful++
                warnings += outcome.warnings
                if (plan.operation != FileOperation.DELETE) mappings[step.source] = requireNotNull(step.destination)
            } else {
                warnings += outcome.warnings
                failed++
                failures += FileOperationFailure(step.source, outcome.error)
            }
        }
        onProgress(FileOperationProgress(totalSteps, totalSteps))

        return FileOperationResult(
            operation = plan.operation.name,
            successful = successful,
            failed = failed,
            skipped = skipped,
            failures = failures,
            warnings = warnings,
            pathMappings = mappings,
            affectedDirectories = affected
        )
    }

    actual fun extractArchives(sources: List<String>): FileOperationResult {
        var successful = 0
        val failures = mutableListOf<FileOperationFailure>()
        val affectedDirectories = linkedSetOf<String>()

        sources.distinct().forEach { source ->
            val parent = parentPath(source)
            val error = runCatching { extractZipArchive(source, parent) }.exceptionOrNull()
            if (error == null) {
                successful++
                affectedDirectories += parent
            } else {
                failures += FileOperationFailure(
                    source,
                    "Could not extract archive: ${error.message ?: error::class.simpleName}"
                )
            }
        }

        return FileOperationResult(
            operation = "EXTRACT",
            successful = successful,
            failed = failures.size,
            failures = failures,
            affectedDirectories = affectedDirectories
        )
    }

    actual fun createArchive(sources: List<String>, destinationDirectory: String): FileOperationResult {
        val destination = normalize(destinationDirectory)
        val archiveSources = topLevelFilePaths(sources).map(::normalize)
        if (archiveSources.isEmpty()) return archiveFailure("No files were selected")
        if (!isAllowed(destination) || !isDirectory(destination)) {
            return archiveFailure("Destination directory is not accessible: $destination")
        }

        archiveSources.forEach { source ->
            if (!isAllowed(source) || !exists(source)) {
                return archiveFailure("Path does not exist or is not accessible: $source", source)
            }
            if (isDirectory(source) && isSameOrDescendantPath(destination, source)) {
                return archiveFailure("Destination is inside a selected folder", source)
            }
        }

        val initialName = archiveFileName(archiveSources)
        val archiveName = if (exists(joinPath(destination, initialName))) {
            nextAvailableCopyName(initialName) { exists(joinPath(destination, it)) }
        } else {
            initialName
        }
        val archivePath = joinPath(destination, archiveName)
        var temporaryFile: File? = null
        var createdSafArchive = false

        return try {
            if (isSafPath(destination)) {
                val archiveUri = AndroidSafFiles.createDocument(destination, archiveName, "application/zip")
                    ?: throw IOException("Could not create archive file")
                createdSafArchive = true
                val output = AndroidSafFiles.openOutput(archiveUri)
                    ?: throw IOException("Could not write archive file")
                ZipOutputStream(output).use { writeArchive(archiveSources, it) }
            } else {
                val temp = File(destination, ".katana-archive-${UUID.randomUUID()}.tmp")
                temporaryFile = temp
                ZipOutputStream(FileOutputStream(temp)).use { writeArchive(archiveSources, it) }
                Files.move(temp.toPath(), File(archivePath).toPath())
                temporaryFile = null
            }
            FileOperationResult(
                operation = "ARCHIVE",
                successful = archiveSources.size,
                affectedDirectories = setOf(destination)
            )
        } catch (exception: Exception) {
            temporaryFile?.delete()
            if (createdSafArchive) AndroidSafFiles.deleteDocument(archivePath)
            archiveFailure(
                "Could not create archive: ${exception.message ?: exception::class.simpleName}",
                archiveSources.firstOrNull()
            )
        }
    }

    private fun archiveFileName(sources: List<String>): String {
        if (sources.size != 1) return "Archive.zip"
        val name = fileName(sources.single())
        val extensionStart = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        return "${name.substring(0, extensionStart)}.zip"
    }

    private fun archiveFailure(message: String, source: String? = null) = FileOperationResult(
        operation = "ARCHIVE",
        failed = 1,
        failures = listOf(FileOperationFailure(source, message))
    )

    private fun writeArchive(sources: List<String>, zip: ZipOutputStream) {
        val usedRootNames = mutableSetOf<String>()
        sources.forEach { source ->
            val originalName = fileName(source).replace('\\', '_').ifBlank { "Archive" }
            val rootName = if (originalName in usedRootNames) {
                nextAvailableCopyName(originalName) { it in usedRootNames }
            } else {
                originalName
            }
            usedRootNames += rootName
            addArchivePath(source, rootName, zip)
        }
    }

    private fun addArchivePath(path: String, entryName: String, zip: ZipOutputStream) {
        if (!isAllowed(path) || !exists(path)) throw IOException("Selected item is not accessible: $path")
        if (!isSafPath(path) && Files.isSymbolicLink(File(path).toPath())) {
            throw IOException("Symbolic links cannot be archived: $path")
        }
        if (isDirectory(path)) {
            zip.putNextEntry(ZipEntry("$entryName/"))
            zip.closeEntry()
            val children = if (isSafPath(path)) {
                AndroidSafFiles.listChildren(path).map { AndroidSafFiles.childPath(path, it.name) }
            } else {
                File(path).listFiles()?.map(File::getAbsolutePath)
                    ?: throw IOException("Could not read folder: $path")
            }
            children.forEach { child ->
                val childName = fileName(child).replace('\\', '_')
                addArchivePath(child, "$entryName/$childName", zip)
            }
        } else {
            if (!isSafPath(path) && !File(path).isFile) {
                throw IOException("Only regular files and folders can be archived: $path")
            }
            val input = if (isSafPath(path)) AndroidSafFiles.openInput(path) else FileInputStream(File(path))
            zip.putNextEntry(ZipEntry(entryName))
            (input ?: throw IOException("Could not read file: $path")).use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    private fun extractZipArchive(source: String, parent: String) {
        if (!FileTypeRegistry.isExtractableArchive(source)) throw IOException("Only ZIP archives can be extracted")
        if (!isAllowed(source) || !exists(source) || isDirectory(source)) {
            throw IOException("Archive does not exist or is not accessible")
        }
        if (!isAllowed(parent) || !isDirectory(parent)) throw IOException("Archive parent directory is not accessible")

        val archiveName = fileName(source)
        val destinationName = archiveName.dropLast(4).ifBlank { "Archive" }
        val destination = joinPath(parent, destinationName)
        if (exists(destination)) throw IOException("Extraction folder already exists: $destination")

        val createdPaths = mutableListOf<String>()
        try {
            ensureExtractionDirectory(destination, createdPaths)
            val input = (if (isSafPath(source)) AndroidSafFiles.openInput(source) else FileInputStream(File(source)))
                ?: throw IOException("Could not read archive")
            BufferedInputStream(input).use { buffered ->
                buffered.mark(4)
                val header = ByteArray(4)
                val headerSize = buffered.read(header)
                buffered.reset()
                val isZipHeader = headerSize == 4 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() &&
                    ((header[2] == 3.toByte() && header[3] == 4.toByte()) ||
                        (header[2] == 5.toByte() && header[3] == 6.toByte()))
                if (!isZipHeader) throw IOException("File is not a valid ZIP archive")

                ZipInputStream(buffered).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val entryName = entry.name.replace('\\', '/')
                        if (entryName.startsWith('/') || '\u0000' in entryName) {
                            throw IOException("Archive contains an unsafe path: ${entry.name}")
                        }
                        val segments = entryName.split('/').filter { it.isNotEmpty() && it != "." }
                        if (segments.any { it == ".." }) {
                            throw IOException("Archive contains a path outside its extraction folder: ${entry.name}")
                        }
                        if (segments.isNotEmpty()) {
                            var target = destination
                            segments.dropLast(1).forEach { segment ->
                                target = joinPath(target, segment)
                                ensureExtractionDirectory(target, createdPaths)
                            }
                            target = joinPath(target, segments.last())
                            if (entry.isDirectory || entryName.endsWith('/')) {
                                ensureExtractionDirectory(target, createdPaths)
                            } else {
                                val output = createExtractionOutput(target, createdPaths)
                                    ?: throw IOException("Could not create extracted file: $target")
                                output.use { zip.copyTo(it) }
                            }
                        }
                        zip.closeEntry()
                    }
                }
            }
        } catch (exception: Exception) {
            if (isSafPath(destination)) {
                createdPaths.asReversed().forEach(AndroidSafFiles::deleteDocument)
            } else {
                runCatching { File(destination).deleteRecursively() }
            }
            throw exception
        }
    }

    private fun ensureExtractionDirectory(path: String, createdPaths: MutableList<String>) {
        if (exists(path)) {
            if (!isDirectory(path)) throw IOException("Archive path conflicts with a file: $path")
            return
        }
        val parent = parentPath(path)
        if (!isDirectory(parent)) throw IOException("Could not create extraction folder: $path")
        if (isSafPath(path)) {
            if (AndroidSafFiles.createDocument(parent, fileName(path), "vnd.android.document/directory") == null) {
                throw IOException("Could not create extraction folder: $path")
            }
        } else if (!File(path).mkdir()) {
            throw IOException("Could not create extraction folder: $path")
        }
        createdPaths += path
    }

    private fun createExtractionOutput(path: String, createdPaths: MutableList<String>): OutputStream? {
        if (isSafPath(path)) {
            val document = AndroidSafFiles.createDocument(parentPath(path), fileName(path), mimeType(fileName(path)))
                ?: return null
            createdPaths += path
            return AndroidSafFiles.openOutput(document)
        }
        val file = File(path)
        if (!file.createNewFile()) return null
        createdPaths += path
        return FileOutputStream(file)
    }

    actual fun rename(targets: Map<String, String>): FileOperationResult {
        val normalized = linkedMapOf<String, String>()
        val errors = mutableListOf<String>()
        val destinationKeys = mutableSetOf<String>()
        targets.forEach { (sourceText, destinationText) ->
            val source = normalize(sourceText)
            val destination = normalize(destinationText)
            if (isStorageRoot(source) || !isAllowed(source) || !exists(source)) errors += "Path does not exist or is not accessible: $source"
            if (!isAllowed(parentPath(destination))) errors += "Destination directory is not accessible: ${parentPath(destination)}"
            if (!destinationKeys.add(destination)) errors += "More than one item would be renamed to: $destination"
            if (parentPath(source) != parentPath(destination)) {
                errors += "Rename cannot move an item to another directory: $source"
            }
            if (isSafPath(source) != isSafPath(destination)) errors += "Rename cannot cross storage providers: $source"
            normalized[source] = destination
        }

        val sourceSet = normalized.keys
        normalized.forEach { (source, destination) ->
            if (source != destination && exists(destination) && destination !in sourceSet) {
                errors += "Destination already exists: $destination"
            }
        }
        if (errors.isNotEmpty()) return failed("RENAME", errors)

        val staged = linkedMapOf<String, String>()
        val committed = linkedMapOf<String, String>()
        fun rollback(): List<String> {
            val warnings = mutableListOf<String>()
            committed.toList().asReversed().forEach { (source, destination) ->
                val temporary = uniqueSibling(source, ".katana-rollback")
                if (renamePath(destination, temporary)) {
                    staged[source] = temporary
                } else {
                    warnings += "Could not roll back $destination; the renamed item remains there"
                }
            }
            staged.forEach { (source, temporary) ->
                if (!renamePath(temporary, source)) {
                    warnings += "Could not restore the original name for $source; the item remains at $temporary"
                }
            }
            return warnings
        }

        normalized.forEach { (source, destination) ->
            if (source == destination) return@forEach
            val temporary = uniqueSibling(source, ".katana-rename")
            if (!renamePath(source, temporary)) {
                return failed("RENAME", listOf("Could not safely stage rename: $source"), rollback())
            }
            staged[source] = temporary
        }
        staged.forEach { (source, temporary) ->
            val destination = normalized.getValue(source)
            if (!renamePath(temporary, destination)) {
                return failed("RENAME", listOf("Could not finish rename: $destination"), rollback())
            }
            committed[source] = destination
        }

        return FileOperationResult(
            operation = "RENAME",
            successful = normalized.size,
            pathMappings = normalized,
            affectedDirectories = normalized.keys.mapTo(linkedSetOf(), ::parentPath)
        )
    }

    actual fun createFile(
        parentDirectory: String,
        name: String,
        conflictPolicy: ConflictPolicy
    ): FileOperationResult = createItem(parentDirectory, name, conflictPolicy, directory = false)

    actual fun createDirectory(
        parentDirectory: String,
        name: String,
        conflictPolicy: ConflictPolicy
    ): FileOperationResult = createItem(parentDirectory, name, conflictPolicy, directory = true)

    actual fun restore(
        trashedPath: String,
        originalPath: String,
        conflictPolicy: ConflictPolicy
    ): FileOperationResult {
        val source = normalize(trashedPath)
        val destination = normalize(originalPath)
        if (!isAllowed(source) || !exists(source)) return failed("RESTORE", listOf("Trashed item does not exist: $source"))
        if (!isAllowed(parentPath(destination)) || !isDirectory(parentPath(destination))) {
            return failed("RESTORE", listOf("Restore destination is not accessible: ${parentPath(destination)}"))
        }
        val conflict = exists(destination)
        if (conflict && conflictPolicy == ConflictPolicy.ASK) return failed("RESTORE", listOf("Destination already exists: $destination"))
        if (conflict && conflictPolicy == ConflictPolicy.SKIP) return FileOperationResult(operation = "RESTORE", skipped = 1)
        val outcome = transfer(source, destination, move = true, replaceExisting = conflict)
        if (outcome.error != null) {
            return FileOperationResult(
                operation = "RESTORE",
                failed = 1,
                failures = listOf(FileOperationFailure(source, outcome.error)),
                warnings = outcome.warnings
            )
        }
        sidecar(source).delete()
        return FileOperationResult(
            operation = "RESTORE",
            successful = 1,
            warnings = outcome.warnings,
            pathMappings = mapOf(source to destination),
            affectedDirectories = setOf(parentPath(source), parentPath(destination))
        )
    }

    actual fun listTrash(): TrashListing {
        if (!trashRoot.exists()) return TrashListing()
        return runCatching {
            val items = trashRoot.listFiles().orEmpty()
                .filter { it.name != ".metadata" }
                .map { file ->
                    val metadata = sidecar(file.path).takeIf(File::exists)?.readLines().orEmpty()
                    val originalPath = metadata.getOrNull(1)?.let(::decodePath).orEmpty()
                    TrashedItem(
                        trashedPath = file.absolutePath,
                        originalPath = originalPath,
                        deletedAtMillis = metadata.firstOrNull()?.toLongOrNull() ?: file.lastModified()
                    )
                }
                .sortedByDescending { it.deletedAtMillis }
            TrashListing(items = items)
        }.getOrElse { TrashListing(error = it.message ?: "Could not read app trash") }
    }

    private fun createItem(parentDirectory: String, name: String, policy: ConflictPolicy, directory: Boolean): FileOperationResult {
        val parent = normalize(parentDirectory)
        val safeName = name.trim()
        if (!validName(safeName)) return failed("CREATE", listOf("Name is empty or contains reserved characters"))
        if (!isAllowed(parent) || !isDirectory(parent)) return failed("CREATE", listOf("Parent directory is not accessible: $parent"))
        val target = joinPath(parent, safeName)
        val conflict = exists(target)
        if (conflict && policy == ConflictPolicy.ASK) return failed("CREATE", listOf("Destination already exists: $target"))
        if (conflict && policy == ConflictPolicy.SKIP) return FileOperationResult(operation = "CREATE", skipped = 1)

        val backup = if (conflict) uniqueSibling(target, ".katana-backup") else null
        if (backup != null && !renamePath(target, backup)) return failed("CREATE", listOf("Could not safely stage existing item: $target"))
        if (!createEmptyNode(target, directory, safeName)) {
            val warnings = backup?.let { rollbackBackup(it, target) }.orEmpty()
            return FileOperationResult(
                operation = "CREATE",
                failed = 1,
                failures = listOf(FileOperationFailure(message = "Could not create ${if (directory) "folder" else "file"}: $target")),
                warnings = warnings
            )
        }
        val warnings = if (backup != null && !deletePath(backup)) listOf("Created item but could not remove replaced backup: $backup") else emptyList()
        return FileOperationResult(
            operation = "CREATE",
            successful = 1,
            warnings = warnings,
            pathMappings = mapOf("" to target),
            affectedDirectories = setOf(parent)
        )
    }

    private fun moveToTrash(source: String): TransferOutcome {
        if (!trashRoot.exists() && !trashRoot.mkdirs()) return TransferOutcome("Could not create app trash")
        val timestamp = System.currentTimeMillis()
        val destination = File(trashRoot, "$timestamp-${UUID.randomUUID()}--${fileName(source)}").absolutePath
        val copyOutcome = transfer(source, destination, move = false, replaceExisting = false)
        if (copyOutcome.error != null) return copyOutcome
        try {
            val metadata = sidecar(destination)
            val metadataDirectory = metadata.parentFile ?: return TransferOutcome("Could not create app trash metadata storage")
            if (!metadataDirectory.exists() && !metadataDirectory.mkdirs()) {
                deletePath(destination)
                return TransferOutcome("Could not create app trash metadata storage")
            }
            metadata.writeText("$timestamp\n${encodePath(source)}")
        } catch (error: Exception) {
            deletePath(destination)
            sidecar(destination).delete()
            return TransferOutcome("Could not save restore information for $source: ${error.message}")
        }
        if (!deletePath(source)) {
            val removedCopy = deletePath(destination)
            if (removedCopy) sidecar(destination).delete()
            return TransferOutcome(
                "Could not remove the original after copying it to trash: $source",
                if (removedCopy) emptyList() else listOf("A recoverable copy remains in trash at $destination")
            )
        }
        return TransferOutcome(destination = destination, warnings = copyOutcome.warnings)
    }

    private fun transfer(source: String, destination: String, move: Boolean, replaceExisting: Boolean): TransferOutcome {
        if (!isAllowed(source) || !exists(source)) return TransferOutcome("Source is not accessible: $source")
        if (!isAllowed(parentPath(destination)) || !isDirectory(parentPath(destination))) {
            return TransferOutcome("Destination directory is not accessible: ${parentPath(destination)}")
        }
        if (isDirectory(source) && isSameOrDescendantPath(destination, source)) {
            return TransferOutcome("Cannot transfer a directory into itself")
        }
        val hasConflict = exists(destination)
        if (hasConflict && !replaceExisting) return TransferOutcome("Destination already exists: $destination")

        val staging = uniqueSibling(destination, ".katana-stage")
        if (!copyNode(source, staging)) {
            val warnings = mutableListOf<String>()
            if (!deletePath(staging)) warnings += "Could not remove incomplete staged data at $staging"
            return TransferOutcome("Could not safely copy source to destination: $source", warnings)
        }

        val backup = if (hasConflict) uniqueSibling(destination, ".katana-backup") else null
        if (backup != null && !renamePath(destination, backup)) {
            val warnings = if (!deletePath(staging)) {
                listOf("Could not remove staged data at $staging")
            } else {
                emptyList()
            }
            return TransferOutcome("Could not safely stage the existing destination: $destination", warnings)
        }
        if (!renamePath(staging, destination)) {
            val warnings = mutableListOf<String>()
            if (!deletePath(staging)) warnings += "Could not remove staged data at $staging"
            backup?.let { warnings += rollbackBackup(it, destination) }
            return TransferOutcome("Could not install staged destination: $destination", warnings)
        }
        if (move && !deletePath(source)) {
            val warnings = mutableListOf<String>()
            if (!deletePath(destination)) warnings += "The copied destination remains at $destination"
            backup?.let { warnings += rollbackBackup(it, destination) }
            return TransferOutcome(
                "Destination was copied, but the source could not be removed: $source",
                warnings
            )
        }
        val warnings = if (backup != null && !deletePath(backup)) {
            listOf("Operation succeeded, but replaced backup could not be removed: $backup")
        } else emptyList()
        return TransferOutcome(destination = destination, warnings = warnings)
    }

    private fun copyNode(source: String, destination: String): Boolean {
        if (isDirectory(source)) {
            if (!createEmptyNode(destination, directory = true, name = fileName(destination))) return false
            val children = if (isSafPath(source)) {
                AndroidSafFiles.listChildren(source).map { AndroidSafFiles.childPath(source, it.name) }
            } else {
                File(source).listFiles()?.map(File::getAbsolutePath) ?: return false
            }
            return children.all { child -> copyNode(child, joinPath(destination, fileName(child))) }
        }
        if (!createEmptyNode(destination, directory = false, name = fileName(source))) return false
        val input = openInput(source) ?: run { deletePath(destination); return false }
        val output = openOutput(destination) ?: run { input.close(); deletePath(destination); return false }
        return try {
            input.use { from -> output.use { to -> from.copyTo(to) } }
            true
        } catch (_: Exception) {
            deletePath(destination)
            false
        }
    }

    private fun createEmptyNode(path: String, directory: Boolean, name: String): Boolean {
        val parent = parentPath(path)
        if (parent.isEmpty() || !isAllowed(parent) || !isDirectory(parent)) return false
        if (isSafPath(path)) {
            val mimeType = if (directory) "vnd.android.document/directory" else mimeType(name)
            return AndroidSafFiles.createDocument(parent, fileName(path), mimeType) != null
        }
        val target = File(path)
        if (!isAllowed(path) || target.exists()) return false
        return runCatching { if (directory) target.mkdir() else target.createNewFile() }.getOrDefault(false)
    }

    private fun openInput(path: String) = if (isSafPath(path)) {
        AndroidSafFiles.openInput(path)
    } else {
        runCatching { FileInputStream(File(path)) }.getOrNull()
    }

    private fun openOutput(path: String) = if (isSafPath(path)) {
        AndroidSafFiles.documentUri(path)?.let(AndroidSafFiles::openOutput)
    } else {
        runCatching { FileOutputStream(File(path)) }.getOrNull()
    }

    private fun deletePath(path: String): Boolean =
        if (isSafPath(path)) AndroidSafFiles.deleteDocument(path)
        else runCatching { File(path).deleteRecursively() }.getOrDefault(false)

    private fun renamePath(source: String, destination: String): Boolean {
        if (parentPath(source) != parentPath(destination)) return false
        if (isSafPath(source) != isSafPath(destination)) return false
        return if (isSafPath(source)) {
            AndroidSafFiles.renameDocument(source, fileName(destination)) != null
        } else {
            runCatching { File(source).renameTo(File(destination)) }.getOrDefault(false)
        }
    }

    private fun rollbackBackup(backup: String, originalPath: String): List<String> =
        if (renamePath(backup, originalPath)) emptyList()
        else listOf("Could not restore the replaced item; its backup is preserved at $backup")

    private fun exists(path: String): Boolean =
        if (isSafPath(path)) AndroidSafFiles.documentUri(path) != null
        else runCatching { File(path).exists() }.getOrDefault(false)

    private fun isDirectory(path: String): Boolean = fileSystem.isDirectory(path)

    private fun isAllowed(path: String): Boolean {
        if (isSafPath(path)) return AndroidSafFiles.documentUri(path) != null
        return AndroidSafFiles.isPrivatePath(path)
    }

    private fun normalize(path: String): String = if (isSafPath(path)) path.trimEnd('/') else {
        runCatching { File(path).canonicalPath }.getOrDefault(path)
    }

    private fun uniqueCopyDestination(
        path: String,
        plannedDestinations: MutableSet<String>
    ): String {
        val parent = parentPath(path)
        val uniqueName = nextAvailableCopyName(fileName(path)) { candidateName ->
            val candidate = joinPath(parent, candidateName)
            exists(candidate) || normalize(candidate) in plannedDestinations
        }
        val uniqueDestination = joinPath(parent, uniqueName)
        plannedDestinations += normalize(uniqueDestination)
        return uniqueDestination
    }

    private fun uniqueSibling(path: String, marker: String): String =
        joinPath(parentPath(path), "$marker-${UUID.randomUUID()}")

    private fun validName(name: String): Boolean = name.isNotBlank() && name != "." && name != ".." &&
        name.none { it == '/' || it == '\\' || it == '\u0000' }

    private fun isSafPath(path: String): Boolean = AndroidSafFiles.isSafPath(path)

    private fun isStorageRoot(path: String): Boolean {
        if (!isSafPath(path)) return samePath(path, AndroidSafFiles.appFilesDirectory())
        return AndroidSafFiles.isSafRoot(path)
    }

    private fun parentPath(path: String): String = getParentPath(path)

    private fun fileName(path: String): String = getFileName(path)

    private fun joinPath(parent: String, name: String): String = when {
        parent.isEmpty() -> name
        parent.endsWith('/') -> "$parent$name"
        else -> "$parent/$name"
    }

    private fun samePath(first: String, second: String): Boolean = normalize(first) == normalize(second)

    private fun mimeType(name: String): String =
        name.substringAfterLast('.', "").takeIf(String::isNotBlank)
            ?.let(MimeTypeMap.getSingleton()::getMimeTypeFromExtension)
            ?: "application/octet-stream"

    private fun sidecar(path: String): File {
        val trashEntryKey = fileName(path).substringBefore("--")
        return File(File(trashRoot, ".metadata"), "$trashEntryKey.meta")
    }

    private fun encodePath(path: String): String = Base64.encodeToString(
        path.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )

    private fun decodePath(value: String): String? = runCatching {
        String(Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
    }.getOrNull()

    private fun failed(operation: String, errors: List<String>, warnings: List<String> = emptyList()) = FileOperationResult(
        operation = operation,
        failed = errors.size.coerceAtLeast(1),
        failures = errors.map { FileOperationFailure(message = it) },
        warnings = warnings
    )

    private data class TransferOutcome(
        val error: String? = null,
        val warnings: List<String> = emptyList(),
        val destination: String? = null
    )
}
