package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.MountedVolume

internal data class NavigationPathSuggestion(val name: String, val path: String)

internal data class NavigationPathCompletion(
    val directory: String?,
    val pathPrefix: String,
    val namePrefix: String
) {
    fun suggestions(items: List<FileSystemItem>, roots: List<String>): List<NavigationPathSuggestion> {
        val names = if (directory == null) roots.asSequence() else {
            items.asSequence().filter { it.isDirectory }.map { it.name }
        }
        val separator = pathPrefix.lastOrNull() ?: '/'
        return names.filter { it.startsWith(namePrefix, ignoreCase = true) }
            .take(8)
            .map { name -> NavigationPathSuggestion(name, "$pathPrefix$name$separator") }
            .toList()
    }
}

internal fun navigationPathCompletion(
    input: String,
    home: String,
    volumes: List<MountedVolume>
): NavigationPathCompletion? {
    if (input.any { it == '\n' || it == '\r' || it == '\u0000' }) return null
    val separator = input.withNavigationSeparators(home).lastIndexOf('/')
    if (separator < 0) return NavigationPathCompletion(null, "", input)
    val prefix = input.take(separator + 1)
    val directory = resolveNavigationLocation(prefix, home, volumes) ?: return null
    return NavigationPathCompletion(directory, prefix, input.substring(separator + 1))
}

internal fun navigationPathRoots(home: String, volumes: List<MountedVolume>): List<String> =
    buildList {
        add("Home")
        add("~")
        volumes.filter { it.path.startsWith("saf:") }.forEach { add(it.displayPath) }
        if (usesWindowsPaths(home)) {
            (listOf(home) + volumes.map { it.path }).filter(::hasDrivePrefix).forEach { add(it.take(2)) }
        }
    }.distinct()

internal fun resolveNavigationLocation(input: String, home: String, volumes: List<MountedVolume>): String? =
    resolveTypedNavigationPath(input, home) ?: volumes.firstNotNullOfOrNull { volume ->
        val label = volume.displayPath
        when {
            !volume.path.startsWith("saf:") -> null
            input == label || input == "$label/" -> volume.path
            input.startsWith("$label/") -> volume.path + input.removePrefix(label).trimEnd('/')
            else -> null
        }
    }

internal fun resolveTypedNavigationPath(input: String, home: String): String? {
    val text = input.trimEnd('\r', '\n')
    if (text.isBlank() || text.any { it == '\n' || it == '\r' || it == '\u0000' }) return null

    val windows = usesWindowsPaths(home)
    val path = text.withNavigationSeparators(home)
    val homePath = home.withNavigationSeparators(home)
    val expanded = when {
        path == "~" || path == "Home" -> homePath
        path.startsWith("~/") || path.startsWith("Home/") ->
            homePath.trimEnd('/') + "/" + path.substringAfter('/')
        else -> path
    }
    val root = when {
        windows && hasDrivePrefix(expanded) && expanded.getOrNull(2) == '/' -> expanded.take(3)
        windows && expanded.startsWith("//") -> {
            val parts = expanded.drop(2).split('/', limit = 3)
            if (parts.size < 2 || parts[0].isEmpty() || parts[1].isEmpty()) return null
            "//${parts[0]}/${parts[1]}/"
        }
        !windows && expanded.startsWith('/') -> "/"
        else -> return null
    }
    val segments = mutableListOf<String>()
    for (segment in expanded.removePrefix(root.removeSuffix("/")).split('/')) {
        when (segment) {
            "", "." -> Unit
            ".." -> segments.removeLastOrNull()
            else -> segments.add(segment)
        }
    }
    return root + segments.joinToString("/")
}

internal fun typedNavigationParent(path: String): String? {
    val separator = path.lastIndexOf('/')
    if (separator < 0 || separator == path.lastIndex) return null
    return when {
        separator == 0 -> "/"
        separator == 2 && hasDrivePrefix(path) -> path.take(3)
        else -> path.substring(0, separator)
    }
}

private fun hasDrivePrefix(path: String): Boolean =
    path.firstOrNull()?.isLetter() == true && path.getOrNull(1) == ':'

internal fun usesWindowsPaths(home: String): Boolean =
    hasDrivePrefix(home) || home.startsWith("\\\\")

internal fun String.withNavigationSeparators(home: String): String =
    if (usesWindowsPaths(home)) replace('\\', '/') else this
