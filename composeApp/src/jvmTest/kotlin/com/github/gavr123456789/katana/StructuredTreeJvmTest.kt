package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.rebuildAffectedNavigationTrees
import com.github.gavr123456789.katana.models.KeyboardStructuredPreviewTarget
import com.github.gavr123456789.katana.models.finderColumnPresentations
import com.github.gavr123456789.katana.models.isStructuredTreeFile
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.isStructuredTreePath
import com.github.gavr123456789.katana.models.loadStructuredTreeColumn
import com.github.gavr123456789.katana.models.loadStructuredTreeRawText
import com.github.gavr123456789.katana.models.structuredPreviewTitle
import com.github.gavr123456789.katana.models.structuredTreePath
import com.github.gavr123456789.katana.models.structuredRootPath
import com.github.gavr123456789.katana.models.structuredTreeLocation
import com.github.gavr123456789.katana.utils.getParentPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StructuredTreeJvmTest {
    @Test
    fun loadsObjectArrayAndScalarNodes() {
        val file = Files.createTempFile("katana-json", ".json").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(file, """{"a":{"b":[1,2]},"c":3}""")
        val root = loadStructuredTreeColumn(structuredRootPath("json", file), provider::readText)

        assertTrue(isStructuredTreeFile(file))
        assertTrue(isStructuredTreePath(structuredRootPath("json", file)))
        assertEquals(listOf("a/", "c"), root.items.map { it.name })
        assertTrue(root.items.first().isDirectory)

        val nested = loadStructuredTreeColumn(root.items.first().path, provider::readText)
        assertEquals(listOf("b/"), nested.items.map { it.name })

        val array = loadStructuredTreeColumn(nested.items.first().path, provider::readText)
        assertEquals(listOf("1", "2"), array.items.map { it.name })
        assertEquals(3, structuredTreeLocation(array.items.first().path)?.pointer?.split('/')?.size)
        assertEquals("1", structuredPreviewTitle(array.items.first().path, provider::readText))
    }

    @Test
    fun labelsArrayObjectsByMeaningfulValue() {
        val file = Files.createTempFile("katana-json-labels", ".json").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(file, """{"items":[{"id":1,"title":"first"},{"id":2,"title":"second"}]}""")
        val root = loadStructuredTreeColumn(structuredRootPath("json", file), provider::readText)
        val array = loadStructuredTreeColumn(root.items.first().path, provider::readText)

        assertEquals(listOf("first", "second"), array.items.map { it.name })
        assertEquals("first", structuredPreviewTitle(array.items.first().path, provider::readText))
    }

    @Test
    fun loadsTomlTablesArraysAndArrayItems() {
        val file = Files.createTempFile("katana-toml", ".toml").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(
            file,
            """
            name = "katana"
            version = 1

            [database]
            url = "localhost"

            [server]
            ports = [8000, 8001]

            [[items]]
            id = 1
            title = "first"

            [[items]]
            id = 2
            title = "second"
            """.trimIndent()
        )

        val root = loadStructuredTreeColumn(structuredRootPath("toml", file), provider::readText)
        assertTrue(isStructuredTreeFile(file))
        val items = root.items.first { it.name == "items/" }
        assertTrue(items.isDirectory)

        val array = loadStructuredTreeColumn(items.path, provider::readText)
        assertEquals(listOf("first", "second"), array.items.map { it.name })

        val database = root.items.first { it.name == "database/" }
        val table = loadStructuredTreeColumn(database.path, provider::readText)
        assertEquals(listOf("url"), table.items.map { it.name })
        assertEquals("localhost", table.items.single().valueLabel)
        assertEquals("katana", root.items.first { it.name == "name" }.valueLabel)
        assertEquals("1", root.items.first { it.name == "version" }.valueLabel)
        assertEquals("name = \"katana\"", root.items.first { it.name == "name" }.copyText)
        assertEquals("version = 1", root.items.first { it.name == "version" }.copyText)
        assertEquals(
            "[database]\nurl = \"localhost\"",
            loadStructuredTreeRawText(database.path, provider::readText)!!.text
        )

        assertEquals("first", structuredPreviewTitle(array.items.first().path, provider::readText))
    }

    @Test
    fun showsTomlScalarValuesAndSourceSnippets() {
        val file = Files.createTempFile("katana-toml-manifest", ".toml").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(
            file,
            """
            packages = [
              { name = "gleam_stdlib", version = "0.62.1" },
              { name = "gleeunit", version = "1.6.1" },
            ]
            """.trimIndent()
        )

        val root = loadStructuredTreeColumn(structuredRootPath("toml", file), provider::readText)
        val packages = root.items.first { it.name == "packages/" }
        val packagesColumn = loadStructuredTreeColumn(packages.path, provider::readText)
        val first = packagesColumn.items.first()
        val firstColumn = loadStructuredTreeColumn(first.path, provider::readText)

        assertEquals("0.62.1", firstColumn.items.first { it.name == "version" }.valueLabel)
        assertEquals(
            "version = \"0.62.1\"",
            firstColumn.items.first { it.name == "version" }.copyText
        )
        assertEquals(
            "{ name = \"gleeunit\", version = \"1.6.1\" }",
            loadStructuredTreeRawText(packagesColumn.items.last().path, provider::readText)!!.text
        )

        val versionSnippet = loadStructuredTreeRawText(
            firstColumn.items.first { it.name == "version" }.path,
            provider::readText
        )!!
        assertEquals("version = \"0.62.1\"", versionSnippet.text)

        val objectSnippet = loadStructuredTreeRawText(first.path, provider::readText)!!
        val updatedSource = provider.readText(file).replaceRange(
            objectSnippet.start..objectSnippet.endInclusive,
            "{ name = \"gleam_stdlib\", version = \"0.63.0\" }"
        )
        provider.writeText(file, updatedSource)
        val updatedPackages = loadStructuredTreeColumn(packages.path, provider::readText)
        val updatedFirst = loadStructuredTreeColumn(updatedPackages.items.first().path, provider::readText)
        assertEquals("0.63.0", updatedFirst.items.first { it.name == "version" }.valueLabel)
    }

    @Test
    fun showsJsonValuesAndRawSnippets() {
        val file = Files.createTempFile("katana-json-source", ".json").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(file, """{"name":"katana","version":1,"items":[{"id":1,"title":"first"}]}""")
        val root = loadStructuredTreeColumn(structuredRootPath("json", file), provider::readText)
        val name = root.items.first { it.name == "name" }
        assertEquals("katana", name.valueLabel)
        assertEquals("name = \"katana\"", name.copyText)
        val version = root.items.first { it.name == "version" }
        assertEquals("1", version.valueLabel)
        assertEquals("version = 1", version.copyText)
        assertEquals(
            "[{\"id\":1,\"title\":\"first\"}]",
            loadStructuredTreeRawText(root.items.first { it.name == "items/" }.path, provider::readText)!!.text
        )
    }

    @Test
    fun showsYamlValuesAndRawSnippets() {
        val file = Files.createTempFile("katana-yaml-source", ".yaml").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(
            file,
            """
            name: katana
            version: 1
            ports: [8000, 8001]
            """.trimIndent()
        )
        val root = loadStructuredTreeColumn(structuredRootPath("yaml", file), provider::readText)
        assertEquals("katana", root.items.first { it.name == "name" }.valueLabel)
        assertEquals("name = katana", root.items.first { it.name == "name" }.copyText)
        assertEquals("1", root.items.first { it.name == "version" }.valueLabel)
        assertEquals(
            "[8000, 8001]",
            loadStructuredTreeRawText(root.items.first { it.name == "ports/" }.path, provider::readText)!!.text
        )
    }

    @Test
    fun showsXmlValuesAndRawSnippets() {
        val file = Files.createTempFile("katana-xml-source", ".xml").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(file, "<library><book id=\"1\">Alpha</book></library>")
        val root = loadStructuredTreeColumn(structuredRootPath("xml", file), provider::readText)
        val libraryGroup = root.items.first()
        val library = loadStructuredTreeColumn(libraryGroup.path, provider::readText).items.first { it.name == "library 1" }
        val bookGroup = loadStructuredTreeColumn(library.path, provider::readText).items.first { it.name == "book/" }
        val book = loadStructuredTreeColumn(bookGroup.path, provider::readText).items.first()
        val bookColumn = loadStructuredTreeColumn(book.path, provider::readText)
        assertEquals("1", bookColumn.items.first { it.name == "id 1" }.valueLabel)
        assertEquals(
            "id=\"1\"",
            loadStructuredTreeRawText(bookColumn.items.first { it.name == "id 1" }.path, provider::readText)!!.text
        )
        assertEquals(
            "<book id=\"1\">Alpha</book>",
            loadStructuredTreeRawText(book.path, provider::readText)!!.text
        )
    }

    @Test
    fun loadsYamlMapsListsAndListItems() {
        val file = Files.createTempFile("katana-yaml", ".yaml").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(
            file,
            """
            name: katana
            version: 1

            database:
              url: localhost

            server:
              ports: [8000, 8001]

            items:
              - id: 1
                title: first
              - id: 2
                title: second
            """.trimIndent()
        )

        val root = loadStructuredTreeColumn(structuredRootPath("yaml", file), provider::readText)
        assertTrue(isStructuredTreeFile(file))
        val items = root.items.first { it.name == "items/" }
        assertTrue(items.isDirectory)

        val array = loadStructuredTreeColumn(items.path, provider::readText)
        assertEquals(listOf("first", "second"), array.items.map { it.name })

        val database = root.items.first { it.name == "database/" }
        val map = loadStructuredTreeColumn(database.path, provider::readText)
        assertEquals(listOf("url"), map.items.map { it.name })

        assertEquals("first", structuredPreviewTitle(array.items.first().path, provider::readText))
    }

    @Test
    fun injectsTemporaryPreviewColumnForStructuredNode() {
        val sourcePath = "/tmp/example.json"
        val rootPath = structuredRootPath("json", sourcePath)
        val childPath = structuredTreePath("json", sourcePath, "items/0")
        val state = FinderState(
            columns = listOf(ColumnType.StructuredPreview("json", rootPath, "example.json")),
            selectedIndices = listOf(-1)
        )
        val identity = requireNotNull(navigationColumnIdentityForColumn(state, 0))
        val target = KeyboardStructuredPreviewTarget(
            format = "json",
            itemPath = childPath,
            itemTitle = "first",
            sourceColumnIdentity = identity
        )

        val presentations = finderColumnPresentations(
            state = state,
            folderPreview = null,
            filePreview = null,
            folderPreviewContent = null,
            structuredPreview = target
        )

        assertEquals(2, presentations.size)
        assertTrue(presentations.last().isStructuredPreview)
        assertEquals("first", (presentations.last().column as ColumnType.StructuredPreview).fileName)
    }
    @Test
    fun loadsXmlElementsAttributesTextAndRepeats() {
        val file = Files.createTempFile("katana-xml", ".xml").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(
            file,
            """
            <?xml version="1.0" encoding="utf-8"?>
            <!-- preview data -->
            <library name="katana">
              <section id="fiction" title="Fiction">
                <book id="1" title="first">
                  <author name="iris" />
                  <summary>A short story</summary>
                </book>
                <book id="2" title="second">
                  <author name="nils" />
                  <summary>A long river</summary>
                </book>
              </section>
              <settings theme="warm" />
            </library>
            """.trimIndent()
        )

        val root = loadStructuredTreeColumn(structuredRootPath("xml", file), provider::readText)
        assertTrue(isStructuredTreeFile(file))
        assertEquals(listOf("library/"), root.items.map { it.name })
        assertTrue(root.items.first().isDirectory)

        val libraryList = loadStructuredTreeColumn(root.items.first().path, provider::readText)
        assertEquals(listOf("katana"), libraryList.items.map { it.name })

        val library = loadStructuredTreeColumn(libraryList.items.first().path, provider::readText)
        assertEquals(listOf("section/", "settings/"), library.items.filter { it.isDirectory }.map { it.name })

        val section = loadStructuredTreeColumn(library.items.first { it.name == "section/" }.path, provider::readText)
        assertEquals(listOf("fiction"), section.items.map { it.name })

        val element = loadStructuredTreeColumn(section.items.first().path, provider::readText)
        assertTrue(element.items.any { it.name == "id fiction" })
        assertTrue(element.items.any { it.name == "title Fiction" })

        val books = element.items.first { it.name == "book/" }
        val bookList = loadStructuredTreeColumn(books.path, provider::readText)
        assertEquals(listOf("1", "2"), bookList.items.map { it.name })

        val book = loadStructuredTreeColumn(bookList.items.first().path, provider::readText)
        assertTrue(book.items.any { it.name == "author/" })
        assertTrue(book.items.any { it.name == "summary/" })

        val summaryGroup = loadStructuredTreeColumn(book.items.first { it.path.endsWith("/summary") }.path, provider::readText)
        val summary = loadStructuredTreeColumn(summaryGroup.items.first().path, provider::readText)
        assertTrue(summary.items.any { it.name == "#text" })
        assertEquals("1", structuredPreviewTitle(bookList.items.first().path, provider::readText))
    }

    @Test
    fun showsHtmlRawSnippets() {
        val file = Files.createTempFile("katana-html-source", ".html").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(file, "<div id=\"a\"><p>hi</p></div>")
        val root = loadStructuredTreeColumn(structuredRootPath("html", file), provider::readText)
        val htmlGroup = root.items.first()
        val html = loadStructuredTreeColumn(htmlGroup.path, provider::readText).items.first()
        val bodyGroup = loadStructuredTreeColumn(html.path, provider::readText).items.first { it.name == "body/" }
        val body = loadStructuredTreeColumn(bodyGroup.path, provider::readText).items.first()
        val divGroup = loadStructuredTreeColumn(body.path, provider::readText).items.first()
        val div = loadStructuredTreeColumn(divGroup.path, provider::readText).items.first()
        val pGroup = loadStructuredTreeColumn(div.path, provider::readText).items.first { it.name == "p/" }
        val p = loadStructuredTreeColumn(pGroup.path, provider::readText).items.first()
        assertEquals(
            "<p>hi</p>",
            loadStructuredTreeRawText(p.path, provider::readText)!!.text
        )
    }

    @Test
    fun reportsInvalidXml() {
        val file = Files.createTempFile("katana-bad-xml", ".xml").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(file, "<library><book></library>")
        provider.deleteFile(file)
        assertFailsWith<IllegalStateException> {
            loadStructuredTreeColumn(structuredRootPath("xml", file), provider::readText)
        }
    }

    @Test
    fun loadsHtmlElementsAttributesTextAndRepeats() {
        val file = Files.createTempFile("katana-html", ".html").toAbsolutePath().toString()
        val provider = FileSystemProvider()
        provider.writeText(
            file,
            """
            <!doctype html>
            <html lang="en">
              <head>
                <title>Katana</title>
              </head>
              <body class="preview">
                <div class="cards">
                  <section id="first" class="article">
                    <a href="/one" title="first link">go one</a>
                    <a href="/two" title="second link">go two</a>
                    <p>hello</p>
                  </section>
                  <section id="second" class="article">
                    <a href="/two" title="second link">go two</a>
                    <p>world</p>
                  </section>
                </div>
              </body>
            </html>
            """.trimIndent()
        )

        val root = loadStructuredTreeColumn(structuredRootPath("html", file), provider::readText)
        assertTrue(isStructuredTreeFile(file))
        assertEquals(listOf("html/"), root.items.map { it.name })

        val htmlList = loadStructuredTreeColumn(root.items.first().path, provider::readText)
        assertEquals(listOf("html 1"), htmlList.items.map { it.name })

        val html = loadStructuredTreeColumn(htmlList.items.first().path, provider::readText)
        assertEquals(listOf("body.preview/", "head/", "lang en"), html.items.map { it.name })

        val bodyList = loadStructuredTreeColumn(html.items.first { it.name == "body.preview/" }.path, provider::readText)
        assertEquals(listOf("body 1"), bodyList.items.map { it.name })

        val body = loadStructuredTreeColumn(bodyList.items.first().path, provider::readText)
        assertTrue(body.items.any { it.name == "class preview" })

        val divGroup = body.items.first { it.name == "div.cards/" }
        val divList = loadStructuredTreeColumn(divGroup.path, provider::readText)
        assertEquals(listOf("div 1"), divList.items.map { it.name })

        val div = loadStructuredTreeColumn(divList.items.first().path, provider::readText)
        val sectionGroup = div.items.first { it.name == "section#first/" }
        val sectionList = loadStructuredTreeColumn(sectionGroup.path, provider::readText)
        assertEquals(listOf("first", "second"), sectionList.items.map { it.name })

        val section = loadStructuredTreeColumn(sectionList.items.first().path, provider::readText)
        assertTrue(section.items.any { it.name == "a/" })
        assertTrue(section.items.any { it.name == "p/" })
        assertTrue(section.items.any { it.name == "id first" })
        assertTrue(section.items.any { it.name == "class article" })

        val directoryItems = section.items.filter { it.isDirectory }
        assertEquals(2, directoryItems.size, directoryItems.joinToString { it.name + "|" + it.path })
        val linkGroup = directoryItems.first()
        val links = loadStructuredTreeColumn(linkGroup.path, provider::readText)
        assertEquals(listOf("first link", "second link"), links.items.map { it.name })

        val linkElement = loadStructuredTreeColumn(links.items.first().path, provider::readText)
        assertTrue(linkElement.items.any { it.name == "#text" })
        assertEquals("first", structuredPreviewTitle(sectionList.items.first().path, provider::readText))
    }

    @Test
    fun injectsTemporaryPreviewColumnForXmlOrHtmlNode() {
        val sourcePath = "/tmp/example.xml"
        val rootPath = structuredRootPath("xml", sourcePath)
        val childPath = structuredTreePath("xml", sourcePath, "section/0")
        val state = FinderState(
            columns = listOf(ColumnType.StructuredPreview("xml", rootPath, "example.xml")),
            selectedIndices = listOf(-1)
        )
        val identity = requireNotNull(navigationColumnIdentityForColumn(state, 0))
        val target = KeyboardStructuredPreviewTarget(
            format = "xml",
            itemPath = childPath,
            itemTitle = "fiction",
            sourceColumnIdentity = identity
        )

        val presentations = finderColumnPresentations(
            state = state,
            folderPreview = null,
            filePreview = null,
            folderPreviewContent = null,
            structuredPreview = target
        )

        assertEquals(2, presentations.size)
        assertTrue(presentations.last().isStructuredPreview)
        assertEquals("fiction", (presentations.last().column as ColumnType.StructuredPreview).fileName)

        val htmlPath = structuredTreePath("html", "/tmp/example.html", "html")
        val htmlState = FinderState(
            columns = listOf(
                ColumnType.StructuredPreview(
                    "html",
                    structuredRootPath("html", "/tmp/example.html"),
                    "example.html"
                )
            ),
            selectedIndices = listOf(-1)
        )
        val htmlIdentity = requireNotNull(navigationColumnIdentityForColumn(htmlState, 0))
        val htmlTarget = KeyboardStructuredPreviewTarget(
            format = "html",
            itemPath = htmlPath,
            itemTitle = "html",
            sourceColumnIdentity = htmlIdentity
        )
        val htmlPresentations = finderColumnPresentations(
            state = htmlState,
            folderPreview = null,
            filePreview = null,
            folderPreviewContent = null,
            structuredPreview = htmlTarget
        )
        assertEquals(2, htmlPresentations.size)
        assertTrue(htmlPresentations.last().isStructuredPreview)
    }

    @Test
    fun removesStructuredPreviewAfterSourceDeletion() {
        val file = Files.createTempFile("katana-delete-xml", ".xml").toAbsolutePath().toString()
        val rootPath = structuredRootPath("xml", file)
        val state = FinderState(
            columns = listOf(ColumnType.StructuredPreview("xml", rootPath, "example.xml")),
            selectedIndices = listOf(-1)
        )

        val rebuilt = rebuildAffectedNavigationTrees(
            state = state,
            affectedDirectories = setOf(getParentPath(file)),
            directorySortPreferences = emptyMap(),
            directoryPinnedItems = emptyMap(),
            isDirectory = { false },
            listDirectory = { emptyList() }
        )

        assertTrue(rebuilt.isEmpty())
    }
}
