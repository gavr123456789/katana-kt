package com.github.gavr123456789.katana

enum class FileOperation {
    COPY,
    MOVE,
    DELETE
}

enum class ConflictPolicy {
    ASK,
    REPLACE,
    SKIP
}

data class FileOperationStep(
    val source: String,
    val destination: String? = null,
    val conflict: Boolean = false,
    val skipReason: String? = null,
    val isFailure: Boolean = false
)

data class FileOperationPlan(
    val operation: FileOperation,
    val destinationDirectory: String? = null,
    val conflictPolicy: ConflictPolicy = ConflictPolicy.ASK,
    val steps: List<FileOperationStep> = emptyList(),
    val conflicts: List<String> = emptyList(),
    val validationErrors: List<String> = emptyList()
) {
    val isReady: Boolean
        get() = validationErrors.isEmpty() &&
            (conflicts.isEmpty() || conflictPolicy != ConflictPolicy.ASK)
}

data class FileOperationFailure(
    val source: String? = null,
    val message: String
)

data class FileOperationResult(
    val operation: String,
    val successful: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val failures: List<FileOperationFailure> = emptyList(),
    val warnings: List<String> = emptyList(),
    val pathMappings: Map<String, String> = emptyMap(),
    val affectedDirectories: Set<String> = emptySet()
) {
    val isSuccess: Boolean
        get() = failed == 0

    fun summary(): String = buildString {
        append(operation.lowercase().replaceFirstChar { it.uppercase() })
        append(": $successful successful")
        if (skipped > 0) append(", $skipped skipped")
        if (failed > 0) append(", $failed failed")
        if (warnings.isNotEmpty()) append(", ${warnings.size} warnings")
    }
}

data class FileOperationProgress(
    val completed: Int,
    val total: Int
) {
    val fraction: Float
        get() = if (total == 0) 0f else completed.toFloat() / total
}

data class TrashedItem(
    val trashedPath: String,
    val originalPath: String,
    val deletedAtMillis: Long
)

data class TrashListing(
    val items: List<TrashedItem> = emptyList(),
    val error: String? = null
)

/** Maps a path through the most specific matching source path, including descendants. */
fun remapFilePath(path: String, mappings: Map<String, String>): String {
    val match = mappings.entries
        .filter { (source, _) -> isPathAtOrBelow(path, source) }
        .maxByOrNull { it.key.length }
        ?: return path
    return match.value + path.substring(match.key.length)
}

fun isPathAtOrBelow(path: String, parent: String): Boolean {
    val normalizedPath = path.replace('\\', '/')
    val normalizedParent = parent.replace('\\', '/')
    if (normalizedPath == normalizedParent) return true
    val prefix = if (normalizedParent.endsWith('/')) normalizedParent else "$normalizedParent/"
    return normalizedPath.startsWith(prefix)
}

internal fun nextAvailableCopyName(
    fileName: String,
    candidateExists: (String) -> Boolean
): String {
    val extensionStart = fileName.lastIndexOf('.').takeIf { it > 0 } ?: fileName.length
    val stem = fileName.substring(0, extensionStart)
    val extension = fileName.substring(extensionStart)
    val lastSpace = stem.lastIndexOf(' ')
    val lastToken = stem.substring(lastSpace + 1)
    val hasNumberSuffix = lastSpace >= 0 && lastToken.isNotEmpty() && lastToken.all { it in '0'..'9' }
    val baseName = if (hasNumberSuffix) stem.substring(0, lastSpace) else stem
    var number = if (hasNumberSuffix) incrementCopyNumber(lastToken) else "2"

    while (true) {
        val candidate = "$baseName $number$extension"
        if (!candidateExists(candidate)) return candidate
        number = incrementCopyNumber(number)
    }
}

private fun incrementCopyNumber(number: String): String {
    val digits = number.trimStart('0').ifEmpty { "0" }.toCharArray()
    var index = digits.lastIndex
    while (index >= 0 && digits[index] == '9') {
        digits[index] = '0'
        index--
    }
    if (index < 0) return "1${digits.concatToString()}"
    digits[index] = (digits[index].code + 1).toChar()
    return digits.concatToString()
}

