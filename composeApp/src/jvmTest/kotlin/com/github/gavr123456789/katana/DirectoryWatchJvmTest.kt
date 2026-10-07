package com.github.gavr123456789.katana

import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DirectoryWatchJvmTest {
    @Test
    fun externalFileChangeInvalidatesCachedOpenDirectorySnapshot() {
        val directory = Files.createTempDirectory("katana-directory-watch-")
        val provider = FileSystemProvider()
        val cache = DirectoryListingCache(provider)
        val changed = CountDownLatch(1)
        val invalidated = AtomicBoolean(false)
        assertTrue(cache.listFiles(directory.toString()).isEmpty())

        val stopWatching = provider.watchDirectories(setOf(directory.toString())) { path ->
            if (invalidated.compareAndSet(false, true)) {
                cache.invalidateSubtree(path)
                changed.countDown()
            }
        }
        try {
            Files.writeString(directory.resolve("external.txt"), "created outside Katana")

            assertTrue(changed.await(5, TimeUnit.SECONDS), "Expected WatchService to report the new file")
            assertEquals(listOf("external.txt"), cache.listFiles(directory.toString()).map { it.name })
        } finally {
            stopWatching()
            Files.walk(directory).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
            }
        }
    }
}
