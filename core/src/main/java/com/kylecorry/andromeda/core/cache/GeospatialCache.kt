package com.kylecorry.andromeda.core.cache

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

/**
 * A cache which stores values based on their location
 * @param cacheRadius The radius for each cache key
 * @param size The maximum number of values to store in the cache, defaults to unlimited
 * @param cacheDuration The maximum duration to store values in the cache, defaults to forever
 * @param removalStrategy The strategy to use when removing values from the cache, defaults to furthest
 */
class GeospatialCache<T>(
    cacheRadius: Distance,
    private val size: Int? = null,
    private val cacheDuration: Duration? = null,
    private val removalStrategy: RemovalStrategy = RemovalStrategy.Furthest,
    private val timeProvider: () -> Instant = { Instant.now() }
) {

    private val values: MutableMap<Coordinate, T> = mutableMapOf()
    private val lastAccessed: MutableMap<Coordinate, Instant> = mutableMapOf()
    private val cachedAt: MutableMap<Coordinate, Instant> = mutableMapOf()
    private var mutex = Mutex()
    private val cacheRadiusMeters = cacheRadius.meters().value

    /**
     * Gets the value at the given location if it exists and is valid, otherwise null
     * @param location The location to get the value at
     * @return The value or null
     */
    suspend fun get(location: Coordinate): T? {
        return mutex.withLock {
            getKeyLocation(location)?.let {
                lastAccessed[it] = timeProvider()
                values[it]
            }
        }
    }

    suspend fun getAll(locations: List<Coordinate>): Map<Coordinate, T> {
        return mutex.withLock {
            val results = mutableMapOf<Coordinate, T>()
            for (location in locations) {
                getKeyLocation(location)?.let { key ->
                    lastAccessed[key] = timeProvider()
                    values[key]?.let { value ->
                        results[location] = value
                    }
                }
            }
            results
        }
    }

    /**
     * Puts a value at the given location
     * @param location The location to put the value at
     * @param value The value to put
     */
    suspend fun put(location: Coordinate, value: T) {
        mutex.withLock {
            val key = getKeyLocation(location) ?: location
            values[key] = value
            lastAccessed[key] = timeProvider()
            cachedAt[key] = timeProvider()
            cleanup(location)
        }
    }

    suspend fun putAll(locations: Map<Coordinate, T>) {
        mutex.withLock {
            for ((location, value) in locations) {
                val key = getKeyLocation(location) ?: location
                values[key] = value
                lastAccessed[key] = timeProvider()
                cachedAt[key] = timeProvider()
            }
            cleanup(locations.keys.firstOrNull() ?: Coordinate(0.0, 0.0))
        }
    }

    /**
     * Gets the value at the given location if it exists and is valid,
     * otherwise puts the result of the lookup function at the location
     * @param location The location to get the value at
     * @param lookup The lookup function
     * @return The value
     */
    suspend fun getOrPut(location: Coordinate, lookup: suspend () -> T): T {
        return mutex.withLock {
            val key = getKeyLocation(location) ?: location
            // WHY: The exact location may still hold an expired value
            if (values.containsKey(key) && !isExpired(key)) {
                lastAccessed[key] = timeProvider()
                return@withLock values[key]!!
            }
            val newValue = lookup()
            values[key] = newValue
            lastAccessed[key] = timeProvider()
            cachedAt[key] = timeProvider()
            cleanup(location)
            newValue
        }
    }

    /**
     * Invalidates the value at the given location
     * @param location The location to invalidate
     */
    suspend fun invalidate(location: Coordinate) {
        mutex.withLock {
            getKeyLocation(location)?.let { remove(it) }
        }
    }

    /**
     * Invalidates all values in the cache
     */
    suspend fun invalidateAll() {
        mutex.withLock {
            values.clear()
            lastAccessed.clear()
            cachedAt.clear()
        }
    }

    /**
     * Get the key location for the given location. This will always be a valid key in the cache.
     * @param location The location to get the key location for
     * @return The key location or null if no valid key exists
     */
    private fun getKeyLocation(location: Coordinate): Coordinate? {
        // Get the cache key that is within the cache radius to the given location and is valid
        val validKeys =
            values.keys.filter { !isExpired(it) && it.distanceTo(location) <= cacheRadiusMeters }
        if (validKeys.isEmpty()) {
            return null
        }

        return validKeys.minByOrNull { it.distanceTo(location) }
    }

    private fun cleanup(location: Coordinate) {
        values.keys.filter { isExpired(it) }.forEach { remove(it) }

        val excess = values.size - (size ?: return)
        if (excess <= 0) {
            return
        }

        // If the cache is still too big, remove the least recently used or furthest values
        val removalOrder = when (removalStrategy) {
            RemovalStrategy.LeastRecentlyUsed -> values.keys.sortedBy { lastAccessed[it] }
            RemovalStrategy.Furthest -> values.keys.sortedByDescending { it.distanceTo(location) }
        }
        removalOrder.take(excess).forEach { remove(it) }
    }

    private fun remove(key: Coordinate) {
        values.remove(key)
        lastAccessed.remove(key)
        cachedAt.remove(key)
    }

    private fun isExpired(key: Coordinate): Boolean {
        if (cacheDuration == null) {
            return false
        }
        val cachedAtTime = cachedAt[key] ?: return false
        return Duration.between(cachedAtTime, timeProvider()) > cacheDuration
    }

    enum class RemovalStrategy {
        LeastRecentlyUsed,
        Furthest
    }

}