/** Removes duplicate and nested paths so one selected directory represents its descendants. */
fun topLevelFilePaths(paths: List<String>): List<String> {
    val uniquePaths = paths.distinct()
    return uniquePaths.filter { path ->
        uniquePaths.none { parent -> parent != path && isPathAtOrBelow(path, parent) }
    }
}

internal data class PreparedFileOperationStep(
    val source: String?,
    val destination: String?,
    val conflict: Boolean = false,
    val affectedDirectories: List<String> = emptyList(),
    val error: String? = null
)

internal data class ExecutedFileOperationStep(
    val error: String? = null,
    val skipped: Boolean = false,
    val warnings: List<String> = emptyList(),
    val pathMapping: Pair<String, String>? = null
)

internal fun failedFileOperationResult(
    operation: String,
    messages: List<String>
): FileOperationResult = FileOperationResult(
    operation = operation,
    failed = messages.size.coerceAtLeast(1),
    failures = messages.map { FileOperationFailure(message = it) }
)

internal fun executeFileOperationPlan(
    plan: FileOperationPlan,
    onProgress: (FileOperationProgress) -> Unit,
    prepareStep: (FileOperationPlan, FileOperationStep) -> PreparedFileOperationStep,
    executeStep: (FileOperationPlan, PreparedFileOperationStep) -> ExecutedFileOperationStep,
    isOperationSupported: (FileOperation) -> Boolean = { operation ->
        operation == FileOperation.COPY ||
            operation == FileOperation.MOVE ||
            operation == FileOperation.DELETE
    }
): FileOperationResult {
    if (!isOperationSupported(plan.operation)) {
        return failedFileOperationResult(
            plan.operation.name,
            listOf("Safe file operations are not implemented for iOS")
        )
    }
    if (plan.validationErrors.isNotEmpty()) {
        return failedFileOperationResult(plan.operation.name, plan.validationErrors)
    }
    if (plan.conflicts.isNotEmpty() && plan.conflictPolicy == ConflictPolicy.ASK) {
        return failedFileOperationResult(
            plan.operation.name,
            listOf("Name conflicts require a resolution policy")
        )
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

        val prepared = prepareStep(plan, step)
        affectedDirectories += prepared.affectedDirectories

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
        if (prepared.error != null) {
            failed++
            failures += FileOperationFailure(step.source, prepared.error)
            return@forEachIndexed
        }

        val outcome = executeStep(plan, prepared)
        warnings += outcome.warnings
        if (outcome.error != null) {
            failed++
            failures += FileOperationFailure(step.source, outcome.error)
        } else if (outcome.skipped) {
            skipped++
        } else {
            successful++
            outcome.pathMapping?.let { (source, destination) -> mappings[source] = destination }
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

expect class FileOperationService(trashDirectory: String? = null) {
    val supportsArchiveExtraction: Boolean
    val supportsArchiveCreation: Boolean

    fun plan(
        operation: FileOperation,
        sources: List<String>,
        destinationDirectory: String? = null,
        conflictPolicy: ConflictPolicy = ConflictPolicy.ASK
    ): FileOperationPlan

    fun execute(plan: FileOperationPlan): FileOperationResult
    fun execute(
        plan: FileOperationPlan,
        onProgress: (FileOperationProgress) -> Unit
    ): FileOperationResult
    fun rename(targets: Map<String, String>): FileOperationResult
    fun createFile(
        parentDirectory: String,
        name: String,
        conflictPolicy: ConflictPolicy = ConflictPolicy.ASK
    ): FileOperationResult

    fun createDirectory(
        parentDirectory: String,
        name: String,
        conflictPolicy: ConflictPolicy = ConflictPolicy.ASK
    ): FileOperationResult

    fun restore(
        trashedPath: String,
        originalPath: String,
        conflictPolicy: ConflictPolicy = ConflictPolicy.ASK
    ): FileOperationResult

    fun listTrash(): TrashListing

    fun extractArchives(sources: List<String>): FileOperationResult
    fun createArchive(sources: List<String>, destinationDirectory: String): FileOperationResult
}
