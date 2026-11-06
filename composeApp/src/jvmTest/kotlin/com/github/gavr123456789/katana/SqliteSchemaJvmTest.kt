package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.sqlite.SqliteConnection
import com.github.gavr123456789.katana.sqlite.SqliteObjectType
import com.github.gavr123456789.katana.sqlite.schemaObjects
import com.github.gavr123456789.katana.sqlite.SqliteValue
import com.github.gavr123456789.katana.sqlite.deleteRows
import com.github.gavr123456789.katana.sqlite.insertRow
import com.github.gavr123456789.katana.sqlite.tablePage
import com.github.gavr123456789.katana.sqlite.updateCell
import com.github.gavr123456789.katana.sqlite.tableSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import java.sql.Connection
import java.sql.DriverManager
import java.nio.file.Files

class SqliteSchemaJvmTest {
    @Test
    fun readsSchemaForeignKeysAndRows() {
        val path = Files.createTempFile("katana-sqlite", ".db").toAbsolutePath().toString()
        createDatabase(path)
        SqliteConnection(path).use { database ->
            val objects = database.schemaObjects()
            assertEquals(listOf("authors", "books"), objects.map { it.name })
            assertEquals(listOf(SqliteObjectType.TABLE, SqliteObjectType.TABLE), objects.map { it.type })

            val summary = database.tableSummary("books")
            assertEquals(3, summary.rowCount)
            assertEquals(3, summary.columns.size)
            assertEquals("authors", summary.foreignKeys.single().targetTable)
            assertEquals("books_author_idx", summary.indexes.single().name)

            val page = database.tablePage("books", 0, 2)
            assertEquals(2, page.rows.size)
            assertTrue(page.hasMore)

            val filtered = database.tablePage("books", 0, 10, filter = "Ideas")
            assertEquals(1, filtered.rows.size)
            assertEquals("Ideas", filtered.rows.single()[2].raw)
            assertTrue(filtered.isEditable)
            assertEquals(listOf(3L), filtered.rowIds)
        }
    }

    @Test
    fun updatesDeletesAndInsertsRows() {
        val path = Files.createTempFile("katana-sqlite-edit", ".db").toAbsolutePath().toString()
        createDatabase(path)
        SqliteConnection(path).use { database ->
            assertEquals(1L, database.updateCell("books", 1, "title", SqliteValue("Changed")))
            assertEquals("Changed", database.tablePage("books", 0, 10).rows.first { it[0].raw == "1" }[2].raw)

            database.insertRow("books", listOf("id" to SqliteValue("4"), "author_id" to SqliteValue("2"), "title" to SqliteValue("Draft")))
            assertEquals(4, database.tableSummary("books").rowCount)

            database.deleteRows("books", listOf(4))
            assertEquals(3, database.tableSummary("books").rowCount)
        }
    }

    private fun createDatabase(path: String) {
        val connection = createConnection(path)
        connection.use { database ->
            database.createStatement().use { statement ->
                statement.executeUpdate("create table authors (id integer primary key, name text not null)")
                statement.executeUpdate("create table books (id integer primary key, author_id integer not null references authors(id), title text)")
                statement.executeUpdate("insert into authors values (1, 'Ada'), (2, 'Bob')")
                statement.executeUpdate("insert into books values (1, 1, 'Notes'), (2, 1, 'Papers'), (3, 2, 'Ideas')")
                statement.executeUpdate("create index books_author_idx on books(author_id)")
            }
        }
    }

    private fun createConnection(path: String): Connection = DriverManager.getConnection("jdbc:sqlite:$path")
}
