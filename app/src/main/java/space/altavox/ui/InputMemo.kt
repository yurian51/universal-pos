package space.altavox.ui

/**
 * Remembers the last computed value and reuses it while every input key is unchanged.
 *
 * Object keys are compared by reference, which is what we want for the immutable lists emitted by Room
 * flows: a new emission means new data, the same instance means nothing changed and the expensive
 * recomputation can be skipped. Boxed Long and Boolean keys are compared by value so that time buckets
 * and flags do not defeat the cache.
 *
 * Not thread-safe; use it from a single sequential collector such as a `combine` transform.
 */
class InputMemo<R> {
    private var lastKeys: Array<out Any?>? = null
    private var lastValue: R? = null

    fun get(vararg keys: Any?, compute: () -> R): R {
        val previous = lastKeys
        val cached = lastValue
        if (previous != null && cached != null && sameKeys(previous, keys)) return cached
        val value = compute()
        lastKeys = keys
        lastValue = value
        return value
    }

    private fun sameKeys(a: Array<out Any?>, b: Array<out Any?>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (!sameKey(a[i], b[i])) return false
        }
        return true
    }

    private fun sameKey(a: Any?, b: Any?): Boolean =
        a === b || ((a is Long || a is Boolean) && a == b)
}
