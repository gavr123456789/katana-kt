package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.utils.FileTypeRegistry
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import java.util.zip.ZipFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.nio.file.StandardOpenOption

actual class FileOperationService actual constructor(trashDirectory: String?) {
    actual val supportsArchiveExtraction: Boolean get() = true
    actual val supportsArchiveCreation: Boolean get() = true

    // macos uses system trash by default tests can pass private folder
    private val usesSystemTrash = trashDirectory == null && isMacos()
    private val trashRoot: Path = normalize(
        trashDirectory ?: if (usesSystemTrash) {
            Paths.get(System.getProperty("user.home"), ".Trash").toString()
        } else {
            Paths.get(System.getProperty("user.home"), ".katana", "trash").toString()
        }
    )
    private val metadataRoot: Path =
        if (usesSystemTrash) Paths.get(System.getProperty("user.home"), ".katana", "trash") else trashRoot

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

        if (operation != FileOperation.DELETE && (destination == null || !Files.isDirectory(destination))) {
            validationErrors += "Destination directory does not exist: ${destinationDirectory.orEmpty()}"
        }

        topLevelPaths(sources).forEach { source ->
            if (!exists(source)) {
                steps += FileOperationStep(
                    source = source.toString(),
                    skipReason = "Path does not exist: $source",
                    isFailure = true
                )
                return@forEach
            }

            if (operation == FileOperation.DELETE) {
                steps += FileOperationStep(source = source.toString())
                return@forEach
            }

            if (destination == null) return@forEach
            var target = destination.resolve(source.fileName).normalize()
            if (samePath(source.parent, destination)) {
                if (operation == FileOperation.COPY) {
                    target = uniqueCopyDestination(target, plannedCopyDestinations)
                } else {
                    steps += FileOperationStep(
                        source = source.toString(),
                        destination = target.toString(),
                        skipReason = "Already in destination: ${source.fileName}",
                        isFailure = true
                    )
                    return@forEach
                }
            }
            if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS) && isSameOrDescendant(target, source)) {
                steps += FileOperationStep(
                    source = source.toString(),
                    destination = target.toString(),
                    skipReason = "Cannot ${operation.name.lowercase()} a directory into itself",
                    isFailure = true
                )
                return@forEach
            }

            val conflict = exists(target)
            if (conflict) conflicts += target.toString()
            steps += FileOperationStep(
                source = source.toString(),
                destination = target.toString(),
                conflict = conflict,
                skipReason = if (conflict && conflictPolicy == ConflictPolicy.SKIP) {
                    "Destination already exists: $target"
                } else {
                    null
                }
            )
        }

        return FileOperationPlan(
            operation = operation,
            destinationDirectory = destination?.toString(),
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
        if (plan.validationErrors.isNotEmpty()) {
            return failedResult(plan.operation.name, plan.validationErrors)
        }
        if (plan.conflicts.isNotEmpty() && plan.conflictPolicy == ConflictPolicy.ASK) {
            return failedResult(plan.operation.name, listOf("Name conflicts require a resolution policy"))
        }

        var successful = 0
        var failed = 0
        var skipped = 0
        val failures = mutableListOf<FileOperationFailure>()
        val warnings = mutableListOf<String>()
        val mappings = linkedMapOf<String, String>()
        val affectedDirectories = linkedSetOf<String>()

        val totalSteps = plan.steps.size
        plan.steps.forEachIndexed { stepIndex, step ->
            if (stepIndex > 0) {
                onProgress(FileOperationProgress(stepIndex, totalSteps))
            }
            val source = normalize(step.source)
            source.parent?.let { affectedDirectories += it.toString() }
            step.destination?.let(::normalize)?.parent?.let { affectedDirectories += it.toString() }

            if (step.conflict && plan.conflictPolicy == ConflictPolicy.SKIP) {
                skipped++
                return@forEachIndexed
            }

            if (step.skipReason != null) {
                if (step.isFailure) {
                    failed++
                    failures += FileOperationFailure(step.source, step.skipReason)
                } else {
                    skipped++
                }
                return@forEachIndexed
            }

            val outcome = when (plan.operation) {
                FileOperation.DELETE -> moveToTrash(source)
                FileOperation.COPY -> transfer(
                    source = source,
                    destination = normalize(requireNotNull(step.destination)),
                    move = false,
                    replaceExisting = step.conflict && plan.conflictPolicy == ConflictPolicy.REPLACE
                )
                FileOperation.MOVE -> transfer(
                    source = source,
                    destination = normalize(requireNotNull(step.destination)),
                    move = true,
                    replaceExisting = step.conflict && plan.conflictPolicy == ConflictPolicy.REPLACE
                )
            }

            if (outcome.error == null) {
                successful++
                warnings += outcome.warnings
                outcome.destination?.let { mappings[source.toString()] = it.toString() }
            } else {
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
            affectedDirectories = affectedDirectories
        )
    }

    actual fun extractArchives(sources: List<String>): FileOperationResult {
        var successful = 0
        val failures = mutableListOf<FileOperationFailure>()
        val warnings = mutableListOf<String>()
        val affectedDirectories = linkedSetOf<String>()

        sources.distinct().forEach { sourceText ->
            val source = normalize(sourceText)
            val parent = source.parent
            if (parent != null) affectedDirectories += parent.toString()
            if (!FileTypeRegistry.isExtractableArchive(source.fileName.toString())) {
                failures += FileOperationFailure(sourceText, "Only ZIP archives can be extracted")
                return@forEach
            }
            if (!Files.isRegularFile(source)) {
                failures += FileOperationFailure(sourceText, "Archive does not exist or is not a regular file")
                return@forEach
            }
            if (parent == null) {
                failures += FileOperationFailure(sourceText, "Archive has no parent directory")
                return@forEach
            }

            val archiveName = source.fileName.toString()
            val destinationName = archiveName.dropLast(4).ifBlank { "Archive" }
            val destination = parent.resolve(destinationName)
            val topLevelNames = runCatching {
                ZipFile(source.toFile()).use { zipFile ->
                    val names = mutableSetOf<String>()
                    val entries = zipFile.entries()
                    while (entries.hasMoreElements()) {
                        val entryName = entries.nextElement().name.replace('\\', '/')
                        val firstSegment = entryName.split('/').firstOrNull { it.isNotEmpty() }
                        if (firstSegment != null) names += firstSegment
                    }
                    names
                }
            }.getOrNull()
            if (topLevelNames == null) {
                failures += FileOperationFailure(sourceText, "Could not read archive")
                return@forEach
            }
            val extractionTarget = if (topLevelNames.size == 1) {
                parent.resolve(topLevelNames.single())
            } else {
                destination
            }
            if (exists(extractionTarget)) {
                failures += FileOperationFailure(sourceText, "Extraction target already exists: $extractionTarget")
                return@forEach
            }
            val staging = uniqueSibling(destination, ".katana-extract")
            try {
                Files.createDirectory(staging)
                ZipFile(source.toFile()).use { zipFile ->
                    val entries = zipFile.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        val entryName = entry.name.replace('\\', '/')
                        if (entryName.startsWith('/') || '\u0000' in entryName) {
                            throw IOException("Archive contains an unsafe path: ${entry.name}")
                        }
                        val segments = entryName.split('/').filter { it.isNotEmpty() && it != "." }
                        if (segments.any { it == ".." }) {
                            throw IOException("Archive contains a path outside its extraction folder: ${entry.name}")
                        }
                        if (segments.isEmpty()) continue
                        val target = staging.resolve(segments.joinToString("/")).normalize()
                        if (!target.startsWith(staging)) {
                            throw IOException("Archive contains a path outside its extraction folder: ${entry.name}")
                        }
                        if (entry.isDirectory || entryName.endsWith('/')) {
                            Files.createDirectories(target)
                        } else {
                            Files.createDirectories(requireNotNull(target.parent))
                            zipFile.getInputStream(entry).use { input ->
                                Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { output ->
                                    input.copyTo(output)
                                }
                            }
                        }
                    }
                }
                val extractedItems = Files.list(staging).use { items -> items.toList() }
                if (extractedItems.size == 1) {
                    Files.move(extractedItems.single(), extractionTarget)
                    Files.deleteIfExists(staging)
                } else {
                    Files.move(staging, destination)
                }
                successful++
            } catch (exception: Exception) {
                runCatching { deletePermanently(staging) }
                    .onFailure { warnings += "Could not remove temporary extraction data at $staging" }
                failures += FileOperationFailure(
                    sourceText,
                    "Could not extract archive: ${exception.message ?: exception::class.simpleName}"
                )
            }
        }

        return FileOperationResult(
            operation = "EXTRACT",
            successful = successful,
            failed = failures.size,
            failures = failures,
            warnings = warnings,
            affectedDirectories = affectedDirectories
        )
    }

    actual fun createArchive(sources: List<String>, destinationDirectory: String): FileOperationResult {
        val destination = normalize(destinationDirectory)
        val archiveSources = topLevelPaths(sources)
        if (archiveSources.isEmpty()) {
            return FileOperationResult(
                operation = "ARCHIVE",
                failed = 1,
                failures = listOf(FileOperationFailure(message = "No files were selected"))
            )
        }
        if (!Files.isDirectory(destination)) {
            return FileOperationResult(
                operation = "ARCHIVE",
                failed = 1,
                failures = listOf(FileOperationFailure(message = "Destination directory does not exist: $destination"))
            )
        }

        for (source in archiveSources) {
            if (!exists(source)) {
                return FileOperationResult(
                    operation = "ARCHIVE",
                    failed = 1,
                    failures = listOf(FileOperationFailure(source.toString(), "Path does not exist: $source"))
                )
            }
            if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS) && destination.startsWith(source)) {
                return FileOperationResult(
                    operation = "ARCHIVE",
                    failed = 1,
                    failures = listOf(FileOperationFailure(source.toString(), "Destination is inside a selected folder"))
                )
            }
        }

        val initialName = archiveFileName(archiveSources)
        val archiveName = if (Files.exists(destination.resolve(initialName))) {
            nextAvailableCopyName(initialName) { Files.exists(destination.resolve(it)) }
        } else {
            initialName
        }
        val archivePath = destination.resolve(archiveName)
        val temporaryPath = try {
            Files.createTempFile(destination, ".katana-archive-", ".tmp")
        } catch (exception: Exception) {
            return FileOperationResult(
                operation = "ARCHIVE",
                failed = 1,
                failures = listOf(FileOperationFailure(message = "Could not create archive: ${exception.message ?: exception::class.simpleName}"))
            )
        }

        return try {
            ZipOutputStream(Files.newOutputStream(temporaryPath)).use { zip ->
                val usedRootNames = mutableSetOf<String>()
                archiveSources.forEach { source ->
                    val originalName = safeArchiveName(source.fileName?.toString() ?: "Archive")
                    val rootName = if (originalName in usedRootNames) {
                        nextAvailableCopyName(originalName) { it in usedRootNames }
                    } else {
                        originalName
                    }
                    usedRootNames += rootName
                    addArchivePath(source, rootName, zip)
                }
            }
            Files.move(temporaryPath, archivePath)
            FileOperationResult(
                operation = "ARCHIVE",
                successful = archiveSources.size,
                affectedDirectories = setOf(destination.toString()),
                pathMappings = mapOf("" to archivePath.toString())
            )
        } catch (exception: Exception) {
            val cleanupWarning = runCatching { Files.deleteIfExists(temporaryPath) }
                .exceptionOrNull()
            FileOperationResult(
                operation = "ARCHIVE",
                failed = 1,
                failures = listOf(
                    FileOperationFailure(
                        message = "Could not create archive: ${exception.message ?: exception::class.simpleName}"
                    )
                ),
                warnings = listOfNotNull(
                    cleanupWarning?.let { "Could not remove temporary archive data at $temporaryPath" }
                )
            )
        }
    }

    private fun archiveFileName(sources: List<Path>): String {
        if (sources.size != 1) return "Archive.zip"
        val name = sources.single().fileName?.toString() ?: "Archive"
        val extensionStart = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        return "${name.substring(0, extensionStart)}.zip"
    }

    private fun safeArchiveName(name: String): String = name.replace('\\', '_').ifBlank { "Archive" }

    private fun addArchivePath(source: Path, entryName: String, zip: ZipOutputStream) {
        if (Files.isSymbolicLink(source)) throw IOException("Symbolic links cannot be archived: $source")
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
                throw IOException("Only regular files and folders can be archived: $source")
            }
            zip.putNextEntry(ZipEntry(entryName))
            Files.newInputStream(source).use { it.copyTo(zip) }
            zip.closeEntry()
            return
        }

        zip.putNextEntry(ZipEntry("$entryName/"))
        zip.closeEntry()
        Files.walkFileTree(source, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(directory: Path, attributes: BasicFileAttributes): FileVisitResult {
                if (directory != source) {
                    val relativePath = source.relativize(directory).joinToString("/") { it.toString().replace('\\', '_') }
                    zip.putNextEntry(ZipEntry("$entryName/$relativePath/"))
                    zip.closeEntry()
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                if (Files.isSymbolicLink(file)) throw IOException("Symbolic links cannot be archived: $file")
                if (!attributes.isRegularFile) {
                    throw IOException("Only regular files and folders can be archived: $file")
                }
                val relativePath = source.relativize(file).joinToString("/") { it.toString().replace('\\', '_') }
                zip.putNextEntry(ZipEntry("$entryName/$relativePath"))
                Files.newInputStream(file).use { it.copyTo(zip) }
                zip.closeEntry()
                return FileVisitResult.CONTINUE
            }
        })
    }

    actual fun rename(targets: Map<String, String>): FileOperationResult {
        val normalizedTargets = linkedMapOf<Path, Path>()
        val validationErrors = mutableListOf<String>()
        val destinationKeys = mutableSetOf<String>()

        targets.forEach { (sourceText, destinationText) ->
            val source = normalize(sourceText)
            val destination = normalize(destinationText)
            if (!exists(source)) validationErrors += "Path does not exist: $source"
            if (!destinationKeys.add(comparisonKey(destination))) {
                validationErrors += "More than one item would be renamed to: $destination"
            }
            normalizedTargets[source] = destination
        }

        val sourceKeys = normalizedTargets.keys.mapTo(mutableSetOf(), ::comparisonKey)
        normalizedTargets.forEach { (source, destination) ->
            if (source.toString() != destination.toString() &&
                exists(destination) && comparisonKey(destination) !in sourceKeys
            ) {
                validationErrors += "Destination already exists: $destination"
            }
            if (source.parent != destination.parent) {
                validationErrors += "Rename cannot move an item to another directory: $source"
            }
        }
        if (validationErrors.isNotEmpty()) return failedResult("RENAME", validationErrors)

        val staged = linkedMapOf<Path, Path>()
        val committed = linkedMapOf<Path, Path>()
        try {
            normalizedTargets.forEach { (source, destination) ->
                if (source.toString() == destination.toString()) return@forEach
                val temporary = uniqueSibling(source, ".katana-rename")
                movePath(source, temporary)
                staged[source] = temporary
            }
            staged.forEach { (source, temporary) ->
                val destination = requireNotNull(normalizedTargets[source])
                movePath(temporary, destination)
                committed[source] = destination
            }
        } catch (error: Exception) {
            val rollbackWarnings = rollbackRenames(staged, committed)
            return FileOperationResult(
                operation = "RENAME",
                failed = targets.size.coerceAtLeast(1),
                failures = listOf(FileOperationFailure(message = error.message ?: "Rename failed")),
                warnings = rollbackWarnings
            )
        }

        val mappings = normalizedTargets.mapKeys { it.key.toString() }.mapValues { it.value.toString() }
        return FileOperationResult(
            operation = "RENAME",
            successful = normalizedTargets.size,
            pathMappings = mappings,
            affectedDirectories = normalizedTargets.keys.mapNotNullTo(linkedSetOf()) { it.parent?.toString() }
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
        if (!exists(source)) return failedResult("RESTORE", listOf("Trashed item does not exist: $source"))
        destination.parent?.let { Files.createDirectories(it) }
        val hasConflict = exists(destination)
        if (hasConflict && conflictPolicy == ConflictPolicy.ASK) {
            return failedResult("RESTORE", listOf("Destination already exists: $destination"))
        }
        if (hasConflict && conflictPolicy == ConflictPolicy.SKIP) {
            return FileOperationResult(operation = "RESTORE", skipped = 1)
        }

        val outcome = transfer(source, destination, move = true, replaceExisting = hasConflict)
        if (outcome.error != null) return failedResult("RESTORE", listOf(outcome.error))
        runCatching { Files.deleteIfExists(originSidecar(source)) }
        return FileOperationResult(
            operation = "RESTORE",
            successful = 1,
            warnings = outcome.warnings,
            pathMappings = mapOf(source.toString() to destination.toString()),
            affectedDirectories = setOfNotNull(source.parent?.toString(), destination.parent?.toString())
        )
    }

    actual fun listTrash(): TrashListing {
        val roots = mutableListOf(trashRoot)
        if (usesSystemTrash && metadataRoot != trashRoot) roots.add(metadataRoot)
        val visibleRoots = roots.filter { Files.exists(it) }
        if (visibleRoots.isEmpty()) return TrashListing()
        return try {
            val items = visibleRoots.asSequence()
                .flatMap { root ->
                    Files.list(root).use { paths -> paths.toList().asSequence() }
                }
                .distinct()
                .mapNotNull { path ->
                    val metadata = originSidecar(path)
                    if (!Files.isRegularFile(metadata)) {
                        null
                    } else {
                        val originalPath = Files.readString(metadata).trim()
                        if (originalPath.isEmpty()) {
                            null
                        } else {
                            TrashedItem(
                                trashedPath = path.toString(),
                                originalPath = originalPath,
                                deletedAtMillis = Files.getLastModifiedTime(path).toMillis()
                            )
                        }
                    }
                }
                .sortedWith(Comparator.comparingLong<TrashedItem> { it.deletedAtMillis }.reversed())
                .toList()
            TrashListing(items = items)
        } catch (error: Exception) {
            TrashListing(error = error.message ?: "Could not read app trash")
        }
    }

    private fun createItem(
        parentDirectory: String,
        name: String,
        conflictPolicy: ConflictPolicy,
        directory: Boolean
    ): FileOperationResult {
        val nameError = validateName(name)
        if (nameError != null) return failedResult("CREATE", listOf(nameError))
        val parent = normalize(parentDirectory)
        if (!Files.isDirectory(parent)) return failedResult("CREATE", listOf("Parent directory does not exist: $parent"))
        val destination = parent.resolve(name).normalize()
        val conflict = exists(destination)
        if (conflict && conflictPolicy == ConflictPolicy.ASK) {
            return failedResult("CREATE", listOf("Destination already exists: $destination"))
        }
        if (conflict && conflictPolicy == ConflictPolicy.SKIP) {
            return FileOperationResult(operation = "CREATE", skipped = 1)
        }

        val staging = uniqueSibling(destination, ".katana-create")
        return try {
            if (directory) Files.createDirectory(staging) else Files.createFile(staging)
            val outcome = publishStaging(staging, destination, replaceExisting = conflict)
            if (outcome.error == null) {
                FileOperationResult(
                    operation = "CREATE",
                    successful = 1,
                    warnings = outcome.warnings,
                    pathMappings = mapOf("" to destination.toString()),
                    affectedDirectories = setOf(parent.toString())
                )
            } else {
                FileOperationResult(
                    operation = "CREATE",
                    failed = 1,
                    failures = listOf(FileOperationFailure(message = outcome.error)),
                    warnings = outcome.warnings
                )
            }
        } catch (error: Exception) {
            val cleanupWarning = runCatching { deletePermanently(staging) }
                .exceptionOrNull()
            FileOperationResult(
                operation = "CREATE",
                failed = 1,
                failures = listOf(
                    FileOperationFailure(message = error.message ?: "Could not create $destination")
                ),
                warnings = listOfNotNull(
                    cleanupWarning?.let { "Could not remove temporary creation data at $staging" }
                )
            )
        }
    }

    private fun moveToTrash(source: Path): TransferOutcome {
        return try {
            Files.createDirectories(trashRoot)
            Files.createDirectories(metadataRoot)
            val safeName = source.fileName.toString().replace("/", "_").replace("\\", "_")
            val destination = trashRoot.resolve(
                nextAvailableCopyName(safeName) { candidate ->
                    exists(trashRoot.resolve(candidate)) ||
                        Files.exists(originSidecar(trashRoot.resolve(candidate)))
                }
            )
            val outcome = transfer(source, destination, move = true, replaceExisting = false)
            if (outcome.error != null && usesSystemTrash) {
                return moveToFinderTrash(source)
            }
            if (outcome.error != null) return outcome
            try {
                Files.writeString(originSidecar(destination), source.toString())
            } catch (error: Exception) {
                val rollback = transfer(destination, source, move = true, replaceExisting = false)
                return if (rollback.error == null) {
                    TransferOutcome(error = "Could not record trash metadata; deletion was rolled back")
                } else {
                    TransferOutcome(
                        destination = destination,
                        error = "Could not record trash metadata and rollback failed: ${rollback.error}"
                    )
                }
            }
            TransferOutcome(destination = destination, warnings = outcome.warnings)
        } catch (error: Exception) {
            TransferOutcome(error = error.message ?: "Could not move $source to trash")
        }
    }

    private fun moveToFinderTrash(source: Path): TransferOutcome {
        return try {
            Files.createDirectories(metadataRoot)
            val escaped = source.toString().replace("\\", "\\\\").replace("\"", "\\\"")
            val script = """
                tell application "Finder"
                    set movedItem to delete POSIX file "$escaped"
                    get POSIX path of (movedItem as alias)
                end tell
            """.trimIndent()
            val process = ProcessBuilder("/usr/bin/osascript", "-e", script)
                .redirectErrorStream(true)
                .start()
            val output = String(process.inputStream.readAllBytes()).trim()
            val finished = process.waitFor()
            val destination = output.takeIf { finished == 0 && it.startsWith("/") }
                ?.let(::normalize)
                ?.takeIf { exists(it) }
                ?: return TransferOutcome(error = output.ifEmpty { "Could not move $source to Finder trash" })

            try {
                Files.writeString(originSidecar(destination), source.toString())
            } catch (error: Exception) {
                return TransferOutcome(error = "Could not record trash metadata for $source")
            }
            TransferOutcome(destination = destination)
        } catch (error: Exception) {
            TransferOutcome(error = error.message ?: "Could not move $source to Finder trash")
        }
    }

    private fun transfer(
        source: Path,
        destination: Path,
        move: Boolean,
        replaceExisting: Boolean
    ): TransferOutcome {
        if (!exists(source)) return TransferOutcome(error = "Path does not exist: $source")
        val parent = destination.parent ?: return TransferOutcome(error = "Destination has no parent: $destination")
        if (!Files.isDirectory(parent)) return TransferOutcome(error = "Destination directory does not exist: $parent")
        if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS) && isSameOrDescendant(destination, source)) {
            return TransferOutcome(error = "Cannot move or copy a directory into itself")
        }

        val staging = uniqueSibling(destination, ".katana-stage")
        try {
            copyPath(source, staging)
            if (manifest(source) != manifest(staging)) {
                deletePermanently(staging)
                return TransferOutcome(error = "Copy verification failed for $source")
            }

            val publish = publishStaging(staging, destination, replaceExisting)
            if (publish.error != null) {
                val rollbackWarnings = rollbackStaging(source, staging, sourceWasMoved = false)
                return publish.copy(warnings = publish.warnings + rollbackWarnings)
            }

            val warnings = publish.warnings.toMutableList()
            if (move) {
                try {
                    deletePermanently(source)
                } catch (error: Exception) {
                    // source stays so remove the published copy to avoid duplicates
                    val cleanupWarnings = cleanupTemporaryPath(destination)
                    return TransferOutcome(
                        error = error.message ?: "Could not remove source after publishing: $source",
                        warnings = warnings + cleanupWarnings
                    )
                }
            }
            return TransferOutcome(destination = destination, warnings = warnings)
        } catch (error: Exception) {
            val rollbackWarnings = rollbackStaging(source, staging, sourceWasMoved = false)
            return TransferOutcome(
                error = error.message ?: "Operation failed for $source",
                warnings = rollbackWarnings
            )
        }
    }

    private fun publishStaging(staging: Path, destination: Path, replaceExisting: Boolean): TransferOutcome {
        var backup: Path? = null
        try {
            if (exists(destination)) {
                if (!replaceExisting) {
                    val cleanupWarnings = cleanupTemporaryPath(staging)
                    return TransferOutcome(
                        error = "Destination already exists: $destination",
                        warnings = cleanupWarnings
                    )
                }
                backup = uniqueSibling(destination, ".katana-backup")
                movePath(destination, backup)
            }
            movePath(staging, destination)
        } catch (error: Exception) {
            val warnings = mutableListOf<String>()
            if (backup != null && exists(backup)) {
                runCatching { movePath(backup, destination) }
                    .onFailure { warnings += "Could not restore backup at $backup" }
            }
            warnings += cleanupTemporaryPath(staging)
            return TransferOutcome(
                error = error.message ?: "Could not publish $destination",
                warnings = warnings
            )
        }

        if (backup == null) return TransferOutcome(destination = destination)
        return try {
            deletePermanently(backup)
            TransferOutcome(destination = destination)
        } catch (_: Exception) {
            TransferOutcome(
                destination = destination,
                warnings = listOf("Operation succeeded, but backup cleanup failed: $backup")
            )
        }
    }

    private fun rollbackStaging(source: Path, staging: Path, sourceWasMoved: Boolean): List<String> {
        if (!exists(staging)) return emptyList()
        return if (sourceWasMoved) {
            runCatching { movePath(staging, source) }
                .exceptionOrNull()
                ?.let { listOf("Could not restore staged data at $staging") }
                .orEmpty()
        } else {
            cleanupTemporaryPath(staging)
        }
    }

    private fun cleanupTemporaryPath(path: Path): List<String> {
        if (!exists(path)) return emptyList()
        return runCatching { deletePermanently(path) }
            .exceptionOrNull()
            ?.let { listOf("Could not remove temporary data at $path") }
            .orEmpty()
    }

    private fun rollbackRenames(staged: Map<Path, Path>, committed: Map<Path, Path>): List<String> {
        val warnings = mutableListOf<String>()
        committed.forEach { (source, destination) ->
            val temporary = staged[source] ?: return@forEach
            runCatching { movePath(destination, temporary) }
                .onFailure { warnings += "Cannot uncommit $destination: ${it.message}" }
        }
        staged.forEach { (source, temporary) ->
            if (exists(temporary)) {
                runCatching { movePath(temporary, source) }
                    .onFailure { warnings += "Cannot restore $source: ${it.message}" }
            }
        }
        return warnings
    }

    private fun copyPath(source: Path, destination: Path) {
        if (Files.isSymbolicLink(source)) {
            Files.createSymbolicLink(destination, Files.readSymbolicLink(source))
            return
        }
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
            copyFileWithMetadataFallback(source, destination)
            return
        }
        Files.walkFileTree(source, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                val target = destination.resolve(source.relativize(dir))
                Files.createDirectory(target)
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                val target = destination.resolve(source.relativize(file))
                if (Files.isSymbolicLink(file)) {
                    Files.createSymbolicLink(target, Files.readSymbolicLink(file))
                } else if (!isAppleDoubleName(file)) {
                    copyFileWithMetadataFallback(file, target)
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, error: IOException): FileVisitResult {
                // fake sidecar entries can fail even a plain stat
                if (error is NoSuchFileException || isAppleDoubleName(file)) return FileVisitResult.SKIP_SUBTREE
                return super.visitFileFailed(file, error)
            }
        })
    }

    // some disks reject extra metadata like extended attributes
    // so copy again with file content only and keep the operation alive
    private fun copyFileWithMetadataFallback(source: Path, destination: Path) {
        try {
            Files.copy(source, destination, StandardCopyOption.COPY_ATTRIBUTES)
            return
        } catch (error: IOException) {
            runCatching { Files.deleteIfExists(destination) }
        }
        Files.copy(source, destination)
    }

    // macos sidecar files with extra metadata
    // some disks fake them and their entries vanish on their own
    private fun isAppleDoubleName(path: Path): Boolean {
        return path.fileName.toString().startsWith("._")
    }

    private fun deletePermanently(path: Path) {
        if (!exists(path)) return
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            Files.delete(path)
            return
        }
        Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                try {
                    Files.delete(file)
                } catch (error: IOException) {
                    // entry already gone or a fake sidecar that cannot be touched
                    if (error !is NoSuchFileException && !isAppleDoubleName(file)) throw error
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, error: IOException): FileVisitResult {
                // fake sidecar entries can fail even a plain stat
                if (error is NoSuchFileException || isAppleDoubleName(file)) return FileVisitResult.SKIP_SUBTREE
                return super.visitFileFailed(file, error)
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                if (exc != null) throw exc
                Files.delete(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    private fun manifest(path: Path): Map<String, String> {
        val result = sortedMapOf<String, String>()
        if (Files.isSymbolicLink(path)) {
            result[""] = "link:${Files.readSymbolicLink(path)}"
            return result
        }
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            result[""] = "file:${Files.size(path)}"
            return result
        }
        Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (dir != path && isAppleDoubleName(dir)) return FileVisitResult.SKIP_SUBTREE
                if (dir != path) result[path.relativize(dir).toString()] = "directory"
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (isAppleDoubleName(file)) return FileVisitResult.CONTINUE
                val relative = path.relativize(file).toString()
                result[relative] = when {
                    Files.isSymbolicLink(file) -> "link:${Files.readSymbolicLink(file)}"
                    else -> "file:${attrs.size()}"
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, error: IOException): FileVisitResult {
                // fake sidecar entries can fail even a plain stat
                if (error is NoSuchFileException || isAppleDoubleName(file)) return FileVisitResult.CONTINUE
                throw error
            }
        })
        return result
    }

    private fun movePath(source: Path, destination: Path) {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, destination)
        }
    }

    private fun topLevelPaths(paths: List<String>): List<Path> {
        val seen = mutableSetOf<String>()
        val normalized = paths.map(::normalize)
            .filter { seen.add(comparisonKey(it)) }
            .sortedBy { it.nameCount }
        return normalized.filter { candidate ->
            normalized.none { possibleParent ->
                possibleParent != candidate &&
                    possibleParent.nameCount < candidate.nameCount &&
                    Files.isDirectory(possibleParent, LinkOption.NOFOLLOW_LINKS) &&
                    isSameOrDescendant(candidate, possibleParent)
            }
        }
    }

    private fun uniqueCopyDestination(
        destination: Path,
        plannedDestinations: MutableSet<String>
    ): Path {
        val parent = requireNotNull(destination.parent)
        val fileName = destination.fileName.toString()
        val uniqueName = nextAvailableCopyName(fileName) { candidateName ->
            val candidate = parent.resolve(candidateName)
            exists(candidate) || comparisonKey(candidate) in plannedDestinations
        }
        val uniqueDestination = parent.resolve(uniqueName)
        plannedDestinations += comparisonKey(uniqueDestination)
        return uniqueDestination
    }

    private fun uniqueSibling(path: Path, prefix: String): Path {
        val parent = requireNotNull(path.parent) { "Path has no parent: $path" }
        var candidate: Path
        do {
            candidate = parent.resolve("$prefix-${UUID.randomUUID()}")
        } while (exists(candidate))
        return candidate
    }

    private fun validateName(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Name cannot be empty"
        if (trimmed == "." || trimmed == "..") return "This name is reserved"
        if ('/' in trimmed || '\\' in trimmed) return "Name cannot contain path separators"
        if (isWindows()) {
            if (trimmed.any { it in "<>:\"|?*" }) return "Name contains a character that is not allowed on Windows"
            if (trimmed.endsWith('.') || trimmed.endsWith(' ')) return "Windows names cannot end with a dot or space"
        }
        return null
    }

    private fun originSidecar(trashedPath: Path): Path {
        if (metadataRoot == trashRoot) {
            return trashedPath.resolveSibling("${trashedPath.fileName}.katana-origin")
        }
        return metadataRoot.resolve("${trashedPath.fileName}.katana-origin")
    }

    private fun isMacos(): Boolean =
        System.getProperty("os.name").lowercase().contains("mac")

    private fun normalize(path: String): Path = Paths.get(path).toAbsolutePath().normalize()

    private fun comparisonKey(path: Path): String =
        if (isCaseInsensitivePlatform()) path.toString().lowercase() else path.toString()

    private fun samePath(left: Path?, right: Path?): Boolean =
        left != null && right != null && comparisonKey(left) == comparisonKey(right)

    private fun isSameOrDescendant(candidate: Path, parent: Path): Boolean {
        val candidateKey = comparisonKey(candidate)
        val parentKey = comparisonKey(parent)
        val separator = parent.fileSystem.separator
        return candidateKey == parentKey || candidateKey.startsWith(parentKey.trimEnd(separator.single()) + separator)
    }

    private fun exists(path: Path): Boolean = Files.exists(path, LinkOption.NOFOLLOW_LINKS)

    private fun isCaseInsensitivePlatform(): Boolean = isWindows() ||
        System.getProperty("os.name").lowercase().contains("mac")

    private fun isWindows(): Boolean = System.getProperty("os.name").lowercase().contains("win")

    private fun failedResult(operation: String, messages: List<String>): FileOperationResult = FileOperationResult(
        operation = operation,
        failed = messages.size.coerceAtLeast(1),
        failures = messages.map { FileOperationFailure(message = it) }
    )

    private data class TransferOutcome(
        val destination: Path? = null,
        val error: String? = null,
        val warnings: List<String> = emptyList()
    )
}
