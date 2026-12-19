package com.github.gavr123456789.katana

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class IoTaskQueueJvmTest {

    @Test
    fun tasksRunOneAtATime() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        val queue = IoTaskQueue(scope, onTaskFailed = { fail(it) })
        val finished = mutableListOf<String>()
        val releaseFirst = CompletableDeferred<Unit>()
        var secondStarted = false

        queue.enqueue("first") {
            releaseFirst.await()
            finished += "first"
        }
        queue.enqueue("second") {
            secondStarted = true
            finished += "second"
        }

        assertEquals("first", queue.label)
        assertTrue(queue.isRunning)
        assertEquals(1, queue.queuedCount)
        assertFalse(secondStarted)

        releaseFirst.complete(Unit)

        assertTrue(secondStarted)
        assertEquals(listOf("first", "second"), finished)
        assertNull(queue.label)
        assertFalse(queue.isRunning)
        assertEquals(0, queue.queuedCount)
    }

    @Test
    fun failedTaskReportsErrorAndNextTaskStillRuns() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        val failures = mutableListOf<String>()
        val queue = IoTaskQueue(scope, onTaskFailed = { failures += it })
        val finished = mutableListOf<String>()

        queue.enqueue("first") { throw IllegalStateException("disk error") }
        queue.enqueue("second") { finished += "second" }

        assertEquals(listOf("disk error"), failures)
        assertEquals(listOf("second"), finished)
        assertNull(queue.label)
        assertEquals(0, queue.queuedCount)
    }

    @Test
    fun progressIsVisibleInsideTaskAndClearedAfter() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        val queue = IoTaskQueue(scope, onTaskFailed = { fail(it) })
        var seenProgress: Float? = null

        queue.enqueue("copy") {
            queue.updateProgress(0.5f)
            seenProgress = queue.progress
        }

        assertEquals<Float?>(0.5f, seenProgress)
        assertNull(queue.progress)
        assertNull(queue.label)
    }

    @Test
    fun enqueueOnCancelledScopeKeepsTaskQueued() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        val queue = IoTaskQueue(scope, onTaskFailed = { fail(it) })

        scope.cancel()
        queue.enqueue("first") { fail("task must not run") }

        assertEquals(1, queue.queuedCount)
        assertNull(queue.label)
    }

    @Test
    fun cancelledRunningTaskLeavesRestOfQueueIntact() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Unconfined + Job())
        val queue = IoTaskQueue(scope, onTaskFailed = { fail(it) })
        val gate = CompletableDeferred<Unit>()
        var secondStarted = false

        queue.enqueue("first") { gate.await() }
        queue.enqueue("second") { secondStarted = true }

        scope.cancel()
        gate.complete(Unit)
        withTimeout(5_000) {
            while (queue.isRunning) delay(10)
        }

        assertFalse(secondStarted)
        assertEquals(1, queue.queuedCount)
    }
}
