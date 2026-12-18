package app.svitlograf

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class BitmapCacheTest {
    @Test fun evictsByBytesAndRecency() {
        val cache = BitmapCache<Int, Int>(10, 3) { it }
        cache[1] = 4
        cache[2] = 5
        assertEquals(4, cache[1])
        cache[3] = 6
        assertNull(cache[2])
        assertEquals(4, cache[1])
        cache[3] = 2
        cache[4] = 4
        cache[5] = 11
        assertNull(cache[5])
        assertEquals(2, cache[3])
        assertEquals(4, cache[1])
    }

    @Test fun entryLimitAppliesEvenToSmallValues() {
        val cache = BitmapCache<Int, Int>(100, 2) { 1 }
        repeat(3) { cache[it] = it }
        assertNull(cache[0])
        assertEquals(1, cache[1])
    }

    @Test fun parallelLoadsShareOneValue() {
        val cache = BitmapCache<String, Any>(10, 2) { 1 }
        val calls = AtomicInteger()
        val pool = Executors.newFixedThreadPool(4)
        try {
            val tasks = List(20) { pool.submit<Any> { cache.getOrPut("a") { calls.incrementAndGet(); Any() } } }
            tasks.forEach { assertSame(tasks.first().get(), it.get()) }
            assertEquals(1, calls.get())
        } finally {
            pool.shutdownNow()
        }
    }
}
