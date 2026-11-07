package com.github.gavr123456789.katana.utils

/** builds rename targets from a pattern with optional name placeholder */
fun buildRenameTargets(paths: List<String>, pattern: String): Map<String, String> =
    paths.mapIndexed { index, path ->
        val directory = getParentPath(path)
        val fileName = getFileName(path)

        val newName = if (paths.size == 1) {
            pattern
        } else {
            val lastDot = fileName.lastIndexOf('.')
            val originalName = if (lastDot > 0) fileName.substring(0, lastDot) else fileName
            val extension = if (lastDot > 0) fileName.substring(lastDot) else ""
            pattern.replace("[name]", originalName) + " ${index + 1}" + extension
        }

        val newPath = if (directory.isNotEmpty()) "$directory/$newName" else newName
        path to newPath
    }.toMap()
