package com.github.gavr123456789.katana.models

object DefaultStructuredTreeAdapters {
    val all: List<StructuredTreeAdapter> by lazy { listOf(JsonTreeAdapter, TomlTreeAdapter, YamlTreeAdapter, XmlTreeAdapter, HtmlTreeAdapter) }
}
