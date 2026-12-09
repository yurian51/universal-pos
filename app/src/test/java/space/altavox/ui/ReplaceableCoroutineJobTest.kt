package space.altavox.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplaceableCoroutineJobTest {

    @Test
    fun launchingRetryCancelsPreviousBootstrapAndRunsReplacement() = runTest {
        val coordinator = ReplaceableCoroutineJob(this)
        val firstStarted = CompletableDeferred<Unit>()
        val firstCancelled = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val secondCancelled = CompletableDeferred<Unit>()

        coordinator.launch {
            firstStarted.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                firstCancelled.complete(Unit)
            }
        }
        runCurrent()
        assertTrue(firstStarted.isCompleted)

        coordinator.launch {
            secondStarted.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                secondCancelled.complete(Unit)
            }
        }
        runCurrent()

        assertTrue("Retry must cancel the previous bootstrap", firstCancelled.isCompleted)
        assertTrue("Replacement bootstrap must start", secondStarted.isCompleted)

        coordinator.cancel()
        runCurrent()
        assertTrue("Owner cancellation must cancel the active bootstrap", secondCancelled.isCompleted)
    }

    @Test
    fun cancellingCoordinatorWithoutRetryCancelsCurrentBootstrap() = runTest {
        val coordinator = ReplaceableCoroutineJob(this)
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()

        coordinator.launch {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        runCurrent()
        assertTrue(started.isCompleted)

        coordinator.cancel()
        runCurrent()

        assertTrue(cancelled.isCompleted)
    }
}
