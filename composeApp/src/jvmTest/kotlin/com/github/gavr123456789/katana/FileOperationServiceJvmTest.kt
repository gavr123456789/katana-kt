package com.github.gavr123456789.katana

import org.junit.After
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FileOperationServiceJvmTest {
    private lateinit var root: Path
    private lateinit var service: FileOperationService

    @Before
    fun setUp() {
        root = Files.createTempDirectory("katana-file-operations-")
        service = FileOperationService(root.resolve("trash").toString())
    }

    @After
    fun tearDown() {
        if (!Files.exists(root)) return
        Files.walk(root).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
        }
    }

    @Test
    fun planningDoesNotMutateAndCopyPublishesVerifiedContent() {
        val sourceDirectory = Files.createDirectory(root.resolve("source"))
        val destinationDirectory = Files.createDirectory(root.resolve("destination"))
        val source = Files.writeString(sourceDirectory.resolve("note.txt"), "first")

        val plan = service.plan(
            FileOperation.COPY,
            listOf(source.toString()),
            destinationDirectory.toString()
        )

        assertTrue(plan.isReady)
        assertFalse(Files.exists(destinationDirectory.resolve("note.txt")))
        val result = service.execute(plan)
        assertEquals(1, result.successful)
        assertEquals("first", Files.readString(destinationDirectory.resolve("note.txt")))
    }

    @Test
    fun conflictsRequireExplicitPolicyAndNeverOverwriteByDefault() {
        val sourceDirectory = Files.createDirectory(root.resolve("source"))
        val destinationDirectory = Files.createDirectory(root.resolve("destination"))
        val source = Files.writeString(sourceDirectory.resolve("note.txt"), "new")
        val destination = Files.writeString(destinationDirectory.resolve("note.txt"), "old")

        val askPlan = service.plan(
            FileOperation.COPY,
            listOf(source.toString()),
            destinationDirectory.toString(),
            ConflictPolicy.ASK
        )
        assertFalse(askPlan.isReady)
        assertEquals(1, service.execute(askPlan).failed)
        assertEquals("old", Files.readString(destination))

        val skipResult = service.execute(askPlan.copy(conflictPolicy = ConflictPolicy.SKIP))
        assertEquals(1, skipResult.skipped)
        assertEquals("old", Files.readString(destination))

        val replaceResult = service.execute(askPlan.copy(conflictPolicy = ConflictPolicy.REPLACE))
        assertEquals(1, replaceResult.successful)
        assertEquals("new", Files.readString(destination))
    }

    @Test
    fun directoryCannotMoveIntoItsOwnDescendant() {
        val source = Files.createDirectory(root.resolve("source"))
        val child = Files.createDirectory(source.resolve("child"))

        val plan = service.plan(
            FileOperation.MOVE,
            listOf(source.toString()),
            child.toString()
        )
        val result = service.execute(plan)

        assertEquals(1, result.failed)
        assertTrue(Files.isDirectory(source))
        assertTrue(result.failures.single().message.contains("into itself"))
    }

    @Test
    fun nestedSourcesCollapseToTheirTopLevelParent() {
        val parent = Files.createDirectories(root.resolve("source/child"))
        val destination = Files.createDirectory(root.resolve("destination"))

        val plan = service.plan(
            FileOperation.COPY,
            listOf(parent.toString(), parent.parent.toString(), parent.toString()),
            destination.toString()
        )

        assertEquals(1, plan.steps.size)
        assertEquals(parent.parent.toString(), plan.steps.single().source)
    }

    @Test
    fun batchRenameSupportsCycles() {
        val directory = Files.createDirectory(root.resolve("rename"))
        val first = Files.writeString(directory.resolve("a.txt"), "A")
        val second = Files.writeString(directory.resolve("b.txt"), "B")

        val result = service.rename(mapOf(first.toString() to second.toString(), second.toString() to first.toString()))

        assertEquals(2, result.successful)
        assertEquals("B", Files.readString(first))
        assertEquals("A", Files.readString(second))
        assertTrue(Files.list(directory).use { entries -> entries.noneMatch { it.fileName.toString().startsWith(".katana-") } })
    }

    @Test
    fun deleteMovesToAppTrashAndCanBeRestored() {
        val original = Files.writeString(root.resolve("important.txt"), "keep me")
        val deleteResult = service.execute(service.plan(FileOperation.DELETE, listOf(original.toString())))

        assertEquals(1, deleteResult.successful)
        assertFalse(Files.exists(original))
        val trashed = Path.of(assertNotNull(deleteResult.pathMappings[original.toString()]))
        assertEquals("keep me", Files.readString(trashed))
        assertTrue(Files.exists(trashed.resolveSibling("${trashed.fileName}.katana-origin")))

        val restoreResult = service.restore(trashed.toString(), original.toString())
        assertEquals(1, restoreResult.successful)
        assertEquals("keep me", Files.readString(original))
        assertFalse(Files.exists(trashed))
        assertFalse(Files.exists(trashed.resolveSibling("${trashed.fileName}.katana-origin")))
    }

    @Test
    fun trashListingUsesOriginMetadataAndHidesSidecars() {
        val original = Files.writeString(root.resolve("recover-me.katana-origin"), "content")
        val deleteResult = service.execute(service.plan(FileOperation.DELETE, listOf(original.toString())))
        val trashed = assertNotNull(deleteResult.pathMappings[original.toString()])

        val listing = service.listTrash()

        assertEquals(1, listing.items.size)
        assertEquals(trashed, listing.items.single().trashedPath)
        assertEquals(original.toString(), listing.items.single().originalPath)
        assertTrue(Files.exists(Path.of("$trashed.katana-origin")))
    }

    @Test
    fun pathMappingsUseTheMostSpecificSourceAndOnlyMatchPathBoundaries() {
        val mappings = mapOf(
            "/work/project" to "/archive/project",
            "/work/project/src" to "/archive/code"
        )

        assertEquals("/archive/code/Main.kt", remapFilePath("/work/project/src/Main.kt", mappings))
        assertEquals("/archive/project/readme.md", remapFilePath("/work/project/readme.md", mappings))
        assertEquals("/work/project-old/file", remapFilePath("/work/project-old/file", mappings))
    }

    @Test
    fun createOperationsValidateNamesAndConflicts() {
        val directory = Files.createDirectory(root.resolve("create"))

        assertEquals(1, service.createFile(directory.toString(), "notes.md").successful)
        assertTrue(Files.isRegularFile(directory.resolve("notes.md")))
        assertEquals(1, service.createDirectory(directory.toString(), "folder").successful)
        assertTrue(Files.isDirectory(directory.resolve("folder")))
        assertEquals(1, service.createFile(directory.toString(), "../escape").failed)
        assertEquals(1, service.createFile(directory.toString(), "notes.md").failed)
    }

    @Test
    fun providerWritesTextAtomicallyWithoutLeavingArtifacts() {
        val target = root.resolve("settings.json")
        Files.writeString(target, "before")

        assertTrue(FileSystemProvider().writeText(target.toString(), "После ✓"))

        assertEquals("После ✓", Files.readString(target))
        assertTrue(Files.list(root).use { entries -> entries.noneMatch { it.fileName.toString().startsWith(".katana-write") } })
    }
}
