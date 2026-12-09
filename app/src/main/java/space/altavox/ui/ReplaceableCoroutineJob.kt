package space.altavox.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Owns one replaceable coroutine operation.
 *
 * Starting a new operation cancels the previous one before the replacement is
 * scheduled. LAZY start lets the owner publish the new Job before its body can
 * run, avoiding a completion/assignment race with immediate dispatchers.
 */
internal class ReplaceableCoroutineJob(
    private val scope: CoroutineScope,
) {
    private var current: Job? = null

    fun launch(block: suspend CoroutineScope.() -> Unit): Job {
        current?.cancel()
        val next = scope.launch(start = CoroutineStart.LAZY, block = block)
        current = next
        next.invokeOnCompletion {
            if (current === next) current = null
        }
        next.start()
        return next
    }

    fun cancel() {
        current?.cancel()
        current = null
    }
}
