package com.github.gavr123456789.katana

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// runs io tasks one at a time and keeps the running label progress and queue size
class IoTaskQueue(
    private val scope: CoroutineScope,
    private val onTaskFailed: (String) -> Unit,
    private val onTaskQueued: () -> Unit = {}
) {
    var label: String? by mutableStateOf(null)
        private set
    var progress: Float? by mutableStateOf(null)
        private set
    var queuedCount: Int by mutableStateOf(0)
        private set

    private val tasks = ArrayDeque<QueuedTask>()

    val isRunning: Boolean
        get() = label != null

    fun enqueue(taskLabel: String, task: suspend () -> Unit) {
        tasks.addLast(QueuedTask(taskLabel, task))
        queuedCount = tasks.size
        if (label == null) startNext() else onTaskQueued()
    }

    fun updateProgress(value: Float?) {
        progress = value
    }

    private fun startNext() {
        if (!scope.isActive) return
        val nextTask = tasks.removeFirstOrNull() ?: return
        queuedCount = tasks.size
        label = nextTask.label
        progress = null
        scope.launch {
            try {
                nextTask.task()
            } catch (t: Throwable) {
                if (t is CancellationException) {
                    ensureActive()
                }
                if (t !is CancellationException) {
                    onTaskFailed(t.message ?: "Operation failed")
                }
            } finally {
                label = null
                progress = null
                startNext()
            }
        }
    }

    private class QueuedTask(
        val label: String,
        val task: suspend () -> Unit
    )
}
