package space.altavox.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class InputMemoTest {

    @Test
    fun reusesValueWhileInputInstancesAreUnchanged() {
        val memo = InputMemo<String>()
        val list = listOf(1, 2, 3)
        var computations = 0

        val first = memo.get(list, 5L) { computations++; "value-$computations" }
        val second = memo.get(list, 5L) { computations++; "value-$computations" }

        assertEquals(1, computations)
        assertSame(first, second)
    }

    @Test
    fun recomputesWhenAnInputInstanceChanges() {
        val memo = InputMemo<String>()
        var computations = 0

        memo.get(listOf(1), 5L) { computations++; "a" }
        memo.get(listOf(1), 5L) { computations++; "b" }

        assertEquals(2, computations)
    }

    @Test
    fun recomputesWhenTimeBucketChanges() {
        val memo = InputMemo<String>()
        val list = listOf(1)
        var computations = 0

        memo.get(list, 1L) { computations++; "a" }
        memo.get(list, 2L) { computations++; "b" }

        assertEquals(2, computations)
    }

    @Test
    fun comparesBoxedBooleansByValue() {
        val memo = InputMemo<Int>()
        val list = listOf(1)
        var computations = 0

        memo.get(list, true) { computations++ }
        memo.get(list, true) { computations++ }
        memo.get(list, false) { computations++ }

        assertEquals(2, computations)
    }

    @Test
    fun differentKeyCountNeverMatches() {
        val memo = InputMemo<Any>()
        val list = listOf(1)

        val first = memo.get(list) { Any() }
        val second = memo.get(list, 1L) { Any() }

        assertNotSame(first, second)
    }
}
