package com.kylecorry.andromeda.core.cache

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.lynx.system
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

/**
 * A cache of values by location, with a size limit and an expiration.
 * Generated: a size, a removal strategy, and sequences of cache operations and passing time on points
 * along a line, spaced so that each is within the cache radius of its two neighbors on either side.
 */
class GeospatialCachePropertyTest {

    private sealed interface Operation {
        data class Put(val point: Int) : Operation
        data class PutAll(val points: List<Int>) : Operation
        data class Get(val point: Int) : Operation
        data class GetAll(val points: List<Int>) : Operation
        data class GetOrPut(val point: Int) : Operation
        data class Invalidate(val point: Int) : Operation
        data object InvalidateAll : Operation
        data class Wait(val seconds: Int) : Operation
    }

    private data class Put(val point: Int, val time: Instant)

    /** What has been put in the cache. Every value is a new number, so it identifies when it was put. */
    private class History(val size: Int, strategy: GeospatialCache.RemovalStrategy) {
        var now: Instant = Instant.EPOCH
        val puts = mutableListOf<Put>()
        val cache = GeospatialCache<Int>(
            Distance.meters(10f),
            size = size,
            cacheDuration = Duration.ofSeconds(DURATION),
            removalStrategy = strategy,
            timeProvider = { now }
        )

        fun newValue(point: Int): Int {
            puts.add(Put(point, now))
            return puts.lastIndex
        }
    }

    // About 4 meters apart
    private fun location(point: Int) = Coordinate(point * 0.000036, 0.0)

    private fun anyPoint() = anyInt(0, POINTS - 1)

    // Mostly puts and reads, so that there are usually values to remove and expire
    private fun anyOperation() = anyWeighted(
        3 to anyValue { Operation.Put(anyPoint().value) },
        1 to anyValue { Operation.PutAll(anyList(anyPoint(), 1..3).value) },
        1 to anyValue { Operation.Get(anyPoint().value) },
        1 to anyValue { Operation.GetAll(anyList(anyPoint(), 1..3).value) },
        2 to anyValue { Operation.GetOrPut(anyPoint().value) },
        1 to anyValue { Operation.Invalidate(anyPoint().value) },
        1 to anyOf(Operation.InvalidateAll),
        2 to anyValue { Operation.Wait(anyInt(1, DURATION.toInt() * 2).value) }
    )

    /**
     * A value can be returned if it has not expired and was put near the point. A value is stored at an
     * existing location within the radius of where it was put, so it can be up to two radii away.
     */
    private fun History.isAllowed(value: Int, point: Int): Boolean {
        val put = puts[value]
        val age = Duration.between(put.time, now).seconds
        return age <= DURATION && location(put.point).distanceTo(location(point)) <= 20.5f
    }

    /** Applies the operation and returns the values it returned, by the point asked for */
    private fun History.apply(operation: Operation): Map<Int, Int> = runBlocking {
        when (operation) {
            is Operation.Put -> cache.put(location(operation.point), newValue(operation.point))
            is Operation.PutAll -> cache.putAll(operation.points.associate { location(it) to newValue(it) })
            is Operation.Get -> {
                return@runBlocking listOfNotNull(cache.get(location(operation.point))?.let { operation.point to it })
                    .toMap()
            }

            is Operation.GetAll -> {
                val values = cache.getAll(operation.points.map { location(it) })
                return@runBlocking operation.points.mapNotNull { point ->
                    values[location(point)]?.let { point to it }
                }.toMap()
            }

            is Operation.GetOrPut -> {
                val value = cache.getOrPut(location(operation.point)) { newValue(operation.point) }
                return@runBlocking mapOf(operation.point to value)
            }

            is Operation.Invalidate -> cache.invalidate(location(operation.point))
            Operation.InvalidateAll -> cache.invalidateAll()
            is Operation.Wait -> now = now.plusSeconds(operation.seconds.toLong())
        }
        emptyMap()
    }

    /** Checks random sequences of operations with each removal strategy and a few small sizes */
    private fun checkAfterEveryOperation(isValid: (History, Operation, Map<Int, Int>) -> Boolean) {
        for (strategy in GeospatialCache.RemovalStrategy.entries) {
            for (size in 1..4) {
                checkThat(system { History(size, strategy) })
                    .underRandomOperations(anyOperation())
                    .satisfies { history, operation ->
                        val returned = history.apply(operation)
                        isValid(history, operation, returned)
                    }
            }
        }
    }

    @Test
    fun `a value is never returned after it expires or away from where it was put`() {
        checkAfterEveryOperation { history, _, returned ->
            returned.all { (point, value) -> history.isAllowed(value, point) }
        }
    }

    @Test
    fun `a value can be read back right after it is put`() {
        checkAfterEveryOperation { history, operation, _ ->
            operation !is Operation.Put ||
                    runBlocking { history.cache.get(location(operation.point)) } == history.puts.lastIndex
        }
    }

    @Test
    fun `the cache never holds more values than its size`() {
        checkAfterEveryOperation { history, _, _ ->
            // Every value is stored at one of the points, so this finds all of them
            val stored = runBlocking { (0 until POINTS).mapNotNull { history.cache.get(location(it)) } }
            stored.distinct().size <= history.size
        }
    }

    companion object {
        private const val POINTS = 12
        private const val DURATION = 60L
    }
}
