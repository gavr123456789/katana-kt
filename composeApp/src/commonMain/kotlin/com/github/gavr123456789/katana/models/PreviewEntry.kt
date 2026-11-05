package com.github.gavr123456789.katana.models

/** one selectable entry shown by a structured preview */
data class PreviewEntry(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val isGroup: Boolean = false,
    val children: List<PreviewEntry> = emptyList()
) {
    fun find(id: String): PreviewEntry? {
        if (this.id == id) return this
        return children.firstNotNullOfOrNull { it.find(id) }
    }
}

fun flattenPreviewEntries(
    entries: List<PreviewEntry>,
    collapsedIds: Set<String>
): List<PreviewEntry> {
    val result = mutableListOf<PreviewEntry>()
    fun visit(list: List<PreviewEntry>) {
        list.forEach { entry ->
            result += entry
            if (entry.isGroup && entry.id !in collapsedIds) visit(entry.children)
        }
    }
    visit(entries)
    return result
}
