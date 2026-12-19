@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.utils.getCurrentTimeMillis
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.memcpy
import platform.posix.unlink
import kotlin.random.Random

actual class FileOperationService actual constructor(trashDirectory: String?) {
    actual val supportsArchiveExtraction: Boolean get() = false
    actual val supportsArchiveCreation: Boolean get() = false

    private val fileManager = NSFileManager.defaultManager
    private val trashRoot = normalizeAbsolutePath(
        trashDirectory ?: (NSHomeDirectory() + "/Documents/.katana/trash")
    )

    actual fun plan(
        operation: FileOperation,
        sources: List<String>,
        destinationDirectory: String?,
        conflictPolicy: ConflictPolicy
    ): FileOperationPlan {
        if (operation == FileOperation.DELETE) return planDelete(sources, conflictPolicy)
        if (operation != FileOperation.COPY && operation != FileOperation.MOVE) {
            return FileOperationPlan(
                operation = operation,
                destinationDirectory = destinationDirectory,
                conflictPolicy = conflictPolicy,
                validationErrors = listOf("${operation.name} is not implemented for iOS")
            )
        }

        val validationErrors = mutableListOf<String>()
        val destination = destinationDirectory?.let(::normalizeAbsolutePath)
        if (destinationDirectory == null || destination == null) {
            validationErrors += "Invalid destination directory: ${destinationDirectory.orEmpty()}"
        } else if (!IOSFolderAccess.canAccess(destination) || !isDirectory(destination)) {
            validationErrors += "Destination directory is unavailable or outside granted folder access: $destination"
        } else if (isInsideAppTrash(destination)) {
            validationErrors += "App trash is managed internally and cannot be a transfer destination"
        }

        val normalizedSources = linkedMapOf<String, String>()
        val missingSteps = mutableListOf<FileOperationStep>()
        sources.forEach { sourceText ->
            val source = normalizeAbsolutePath(sourceText)
            if (source == null) {
                missingSteps += FileOperationStep(
                    source = sourceText,
                    skipReason = "Invalid source path: $sourceText",
                    isFailure = true
                )
            } else if (!IOSFolderAccess.canAccess(source)) {
                validationErrors += "Source is outside granted folder access: $source"
            } else if (isAppTrashPath(source)) {
                validationErrors += "App-trash paths cannot be copied or moved directly: $source"
            } else if (!fileManager.fileExistsAtPath(source)) {
                missingSteps += FileOperationStep(
                    source = source,
                    skipReason = "Path does not exist: $source",
                    isFailure = true
                )
            } else {
                val sourceKey = comparisonKey(source)
                if (!normalizedSources.containsKey(sourceKey)) normalizedSources[sourceKey] = source
            }
        }

        val topLevelSources = topLevelSources(normalizedSources)
        val steps = missingSteps.toMutableList()
        val conflicts = mutableListOf<String>()
        val destinationKeys = mutableSetOf<String>()
        val plannedCopyDestinations = mutableSetOf<String>()
        if (destination != null) {
            topLevelSources.forEach { source ->
                var target = joinPath(destination, source.substringAfterLast('/'))
                if (comparisonKey(parentPath(source)) == comparisonKey(destination)) {
                    if (operation == FileOperation.COPY) {
                        target = uniqueCopyDestination(target, plannedCopyDestinations)
                    } else {
                        steps += FileOperationStep(
                            source = source,
                            destination = target,
                            skipReason = "Already in destination: ${source.substringAfterLast('/')}",
                            isFailure = true
                        )
                        return@forEach
                    }
                }
                if (isDirectory(source) && isSameOrDescendant(target, source)) {
                    steps += FileOperationStep(
                        source = source,
                        destination = target,
                        skipReason = "Cannot ${operation.name.lowercase()} a directory into itself",
                        isFailure = true
                    )
                    return@forEach
                }
                if (!destinationKeys.add(comparisonKey(target))) {
                    validationErrors += "More than one item would be transferred to: $target"
                }
                val conflict = fileManager.fileExistsAtPath(target)
                if (conflict) conflicts += target
                steps += FileOperationStep(
                    source = source,
                    destination = target,
                    conflict = conflict,
                    skipReason = if (conflict && conflictPolicy == ConflictPolicy.SKIP) {
                        "Destination already exists: $target"
                    } else {
                        null
                    }
                )
            }
        }

        return FileOperationPlan(
            operation = operation,
            destinationDirectory = destination ?: destinationDirectory,
            conflictPolicy = conflictPolicy,
            steps = steps,
            conflicts = conflicts,
            validationErrors = validationErrors
        )
    }

    private fun planDelete(
        sources: List<String>,
        conflictPolicy: ConflictPolicy
    ): FileOperationPlan {
        val validationErrors = mutableListOf<String>()
        val root = trashRoot
        if (root == null || !IOSFolderAccess.canAccess(root)) {
            validationErrors += "App trash is outside granted folder access"
        } else if (fileManager.fileExistsAtPath(root) && !isDirectory(root)) {
            validationErrors += "App trash path is not a directory: $root"
        }
        val normalizedSources = linkedMapOf<String, String>()
        val steps = mutableListOf<FileOperationStep>()
        sources.forEach { sourceText ->
            val source = normalizeAbsolutePath(sourceText)
            when {
                source == null -> steps += FileOperationStep(
                    source = sourceText,
                    skipReason = "Invalid source path: $sourceText",
                    isFailure = true
                )
                !IOSFolderAccess.canAccess(source) ->
                    validationErrors += "Source is outside granted folder access: $source"
                !fileManager.fileExistsAtPath(source) -> steps += FileOperationStep(
                    source = source,
                    skipReason = "Path does not exist: $source",
                    isFailure = true
                )
                root != null && isAppTrashPath(source) -> steps += FileOperationStep(
                    source = source,
                    skipReason = "Cannot trash the app-trash directory or one of its ancestors: $source",
                    isFailure = true
                )
                else -> {
                    val key = comparisonKey(source)
                    if (!normalizedSources.containsKey(key)) normalizedSources[key] = source
                }
            }
        }
        steps += topLevelSources(normalizedSources).map { source -> FileOperationStep(source = source) }
        return FileOperationPlan(
            operation = FileOperation.DELETE,
            conflictPolicy = conflictPolicy,
            steps = steps,
            validationErrors = validationErrors
        )
    }

    private fun topLevelSources(sources: Map<String, String>): List<String> {
        val sortedSources = sources.values.sortedBy { source ->
            source.count { character -> character == '/' }
        }
        return sortedSources.filter { candidate ->
            sortedSources.none { possibleParent ->
                possibleParent != candidate && isDirectory(possibleParent) &&
                    isSameOrDescendant(candidate, possibleParent)
            }
        }
    }

    actual fun execute(plan: FileOperationPlan): FileOperationResult =
        execute(plan) {}

    actual fun execute(
        plan: FileOperationPlan,
        onProgress: (FileOperationProgress) -> Unit
    ): FileOperationResult {
        if (plan.operation != FileOperation.COPY &&
            plan.operation != FileOperation.MOVE &&
            plan.operation != FileOperation.DELETE
        ) {
            return unsupported(plan.operation.name)
        }
        if (plan.validationErrors.isNotEmpty()) {
            return failed(plan.operation.name, plan.validationErrors)
        }
        if (plan.conflicts.isNotEmpty() && plan.conflictPolicy == ConflictPolicy.ASK) {
            return failed(plan.operation.name, listOf("Name conflicts require a resolution policy"))
        }

        var successful = 0
        var failedCount = 0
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
            val source = normalizeAbsolutePath(step.source)
            val destination = step.destination?.let(::normalizeAbsolutePath)
            source?.let { affectedDirectories += parentPath(it) }
            destination?.let { affectedDirectories += parentPath(it) }

            if (step.conflict && plan.conflictPolicy == ConflictPolicy.SKIP) {
                skipped++
                return@forEachIndexed
            }
            if (step.skipReason != null) {
                if (step.isFailure) {
                    failedCount++
                    failures += FileOperationFailure(step.source, step.skipReason)
                } else {
                    skipped++
                }
                return@forEachIndexed
            }
            if (source == null || (plan.operation != FileOperation.DELETE && destination == null)) {
                failedCount++
                failures += FileOperationFailure(step.source, "Invalid transfer path")
                return@forEachIndexed
            }
            if (plan.operation != FileOperation.DELETE && isAppTrashPath(source)) {
                failedCount++
                failures += FileOperationFailure(step.source, "App-trash paths cannot be copied or moved directly")
                return@forEachIndexed
            }
            if (plan.operation != FileOperation.DELETE && destination?.let(::isInsideAppTrash) == true) {
                failedCount++
                failures += FileOperationFailure(step.source, "App trash cannot be a transfer destination")
                return@forEachIndexed
            }

            val outcome = if (plan.operation == FileOperation.DELETE) {
                moveToTrash(source)
            } else {
                transfer(
                    source = source,
                    destination = requireNotNull(destination),
                    move = plan.operation == FileOperation.MOVE,
                    conflictPolicy = plan.conflictPolicy
                )
            }
            warnings += outcome.warnings
            if (outcome.error != null) {
                failedCount++
                failures += FileOperationFailure(step.source, outcome.error)
            } else if (outcome.skipped) {
                skipped++
            } else {
                successful++
                outcome.destination?.let { mappings[source] = it }
            }
        }

        onProgress(FileOperationProgress(totalSteps, totalSteps))

        return FileOperationResult(
            operation = plan.operation.name,
            successful = successful,
            failed = failedCount,
            skipped = skipped,
            failures = failures,
            warnings = warnings,
            pathMappings = mappings,
            affectedDirectories = affectedDirectories
        )
    }

    actual fun extractArchives(sources: List<String>): FileOperationResult = FileOperationResult(
        operation = "EXTRACT",
        failed = sources.size.coerceAtLeast(1),
        failures = listOf(FileOperationFailure(message = "ZIP extraction is not supported on iOS"))
    )

    actual fun createArchive(sources: List<String>, destinationDirectory: String): FileOperationResult = FileOperationResult(
        operation = "ARCHIVE",
        failed = 1,
        failures = listOf(FileOperationFailure(message = "ZIP creation is not supported on iOS"))
    )

    actual fun rename(targets: Map<String, String>): FileOperationResult {
        val normalizedTargets = linkedMapOf<String, String>()
        val validationErrors = mutableListOf<String>()
        val sourceKeys = mutableSetOf<String>()
        val destinationKeys = mutableSetOf<String>()

        for ((sourceText, destinationText) in targets) {
            val source = normalizeAbsolutePath(sourceText)
            val destination = normalizeAbsolutePath(destinationText)
            if (source == null) {
                validationErrors += "Invalid source path: $sourceText"
                continue
            }
            if (destination == null) {
                validationErrors += "Invalid destination path: $destinationText"
                continue
            }
            if (!sourceKeys.add(comparisonKey(source))) {
                validationErrors += "More than one source resolves to: $source"
                continue
            }
            if (isAppTrashPath(source) || isAppTrashPath(destination)) {
                validationErrors += "App-trash paths cannot be renamed directly"
            }
            normalizedTargets[source] = destination

            if (source == "/") {
                validationErrors += "Cannot rename the filesystem root"
            }

            if (!IOSFolderAccess.canAccess(source)) {
                validationErrors += "Source is outside granted folder access: $source"
            } else if (!fileManager.fileExistsAtPath(source)) {
                validationErrors += "Path does not exist: $source"
            }
            if (!IOSFolderAccess.canAccess(destination)) {
                validationErrors += "Destination is outside granted folder access: $destination"
            }
            if (!destinationKeys.add(comparisonKey(destination))) {
                validationErrors += "More than one item would be renamed to: $destination"
            }
            if (parentPath(source) != parentPath(destination)) {
                validationErrors += "Rename cannot move an item to another directory: $source"
            }
        }

        if (validationErrors.isNotEmpty()) {
            return failed("RENAME", validationErrors, targets.size.coerceAtLeast(1))
        }

        normalizedTargets.forEach { (source, destination) ->
            if (source != destination &&
                fileManager.fileExistsAtPath(destination) && comparisonKey(destination) !in sourceKeys
            ) {
                validationErrors += "Destination already exists: $destination"
            }
        }
        if (validationErrors.isNotEmpty()) {
            return failed("RENAME", validationErrors, targets.size.coerceAtLeast(1))
        }

        val staged = linkedMapOf<String, String>()
        val committed = linkedMapOf<String, String>()
        try {
            normalizedTargets.forEach { (source, destination) ->
                if (source == destination) return@forEach
                val temporary = uniqueRenameSibling(parentPath(source))
                if (!fileManager.moveItemAtPath(source, toPath = temporary, error = null)) {
                    val warnings = rollbackRenames(staged, committed)
                    return failed(
                        "RENAME",
                        listOf("Could not stage $source for rename"),
                        targets.size.coerceAtLeast(1),
                        warnings
                    )
                }
                staged[source] = temporary
            }
            staged.forEach { (source, temporary) ->
                val destination = requireNotNull(normalizedTargets[source])
                if (!fileManager.moveItemAtPath(temporary, toPath = destination, error = null)) {
                    val warnings = rollbackRenames(staged, committed)
                    return failed(
                        "RENAME",
                        listOf("Could not publish renamed item at $destination"),
                        targets.size.coerceAtLeast(1),
                        warnings
                    )
                }
                committed[source] = destination
            }
        } catch (error: Exception) {
            val warnings = rollbackRenames(staged, committed)
            return failed(
                "RENAME",
                listOf(error.message ?: "Rename failed"),
                targets.size.coerceAtLeast(1),
                warnings
            )
        }

        return FileOperationResult(
            operation = "RENAME",
            successful = normalizedTargets.size,
            pathMappings = normalizedTargets,
            affectedDirectories = normalizedTargets.keys.mapTo(linkedSetOf(), ::parentPath)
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
        val root = trashRoot ?: return failed("RESTORE", listOf("App trash path is invalid"))
        val source = normalizeAbsolutePath(trashedPath)
            ?: return failed("RESTORE", listOf("Invalid trashed path: $trashedPath"))
        val destination = normalizeAbsolutePath(originalPath)
            ?: return failed("RESTORE", listOf("Invalid restore path: $originalPath"))
        if (comparisonKey(parentPath(source)) != comparisonKey(root) ||
            !IOSFolderAccess.canAccess(source) || !IOSFolderAccess.canAccess(destination)
        ) {
            return failed("RESTORE", listOf("Restore path is outside app trash or granted folder access"))
        }
        if (!fileManager.fileExistsAtPath(source)) {
            return failed("RESTORE", listOf("Trashed item does not exist: $source"))
        }
        if (isSameOrDescendant(destination, root)) {
            return failed("RESTORE", listOf("Cannot restore an item into app trash"))
        }
        val metadataPath = originSidecar(source)
        val recordedOriginal = readTextFile(metadataPath)?.trim()?.let(::normalizeAbsolutePath)
        if (recordedOriginal == null || recordedOriginal != destination) {
            return failed("RESTORE", listOf("Trash metadata does not match the requested original path"))
        }
        val destinationParent = parentPath(destination)
        if (!IOSFolderAccess.canAccess(destinationParent)) {
            return failed("RESTORE", listOf("Restore directory is outside granted folder access"))
        }
        if (!isDirectory(destinationParent)) {
            val created = fileManager.createDirectoryAtPath(
                destinationParent,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
            if (!created || !isDirectory(destinationParent)) {
                return failed("RESTORE", listOf("Could not create restore directory: $destinationParent"))
            }
        }

        val outcome = transfer(
            source = source,
            destination = destination,
            move = true,
            conflictPolicy = conflictPolicy
        )
        if (outcome.error != null) {
            return failed("RESTORE", listOf(outcome.error), warnings = outcome.warnings)
        }
        if (outcome.skipped) {
            return FileOperationResult(operation = "RESTORE", skipped = 1, warnings = outcome.warnings)
        }

        val warnings = outcome.warnings.toMutableList()
        if (fileManager.fileExistsAtPath(metadataPath) &&
            !fileManager.removeItemAtPath(metadataPath, error = null)
        ) {
            warnings += "Restore succeeded, but trash metadata remains at $metadataPath"
        }
        return FileOperationResult(
            operation = "RESTORE",
            successful = 1,
            warnings = warnings,
            pathMappings = mapOf(source to destination),
            affectedDirectories = setOf(parentPath(source), parentPath(destination))
        )
    }

    actual fun listTrash(): TrashListing {
        val root = trashRoot ?: return TrashListing(error = "App trash path is invalid")
        if (!IOSFolderAccess.canAccess(root)) {
            return TrashListing(error = "App trash is outside granted folder access")
        }
        if (!fileManager.fileExistsAtPath(root)) return TrashListing()
        if (!isDirectory(root)) return TrashListing(error = "App trash path is not a directory")

        return try {
            val names = fileManager.contentsOfDirectoryAtPath(root, error = null) as? List<*>
                ?: return TrashListing(error = "Could not read app trash")
            val items = names.mapNotNull { rawName ->
                val name = rawName as? String ?: return@mapNotNull null
                val trashedPath = joinPath(root, name)
                val originalPath = readTextFile(originSidecar(trashedPath))?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val deletedAt = name.substringBefore('-').toLongOrNull() ?: 0L
                TrashedItem(trashedPath, originalPath, deletedAt)
            }.sortedByDescending { it.deletedAtMillis }
            TrashListing(items = items)
        } catch (error: Exception) {
            TrashListing(error = error.message ?: "Could not read app trash")
        }
    }

    private fun normalizeAbsolutePath(path: String): String? {
        if (!path.startsWith('/') || '\u0000' in path) return null
        val components = mutableListOf<String>()
        for (component in path.split('/')) {
            when (component) {
                "", "." -> Unit
                ".." -> if (components.isNotEmpty()) components.removeAt(components.lastIndex)
                else -> components += component
            }
        }
        return if (components.isEmpty()) "/" else "/${components.joinToString("/")}"
    }

    private fun comparisonKey(path: String): String = path.lowercase()

    private fun parentPath(path: String): String =
        path.substringBeforeLast('/').ifEmpty { "/" }

    private fun isSameOrDescendant(candidate: String, parent: String): Boolean {
        val candidateKey = comparisonKey(candidate)
        val parentKey = comparisonKey(parent)
        if (candidateKey == parentKey) return true
        val prefix = if (parentKey.endsWith('/')) parentKey else "$parentKey/"
        return candidateKey.startsWith(prefix)
    }

    private fun isAppTrashPath(path: String): Boolean {
        val root = trashRoot ?: return false
        return isSameOrDescendant(path, root) || isSameOrDescendant(root, path)
    }

    private fun isInsideAppTrash(path: String): Boolean {
        val root = trashRoot ?: return false
        return isSameOrDescendant(path, root)
    }

    private fun uniqueCopyDestination(
        destination: String,
        plannedDestinations: MutableSet<String>
    ): String {
        if (!fileManager.fileExistsAtPath(destination)) return destination
        val parent = parentPath(destination)
        val fileName = destination.substringAfterLast('/')
        val uniqueName = nextAvailableCopyName(fileName) { candidateName ->
            val candidate = joinPath(parent, candidateName)
            fileManager.fileExistsAtPath(candidate) || comparisonKey(candidate) in plannedDestinations
        }
        val uniqueDestination = joinPath(parent, uniqueName)
        plannedDestinations += comparisonKey(uniqueDestination)
        return uniqueDestination
    }

    private fun uniqueRenameSibling(parent: String): String {
        var candidate: String
        do {
            candidate = joinPath(parent, ".katana-rename-${Random.nextLong().toULong()}")
        } while (fileManager.fileExistsAtPath(candidate))
        return candidate
    }

    private fun rollbackRenames(
        staged: Map<String, String>,
        committed: Map<String, String>
    ): List<String> {
        val warnings = mutableListOf<String>()
        committed.forEach { (source, destination) ->
            val temporary = staged[source] ?: return@forEach
            if (fileManager.fileExistsAtPath(destination) &&
                !fileManager.moveItemAtPath(destination, toPath = temporary, error = null)
            ) {
                warnings += "Cannot uncommit $destination; staged item remains at $temporary"
            }
        }
        staged.forEach { (source, temporary) ->
            if (fileManager.fileExistsAtPath(temporary) &&
                !fileManager.moveItemAtPath(temporary, toPath = source, error = null)
            ) {
                warnings += "Cannot restore $source; staged item remains at $temporary"
            }
        }
        return warnings
    }

    private data class TransferOutcome(
        val destination: String? = null,
        val error: String? = null,
        val skipped: Boolean = false,
        val warnings: List<String> = emptyList()
    )

    private fun transfer(
        source: String,
        destination: String,
        move: Boolean,
        conflictPolicy: ConflictPolicy
    ): TransferOutcome {
        if (!IOSFolderAccess.canAccess(source) || !IOSFolderAccess.canAccess(destination)) {
            return TransferOutcome(error = "Path is outside granted folder access")
        }
        if (!fileManager.fileExistsAtPath(source)) {
            return TransferOutcome(error = "Path does not exist: $source")
        }
        val parent = parentPath(destination)
        if (!IOSFolderAccess.canAccess(parent) || !isDirectory(parent)) {
            return TransferOutcome(error = "Destination directory is unavailable: $parent")
        }
        if (isDirectory(source) && isSameOrDescendant(destination, source)) {
            return TransferOutcome(error = "Cannot copy or move a directory into itself")
        }
        if (move && comparisonKey(source) == comparisonKey(destination)) {
            return TransferOutcome(error = "Source and destination are the same path")
        }

        val initiallyConflicts = fileManager.fileExistsAtPath(destination)
        if (initiallyConflicts && conflictPolicy == ConflictPolicy.ASK) {
            return TransferOutcome(error = "Destination already exists: $destination")
        }
        if (initiallyConflicts && conflictPolicy == ConflictPolicy.SKIP) {
            return TransferOutcome(skipped = true)
        }

        val staging = uniqueSibling(parent, ".katana-stage")
        var sourceWasMoved = false
        var sourceQuarantine: String? = null
        var backup: String? = null
        var destinationPublished = false
        try {
            if (move) {
                sourceWasMoved = fileManager.moveItemAtPath(source, toPath = staging, error = null)
            }
            if (!sourceWasMoved) {
                if (!fileManager.copyItemAtPath(source, toPath = staging, error = null)) {
                    return TransferOutcome(
                        error = "Could not stage a copy of $source",
                        warnings = removeStaging(staging)
                    )
                }
                val verificationError = verifyCopy(source, staging)
                if (verificationError != null) {
                    val cleanupWarnings = removeStaging(staging)
                    return TransferOutcome(
                        error = verificationError,
                        warnings = cleanupWarnings
                    )
                }
                if (move) {
                    val quarantine = uniqueRenameSibling(parentPath(source))
                    if (!fileManager.moveItemAtPath(source, toPath = quarantine, error = null)) {
                        val cleanupWarnings = removeStaging(staging)
                        return TransferOutcome(
                            error = "Could not safely stage move source: $source",
                            warnings = cleanupWarnings
                        )
                    }
                    sourceQuarantine = quarantine
                }
            }

            if (fileManager.fileExistsAtPath(destination)) {
                when (conflictPolicy) {
                    ConflictPolicy.ASK -> {
                        val rollbackWarnings = rollbackTransfer(
                            source, staging, sourceWasMoved, sourceQuarantine,
                            destination, destinationPublished, backup
                        )
                        return TransferOutcome(
                            error = "Destination already exists: $destination",
                            warnings = rollbackWarnings
                        )
                    }
                    ConflictPolicy.SKIP -> {
                        val rollbackWarnings = rollbackTransfer(
                            source, staging, sourceWasMoved, sourceQuarantine,
                            destination, destinationPublished, backup
                        )
                        return TransferOutcome(skipped = true, warnings = rollbackWarnings)
                    }
                    ConflictPolicy.REPLACE -> {
                        val backupPath = uniqueSibling(parent, ".katana-backup")
                        if (!fileManager.moveItemAtPath(destination, toPath = backupPath, error = null)) {
                            val rollbackWarnings = rollbackTransfer(
                                source, staging, sourceWasMoved, sourceQuarantine,
                                destination, destinationPublished, backup
                            )
                            return TransferOutcome(
                                error = "Could not stage existing destination: $destination",
                                warnings = rollbackWarnings
                            )
                        }
                        backup = backupPath
                    }
                }
            }

            if (!fileManager.moveItemAtPath(staging, toPath = destination, error = null)) {
                val rollbackWarnings = rollbackTransfer(
                    source, staging, sourceWasMoved, sourceQuarantine,
                    destination, destinationPublished, backup
                )
                return TransferOutcome(
                    error = "Could not publish $destination",
                    warnings = rollbackWarnings
                )
            }
            destinationPublished = true

            val warnings = mutableListOf<String>()
            if (sourceQuarantine != null && fileManager.fileExistsAtPath(sourceQuarantine)) {
                if (!fileManager.removeItemAtPath(sourceQuarantine, error = null)) {
                    warnings += "Move succeeded, but source staging cleanup failed: $sourceQuarantine"
                }
            }
            if (backup != null && fileManager.fileExistsAtPath(backup)) {
                if (!fileManager.removeItemAtPath(backup, error = null)) {
                    warnings += "Operation succeeded, but backup cleanup failed: $backup"
                }
            }
            return TransferOutcome(destination = destination, warnings = warnings)
        } catch (error: Exception) {
            val rollbackWarnings = rollbackTransfer(
                source, staging, sourceWasMoved, sourceQuarantine,
                destination, destinationPublished, backup
            )
            return TransferOutcome(
                error = error.message ?: "Operation failed for $source",
                warnings = rollbackWarnings
            )
        }
    }

    private fun rollbackTransfer(
        source: String,
        staging: String,
        sourceWasMoved: Boolean,
        sourceQuarantine: String?,
        destination: String,
        destinationPublished: Boolean,
        backup: String?
    ): List<String> {
        val warnings = mutableListOf<String>()
        var stagingCanBeRestored = true
        if (destinationPublished && fileManager.fileExistsAtPath(destination)) {
            if (fileManager.moveItemAtPath(destination, toPath = staging, error = null)) {
                stagingCanBeRestored = true
            } else {
                stagingCanBeRestored = false
                warnings += "Cannot roll back published item; it remains at $destination"
            }
        }
        if (backup != null && fileManager.fileExistsAtPath(backup)) {
            if (!fileManager.fileExistsAtPath(destination) ||
                !fileManager.moveItemAtPath(backup, toPath = destination, error = null)
            ) {
                warnings += "Cannot restore replaced destination; backup remains at $backup"
            }
        }
        if (sourceQuarantine != null && fileManager.fileExistsAtPath(sourceQuarantine)) {
            if (!fileManager.moveItemAtPath(sourceQuarantine, toPath = source, error = null)) {
                warnings += "Cannot restore move source; it remains at $sourceQuarantine"
            }
        }
        if (stagingCanBeRestored && fileManager.fileExistsAtPath(staging)) {
            if (sourceWasMoved) {
                if (!fileManager.moveItemAtPath(staging, toPath = source, error = null)) {
                    warnings += "Cannot restore $source; staged item remains at $staging"
                }
            } else if (!fileManager.removeItemAtPath(staging, error = null)) {
                warnings += "Cannot remove incomplete staging item: $staging"
            }
        }
        return warnings
    }

    private fun verifyCopy(source: String, destination: String): String? {
        val sourceManifest = copyManifest(source)
            ?: return "Could not inspect source while verifying copy: $source"
        val destinationManifest = copyManifest(destination)
            ?: return "Could not inspect staged copy: $destination"
        return if (sourceManifest == destinationManifest) null else "Copy verification failed for $source"
    }

    private fun copyManifest(path: String): Map<String, String>? {
        val manifest = linkedMapOf<String, String>()
        return if (appendCopyManifest(path, "", manifest)) manifest else null
    }

    private fun appendCopyManifest(
        path: String,
        relativePath: String,
        manifest: MutableMap<String, String>
    ): Boolean {
        val attributes = fileManager.attributesOfItemAtPath(path, error = null) ?: return false
        val type = attributes["NSFileType"] as? String ?: return false
        val isDirectory = type == "NSFileTypeDirectory"
        val size = (attributes["NSFileSize"] as? NSNumber)?.longLongValue ?: 0L
        manifest[relativePath] = if (isDirectory) type else "$type:$size"
        if (!isDirectory) return true

        val children = fileManager.contentsOfDirectoryAtPath(path, error = null) as? List<*> ?: return false
        for (rawChild in children) {
            val child = rawChild as? String ?: return false
            val childPath = joinPath(path, child)
            val childRelativePath = if (relativePath.isEmpty()) child else "$relativePath/$child"
            if (!appendCopyManifest(childPath, childRelativePath, manifest)) return false
        }
        return true
    }

    private fun removeStaging(path: String): List<String> =
        if (fileManager.fileExistsAtPath(path) && !fileManager.removeItemAtPath(path, error = null)) {
            listOf("Could not remove staging item: $path")
        } else {
            emptyList()
        }

    private fun moveToTrash(source: String): TransferOutcome {
        val root = trashRoot ?: return TransferOutcome(error = "App trash path is invalid")
        if (!IOSFolderAccess.canAccess(root)) {
            return TransferOutcome(error = "App trash is outside granted folder access")
        }
        if (!IOSFolderAccess.canAccess(source)) {
            return TransferOutcome(error = "Source is outside granted folder access: $source")
        }
        if (!fileManager.fileExistsAtPath(source)) {
            return TransferOutcome(error = "Path does not exist: $source")
        }
        if (isSameOrDescendant(source, root) || isSameOrDescendant(root, source)) {
            return TransferOutcome(error = "Cannot trash the app-trash directory or one of its ancestors: $source")
        }
        if (fileManager.fileExistsAtPath(root) && !isDirectory(root)) {
            return TransferOutcome(error = "App trash path is not a directory: $root")
        }
        if (!fileManager.fileExistsAtPath(root) &&
            !fileManager.createDirectoryAtPath(
                root,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        ) {
            return TransferOutcome(error = "Could not create app trash: $root")
        }

        val timestamp = getCurrentTimeMillis()
        val baseName = source.substringAfterLast('/')
        var trashedPath: String
        do {
            trashedPath = joinPath(
                root,
                "$timestamp-${Random.nextLong().toULong()}--$baseName"
            )
        } while (fileManager.fileExistsAtPath(trashedPath) ||
            fileManager.fileExistsAtPath(originSidecar(trashedPath))
        )

        val metadataPath = originSidecar(trashedPath)
        val metadataStaging = uniqueSibling(root, ".katana-origin-stage")
        if (!writeTextFile(metadataStaging, source)) {
            val cleanupWarnings = removeStaging(metadataStaging)
            return TransferOutcome(
                error = "Could not stage app-trash metadata for $source",
                warnings = cleanupWarnings
            )
        }
        if (!fileManager.moveItemAtPath(metadataStaging, toPath = metadataPath, error = null)) {
            val cleanupWarnings = removeStaging(metadataStaging)
            return TransferOutcome(
                error = "Could not publish app-trash metadata for $source",
                warnings = cleanupWarnings
            )
        }

        val outcome = transfer(
            source = source,
            destination = trashedPath,
            move = true,
            conflictPolicy = ConflictPolicy.ASK
        )
        if (outcome.error == null && !outcome.skipped) return outcome

        val warnings = outcome.warnings.toMutableList()
        if (fileManager.fileExistsAtPath(metadataPath) &&
            !fileManager.removeItemAtPath(metadataPath, error = null)
        ) {
            warnings += "Could not remove app-trash metadata after a failed delete: $metadataPath"
        }
        return outcome.copy(warnings = warnings)
    }

    private fun originSidecar(trashedPath: String): String = "$trashedPath.katana-origin"

    private fun readTextFile(path: String): String? {
        val data = fileManager.contentsAtPath(path) ?: return null
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) {
            bytes.usePinned { pinned ->
                memcpy(pinned.addressOf(0), data.bytes, data.length.convert())
            }
        }
        return bytes.decodeToString()
    }

    private fun writeTextFile(path: String, text: String): Boolean {
        val bytes = text.encodeToByteArray()
        val file = fopen(path, "wb") ?: return false
        val written = try {
            if (bytes.isEmpty()) {
                0uL
            } else {
                bytes.usePinned { pinned ->
                    fwrite(pinned.addressOf(0), 1uL, bytes.size.convert(), file)
                }
            }
        } finally {
            fclose(file)
        }
        if (written != bytes.size.toULong()) {
            unlink(path)
            return false
        }
        return true
    }

    private fun createItem(
        parentDirectory: String,
        name: String,
        conflictPolicy: ConflictPolicy,
        directory: Boolean
    ): FileOperationResult {
        val safeName = name.trim()
        when {
            safeName.isEmpty() -> return failed("Name cannot be empty")
            safeName == "." || safeName == ".." -> return failed("This name is reserved")
            '/' in safeName || '\\' in safeName || '\u0000' in safeName ->
                return failed("Name contains a path separator or invalid character")
        }

        val parent = parentDirectory.trimEnd('/').ifEmpty { "/" }
        if (!IOSFolderAccess.canAccess(parent) || !isDirectory(parent)) {
            return failed("Parent directory is unavailable or outside granted folder access: $parent")
        }
        val destination = joinPath(parent, safeName)
        if (isAppTrashPath(destination)) {
            return failed("App-trash paths are managed internally")
        }
        val destinationExists = fileManager.fileExistsAtPath(destination)
        if (destinationExists && conflictPolicy == ConflictPolicy.ASK) {
            return failed("Destination already exists: $destination")
        }
        if (destinationExists && conflictPolicy == ConflictPolicy.SKIP) {
            return FileOperationResult(operation = "CREATE", skipped = 1)
        }
        if (destinationExists) {
            val existingIsDirectory = isDirectory(destination)
            if (existingIsDirectory != directory) {
                return failed("Cannot replace a file with a directory or a directory with a file")
            }
            if (directory) {
                val existingChildren = fileManager.contentsOfDirectoryAtPath(destination, error = null) as? List<*>
                    ?: return failed("Could not inspect existing directory: $destination")
                if (existingChildren.isNotEmpty()) {
                    return failed("Cannot safely replace a non-empty directory: $destination")
                }
            }
        }

        val staging = uniqueSibling(parent)
        val stagingCreated = if (directory) {
            fileManager.createDirectoryAtPath(
                staging,
                withIntermediateDirectories = false,
                attributes = null,
                error = null
            )
        } else {
            fileManager.createFileAtPath(staging, contents = null, attributes = null)
        }
        if (!stagingCreated) {
            removeIfPresent(staging)
            return failed("Could not stage creation in $parent")
        }

        var backup: String? = null
        if (destinationExists) {
            val backupPath = uniqueSibling(parent)
            if (!fileManager.moveItemAtPath(destination, toPath = backupPath, error = null)) {
                removeIfPresent(staging)
                return failed("Could not safely stage the existing destination: $destination")
            }
            backup = backupPath
        }

        if (!fileManager.moveItemAtPath(staging, toPath = destination, error = null)) {
            val rollbackSucceeded = backup?.let { backupPath ->
                fileManager.moveItemAtPath(backupPath, toPath = destination, error = null)
            } ?: true
            removeIfPresent(staging)
            val warnings = if (backup != null && !rollbackSucceeded) {
                listOf("The existing item is preserved at $backup")
            } else {
                emptyList()
            }
            return FileOperationResult(
                operation = "CREATE",
                failed = 1,
                failures = listOf(FileOperationFailure(message = "Could not publish the new item: $destination")),
                warnings = warnings
            )
        }

        val warnings = backup?.let { backupPath ->
            if (fileManager.removeItemAtPath(backupPath, error = null)) emptyList()
            else listOf("Could not remove replaced item; it is preserved at $backupPath")
        } ?: emptyList()
        return FileOperationResult(
            operation = "CREATE",
            successful = 1,
            warnings = warnings,
            pathMappings = mapOf("" to destination),
            affectedDirectories = setOf(parent)
        )
    }

    private fun isDirectory(path: String): Boolean {
        val attributes = fileManager.attributesOfItemAtPath(path, error = null) ?: return false
        return attributes["NSFileType"] as? String == "NSFileTypeDirectory"
    }

    private fun uniqueSibling(parent: String, prefix: String = ".katana-create"): String {
        var candidate: String
        do {
            candidate = joinPath(parent, "$prefix-${Random.nextLong().toULong()}")
        } while (fileManager.fileExistsAtPath(candidate))
        return candidate
    }

    private fun joinPath(parent: String, name: String): String =
        if (parent == "/") "/$name" else "${parent.trimEnd('/')}/$name"

    private fun removeIfPresent(path: String) {
        if (fileManager.fileExistsAtPath(path)) fileManager.removeItemAtPath(path, error = null)
    }

    private fun failed(message: String) = failed("CREATE", listOf(message))

    private fun failed(
        operation: String,
        messages: List<String>,
        failedCount: Int = messages.size.coerceAtLeast(1),
        warnings: List<String> = emptyList()
    ) = FileOperationResult(
        operation = operation,
        failed = failedCount,
        failures = messages.map { message -> FileOperationFailure(message = message) },
        warnings = warnings
    )

    private fun unsupported(operation: String) = FileOperationResult(
        operation = operation,
        failed = 1,
        failures = listOf(FileOperationFailure(message = "Safe file operations are not implemented for iOS"))
    )
}
